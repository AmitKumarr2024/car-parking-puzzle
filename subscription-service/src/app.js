import express from "express";
import {
  ENTITLED_STATES,
  PRODUCT_ID,
  entitlementFromPurchase,
  publicEntitlement,
} from "./domain.js";

const REQUEST_CONTEXT_SOURCES = new Set([
  "purchase_update",
  "restore",
  "launch",
]);

export function createApp({
  store,
  playApi,
  pubsubAuth,
  config,
  logger = console,
  now = Date.now,
}) {
  const app = express();
  const inFlightVerifications = new Map();
  app.disable("x-powered-by");
  app.set("trust proxy", config.trustProxy ? 1 : false);
  app.use(express.json({ limit: "16kb", type: "application/json" }));

  app.get("/healthz", (_request, response) => {
    try {
      store.healthCheck();
      response.status(200).json({ status: "ok" });
    } catch (error) {
      console.error("Subscription service health check failed.", error);
      response.status(503).json({ status: "unavailable" });
    }
  });

  app.use((request, response, next) => {
    if (config.requireHttps && !request.secure) {
      response.status(426).json({ error: "HTTPS is required." });
      return;
    }
    next();
  });

  async function verifyPurchaseToken(token) {
    const hash = store.tokenHash(token);
    const existing = inFlightVerifications.get(hash);
    if (existing) return existing;

    const verification = (async () => {
      let purchase;
      try {
        purchase = await playApi.getSubscription(config.packageName, token);
      } catch (error) {
        const status = error?.response?.status ?? error?.status ?? error?.code;
        if (status === 400 || status === 404 || status === "INVALID_PURCHASE_TOKEN") {
          const invalid = new Error("Google Play did not recognize the purchase token.");
          invalid.statusCode = 422;
          throw invalid;
        }
        throw error;
      }

      const entitlement = entitlementFromPurchase(purchase, now());
      if (entitlement.state === "UNKNOWN" || !entitlement.basePlanId) {
        const invalid = new Error("Google Play purchase is not a supported subscription.");
        invalid.statusCode = 422;
        throw invalid;
      }

      let acknowledged = entitlement.acknowledged;
      if (
        ENTITLED_STATES.has(entitlement.state) &&
        !acknowledged &&
        purchase.subscriptionState !== "SUBSCRIPTION_STATE_PENDING"
      ) {
        await playApi.acknowledge(
          config.packageName,
          PRODUCT_ID,
          token,
        );
        acknowledged = true;
      }

      const storedEntitlement = { ...entitlement, acknowledged };
      store.saveSubscription(token, storedEntitlement, now());
      return publicEntitlement(storedEntitlement, now());
    })();
    inFlightVerifications.set(hash, verification);
    try {
      return await verification;
    } finally {
      inFlightVerifications.delete(hash);
    }
  }

  app.post("/api/subscription/verify", async (request, response) => {
    const input = request.body;
    const token = input?.purchaseToken;
    const context = input?.purchaseContext;
    if (
      typeof token !== "string" ||
      token.length < 8 ||
      token.length > 4096 ||
      input?.productId !== PRODUCT_ID ||
      context?.packageName !== config.packageName ||
      !REQUEST_CONTEXT_SOURCES.has(context?.source)
    ) {
      response.status(400).json({ error: "Invalid purchase verification request." });
      return;
    }
    try {
      response.status(200).json({
        entitlement: await verifyPurchaseToken(token),
      });
    } catch (error) {
      respondVerificationFailure(response, error, logger);
    }
  });

  app.get("/api/subscription/status", async (request, response) => {
    const token = readBearerToken(request.get("authorization"));
    if (!token) {
      response.status(401).json({ error: "A purchase token is required." });
      return;
    }
    try {
      response.status(200).json({
        entitlement: await verifyPurchaseToken(token),
      });
    } catch (error) {
      respondVerificationFailure(response, error);
    }
  });

  app.post("/api/subscription/notifications", async (request, response) => {
    try {
      const message = request.body?.message;
      const messageId = message?.messageId;
      if (
        typeof messageId !== "string" ||
        messageId.length === 0 ||
        request.body?.subscription !== config.pubsubSubscriptionName
      ) {
        response.status(400).json({ error: "Invalid Pub/Sub notification envelope." });
        return;
      }
      await verifyPubSubRequest(request, pubsubAuth, config);
      if (store.hasProcessedNotification(messageId)) {
        response.sendStatus(204);
        return;
      }
      const notification = decodeNotification(message.data);
      const purchaseToken =
        notification.subscriptionNotification?.purchaseToken;
      if (purchaseToken) {
        await verifyPurchaseToken(purchaseToken);
      }
      store.recordNotification(messageId, now());
      response.sendStatus(204);
    } catch (error) {
      const status = error.statusCode ?? 503;
      logSafeFailure(logger, "RTDN processing failed.", error, status);
      response.status(status).json({
        error: status < 500 ? error.message : "Notification processing failed.",
      });
    }
  });

  app.use((error, _request, response, _next) => {
    const status = error.status === 413 ? 413 : 400;
    response.status(status).json({ error: "Invalid request." });
  });

  return app;
}

async function verifyPubSubRequest(request, pubsubAuth, config) {
  if (
    !config.pubsubAudience ||
    !config.pubsubServiceAccountEmail ||
    !config.pubsubSubscriptionName ||
    !pubsubAuth
  ) {
    const unavailable = new Error("RTDN authentication is not configured.");
    unavailable.statusCode = 503;
    throw unavailable;
  }
  const idToken = readBearerToken(request.get("authorization"));
  if (!idToken) {
    const unauthorized = new Error("Pub/Sub authentication is required.");
    unauthorized.statusCode = 401;
    throw unauthorized;
  }
  const ticket = await pubsubAuth.verifyIdToken({
    idToken,
    audience: config.pubsubAudience,
  });
  const payload = ticket.getPayload();
  if (
    payload?.aud !== config.pubsubAudience ||
    payload?.email !== config.pubsubServiceAccountEmail ||
    payload?.email_verified !== true ||
    !["accounts.google.com", "https://accounts.google.com"].includes(payload?.iss)
  ) {
    const unauthorized = new Error("Pub/Sub authentication is invalid.");
    unauthorized.statusCode = 401;
    throw unauthorized;
  }
}

function decodeNotification(data) {
  if (typeof data !== "string" || data.length === 0 || data.length > 65_536) {
    const invalid = new Error("Pub/Sub notification data is invalid.");
    invalid.statusCode = 400;
    throw invalid;
  }
  try {
    return JSON.parse(Buffer.from(data, "base64").toString("utf8"));
  } catch {
    const invalid = new Error("Pub/Sub notification data is invalid.");
    invalid.statusCode = 400;
    throw invalid;
  }
}

function readBearerToken(value) {
  if (typeof value !== "string" || !value.startsWith("Bearer ")) return null;
  const token = value.slice(7).trim();
  return token.length >= 8 && token.length <= 4096 ? token : null;
}

function respondVerificationFailure(response, error, logger) {
  const status = error.statusCode ?? 502;
  logSafeFailure(logger, "Subscription verification failed.", error, status);
  response.status(status).json({
    error: status === 422
      ? "Purchase could not be verified."
      : "Subscription verification is temporarily unavailable.",
  });
}

function logSafeFailure(logger, message, error, status) {
  const details = {
    status,
    errorType: typeof error?.name === "string" ? error.name : "Error",
  };
  if (status >= 500) {
    logger.error(message, details);
  } else {
    logger.warn(message, details);
  }
}
