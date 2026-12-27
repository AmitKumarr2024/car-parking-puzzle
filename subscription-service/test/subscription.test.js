import assert from "node:assert/strict";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { afterEach, test } from "node:test";
import request from "supertest";
import { createApp } from "../src/app.js";
import { SubscriptionStore } from "../src/store.js";

const PACKAGE_NAME = "com.traffic.escape.compat";
const PURCHASE_TOKEN = "purchase-token-123456";
const NOW = Date.parse("2026-12-27T00:00:00.000Z");

const resources = [];

afterEach(() => {
  for (const resource of resources.splice(0)) resource.close();
});

function createHarness({ purchase, getError, delayMillis = 0 } = {}) {
  const store = new SubscriptionStore(":memory:", {
    tokenEncryptionKey: Buffer.alloc(32, 7).toString("base64"),
    tokenHashKey: Buffer.alloc(32, 9).toString("base64"),
  });
  resources.push(store);
  let getCalls = 0;
  let acknowledgementCalls = 0;
  let currentGetError = getError;
  const logs = [];
  const logger = {
    error: (message, details) => logs.push({ level: "error", message, details }),
    warn: (message, details) => logs.push({ level: "warn", message, details }),
  };
  const playApi = {
    async getSubscription(packageName, token) {
      assert.equal(packageName, PACKAGE_NAME);
      assert.equal(token, PURCHASE_TOKEN);
      getCalls++;
      if (delayMillis) {
        await new Promise((resolve) => setTimeout(resolve, delayMillis));
      }
      if (currentGetError) throw currentGetError;
      return typeof purchase === "function" ? purchase() : purchase ?? playPurchase();
    },
    async acknowledge(packageName, productId, token) {
      assert.equal(packageName, PACKAGE_NAME);
      assert.equal(productId, "ad_free_premium");
      assert.equal(token, PURCHASE_TOKEN);
      acknowledgementCalls++;
    },
  };
  const pubsubAuth = {
    async verifyIdToken({ idToken, audience }) {
      if (idToken !== "valid-pubsub-id-token") {
        throw new Error("Invalid test token.");
      }
      return {
        getPayload: () => ({
          aud: audience,
          email: "rtdn-push@example.iam.gserviceaccount.com",
          email_verified: true,
          iss: "https://accounts.google.com",
        }),
      };
    },
  };
  const app = createApp({
    store,
    playApi,
    pubsubAuth,
    config: {
      packageName: PACKAGE_NAME,
      pubsubAudience: "https://subscriptions.example.test/api/subscription/notifications",
      pubsubServiceAccountEmail: "rtdn-push@example.iam.gserviceaccount.com",
      pubsubSubscriptionName: "projects/game/subscriptions/rtdn-push",
      requireHttps: false,
      trustProxy: false,
    },
    logger,
    now: () => NOW,
  });
  return {
    app,
    store,
    getCalls: () => getCalls,
    acknowledgementCalls: () => acknowledgementCalls,
    logs,
    setGetError: (error) => { currentGetError = error; },
  };
}

function playPurchase({
  state = "SUBSCRIPTION_STATE_ACTIVE",
  basePlan = "monthly",
  productId = "ad_free_premium",
  expiry = "2027-01-27T00:00:00.000Z",
  acknowledged = false,
} = {}) {
  return {
    subscriptionState: state,
    acknowledgementState: acknowledged
      ? "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"
      : "ACKNOWLEDGEMENT_STATE_PENDING",
    lineItems: [{
      productId,
      expiryTime: expiry,
      offerDetails: { basePlanId: basePlan },
    }],
  };
}

function verifyRequest(app, overrides = {}) {
  return request(app)
    .post("/api/subscription/verify")
    .send({
      purchaseToken: PURCHASE_TOKEN,
      productId: "ad_free_premium",
      purchaseContext: {
        packageName: PACKAGE_NAME,
        source: "purchase_update",
      },
      ...overrides,
    });
}

function rtdnEnvelope(messageId, notification) {
  return {
    subscription: "projects/game/subscriptions/rtdn-push",
    message: {
      messageId,
      data: Buffer.from(JSON.stringify(notification)).toString("base64"),
    },
  };
}

test("health check reports durable store availability", async () => {
  const harness = createHarness();
  const response = await request(harness.app).get("/healthz");

  assert.equal(response.status, 200);
  assert.deepEqual(response.body, { status: "ok" });
});

test("encrypted subscription records survive a persistent database reopen", () => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), "gridshift-subscription-"));
  const databasePath = path.join(directory, "subscriptions.sqlite");
  const keys = {
    tokenEncryptionKey: Buffer.alloc(32, 7).toString("base64"),
    tokenHashKey: Buffer.alloc(32, 9).toString("base64"),
  };
  let store = new SubscriptionStore(databasePath, keys);
  try {
    store.saveSubscription(PURCHASE_TOKEN, {
      state: "ACTIVE",
      productId: "ad_free_premium",
      basePlanId: "monthly",
      expiryTimeMillis: NOW + 60_000,
      lastVerifiedTimeMillis: NOW,
      acknowledged: true,
    }, NOW);
    store.close();
    store = new SubscriptionStore(databasePath, keys);

    assert.equal(store.findSubscription(PURCHASE_TOKEN).state, "ACTIVE");
    assert.equal(
      fs.readFileSync(databasePath).includes(Buffer.from(PURCHASE_TOKEN)),
      false,
    );
  } finally {
    store.close();
    fs.rmSync(directory, { recursive: true, force: true });
  }
});

test("verifies and acknowledges an active monthly subscription", async () => {
  const harness = createHarness({ purchase: playPurchase({ basePlan: "monthly" }) });

  const response = await verifyRequest(harness.app);

  assert.equal(response.status, 200);
  assert.equal(response.body.entitlement.state, "ACTIVE");
  assert.equal(response.body.entitlement.basePlanId, "monthly");
  assert.equal(response.body.entitlement.adFree, true);
  assert.equal(harness.acknowledgementCalls(), 1);
  assert.equal(harness.store.findSubscription(PURCHASE_TOKEN).acknowledged, 1);
});

test("verifies an active yearly subscription without hardcoded price data", async () => {
  const harness = createHarness({ purchase: playPurchase({ basePlan: "yearly" }) });

  const response = await verifyRequest(harness.app);

  assert.equal(response.status, 200);
  assert.equal(response.body.entitlement.basePlanId, "yearly");
  assert.equal(response.body.entitlement.adFree, true);
  assert.equal("price" in response.body.entitlement, false);
});

test("keeps canceled-but-active and grace-period subscriptions entitled", async () => {
  for (const [state, expected] of [
    ["SUBSCRIPTION_STATE_CANCELED", "CANCELED_BUT_ACTIVE"],
    ["SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "IN_GRACE_PERIOD"],
  ]) {
    const harness = createHarness({ purchase: playPurchase({ state }) });
    const response = await verifyRequest(harness.app);

    assert.equal(response.status, 200);
    assert.equal(response.body.entitlement.state, expected);
    assert.equal(response.body.entitlement.adFree, true);
  }
});

test("pending, held, paused, expired, and revoked purchases do not grant benefits", async () => {
  const cases = [
    ["SUBSCRIPTION_STATE_PENDING", "PENDING", "2027-01-27T00:00:00.000Z"],
    ["SUBSCRIPTION_STATE_ON_HOLD", "ON_HOLD", "2027-01-27T00:00:00.000Z"],
    ["SUBSCRIPTION_STATE_PAUSED", "PAUSED", "2027-01-27T00:00:00.000Z"],
    ["SUBSCRIPTION_STATE_EXPIRED", "EXPIRED", "2027-01-27T00:00:00.000Z"],
    ["SUBSCRIPTION_STATE_ACTIVE", "EXPIRED", "2026-12-26T00:00:00.000Z"],
    ["SUBSCRIPTION_STATE_CANCELED", "EXPIRED", "2026-12-26T00:00:00.000Z"],
  ];
  for (const [playState, expectedState, expiry] of cases) {
    const harness = createHarness({
      purchase: playPurchase({ state: playState, expiry }),
    });
    const response = await verifyRequest(harness.app);

    assert.equal(response.status, 200);
    assert.equal(response.body.entitlement.state, expectedState);
    assert.equal(response.body.entitlement.adFree, false);
    assert.equal(harness.acknowledgementCalls(), 0);
  }
});

test("rejects invalid purchase tokens and mismatched products", async () => {
  const invalidHarness = createHarness({
    getError: Object.assign(new Error("not found"), { status: 404 }),
  });
  const invalidTokenResponse = await verifyRequest(invalidHarness.app);
  assert.equal(invalidTokenResponse.status, 422);

  const productHarness = createHarness();
  const wrongProductResponse = await verifyRequest(productHarness.app, {
    productId: "another_product",
  });
  assert.equal(wrongProductResponse.status, 400);
  assert.equal(productHarness.getCalls(), 0);

  const packageHarness = createHarness();
  const wrongPackageResponse = await verifyRequest(packageHarness.app, {
    purchaseContext: { packageName: "com.other.app", source: "restore" },
  });
  assert.equal(wrongPackageResponse.status, 400);
  assert.equal(packageHarness.getCalls(), 0);
});

test("does not trust client premium flags or return purchase tokens", async () => {
  const harness = createHarness();
  const response = await verifyRequest(harness.app, {
    isPremium: true,
    isAdFree: true,
  });

  assert.equal(response.status, 200);
  assert.equal(response.body.entitlement.adFree, true);
  assert.equal(JSON.stringify(response.body).includes(PURCHASE_TOKEN), false);
});

test("duplicate verification calls share one authoritative Play query and acknowledgement", async () => {
  const harness = createHarness({ delayMillis: 20 });

  const [first, second] = await Promise.all([
    verifyRequest(harness.app),
    verifyRequest(harness.app),
  ]);

  assert.equal(first.status, 200);
  assert.equal(second.status, 200);
  assert.equal(harness.getCalls(), 1);
  assert.equal(harness.acknowledgementCalls(), 1);
});

test("a Play API outage preserves the last verified server record", async () => {
  const harness = createHarness();
  const initial = await verifyRequest(harness.app);
  assert.equal(initial.status, 200);
  const previous = harness.store.findSubscription(PURCHASE_TOKEN);
  harness.setGetError(Object.assign(new Error("temporarily unavailable"), { status: 503 }));
  const response = await verifyRequest(harness.app);

  assert.equal(response.status, 502);
  assert.equal(harness.store.findSubscription(PURCHASE_TOKEN).state, previous.state);
  assert.equal(JSON.stringify(harness.logs).includes(PURCHASE_TOKEN), false);
});

test("status re-verifies the purchase token and returns no sensitive token", async () => {
  const harness = createHarness();
  const response = await request(harness.app)
    .get("/api/subscription/status")
    .set("Authorization", `Bearer ${PURCHASE_TOKEN}`);

  assert.equal(response.status, 200);
  assert.equal(response.body.entitlement.state, "ACTIVE");
  assert.equal(JSON.stringify(response.body).includes(PURCHASE_TOKEN), false);
});

test("restore from another device resolves the same token to one entitlement row", async () => {
  const harness = createHarness();
  const [first, second] = await Promise.all([
    verifyRequest(harness.app, {
      purchaseContext: { packageName: PACKAGE_NAME, source: "launch" },
    }),
    verifyRequest(harness.app, {
      purchaseContext: { packageName: PACKAGE_NAME, source: "restore" },
    }),
  ]);

  assert.equal(first.status, 200);
  assert.equal(second.status, 200);
  assert.equal(harness.store.database.prepare(
    "SELECT COUNT(*) AS count FROM subscriptions",
  ).get().count, 1);
});

test("rejects unauthenticated RTDN and retries if Play verification fails", async () => {
  const harness = createHarness({
    getError: Object.assign(new Error("Play API unavailable"), { status: 503 }),
  });
  const notification = {
    subscriptionNotification: {
      notificationType: 2,
      purchaseToken: PURCHASE_TOKEN,
      subscriptionId: "ad_free_premium",
    },
  };
  const unauthorized = await request(harness.app)
    .post("/api/subscription/notifications")
    .send(rtdnEnvelope("message-unauthorized", notification));
  assert.equal(unauthorized.status, 401);

  const unavailable = await request(harness.app)
    .post("/api/subscription/notifications")
    .set("Authorization", "Bearer valid-pubsub-id-token")
    .send(rtdnEnvelope("message-retry", notification));
  assert.equal(unavailable.status, 503);
  assert.equal(harness.store.hasProcessedNotification("message-retry"), false);
});

test("processes RTDN authoritatively and deduplicates repeated notifications", async () => {
  const harness = createHarness({ purchase: playPurchase({ state: "SUBSCRIPTION_STATE_EXPIRED" }) });
  const payload = rtdnEnvelope("message-expired", {
    subscriptionNotification: {
      notificationType: 13,
      purchaseToken: PURCHASE_TOKEN,
      subscriptionId: "ad_free_premium",
    },
  });
  const makeRequest = () => request(harness.app)
    .post("/api/subscription/notifications")
    .set("Authorization", "Bearer valid-pubsub-id-token")
    .send(payload);

  assert.equal((await makeRequest()).status, 204);
  assert.equal((await makeRequest()).status, 204);
  assert.equal(harness.getCalls(), 1);
  assert.equal(harness.store.findSubscription(PURCHASE_TOKEN).state, "EXPIRED");
});

test("concurrent duplicate RTDN delivery shares verification and stays idempotent", async () => {
  const harness = createHarness({ delayMillis: 20 });
  const payload = rtdnEnvelope("message-concurrent", {
    subscriptionNotification: {
      notificationType: 2,
      purchaseToken: PURCHASE_TOKEN,
      subscriptionId: "ad_free_premium",
    },
  });
  const makeRequest = () => request(harness.app)
    .post("/api/subscription/notifications")
    .set("Authorization", "Bearer valid-pubsub-id-token")
    .send(payload);

  const [first, second] = await Promise.all([makeRequest(), makeRequest()]);

  assert.equal(first.status, 204);
  assert.equal(second.status, 204);
  assert.equal(harness.getCalls(), 1);
  assert.equal(harness.store.hasProcessedNotification("message-concurrent"), true);
});

test("accepts idempotent Pub/Sub test notifications without purchase tokens", async () => {
  const harness = createHarness();
  const payload = rtdnEnvelope("message-test", {
    testNotification: { version: "1.0" },
  });
  const response = await request(harness.app)
    .post("/api/subscription/notifications")
    .set("Authorization", "Bearer valid-pubsub-id-token")
    .send(payload);

  assert.equal(response.status, 204);
  assert.equal(harness.getCalls(), 0);
  assert.equal(harness.store.hasProcessedNotification("message-test"), true);
});
