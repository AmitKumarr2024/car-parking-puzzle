import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { OAuth2Client } from "google-auth-library";
import { createApp } from "./app.js";
import { createPlayApi } from "./playApi.js";
import { SubscriptionStore } from "./store.js";

const directory = path.dirname(fileURLToPath(import.meta.url));
const databasePath = path.resolve(
  process.env.SUBSCRIPTION_DB_PATH ?? path.join(directory, "../data/subscriptions.sqlite"),
);
fs.mkdirSync(path.dirname(databasePath), { recursive: true });

const packageName = requiredEnvironment("ANDROID_PACKAGE_NAME");
const publicBaseUrl = requiredEnvironment("PUBLIC_BASE_URL");
if (process.env.NODE_ENV === "production" && !publicBaseUrl.startsWith("https://")) {
  throw new Error("PUBLIC_BASE_URL must use HTTPS in production.");
}

const store = new SubscriptionStore(databasePath, {
  tokenEncryptionKey: requiredEnvironment("PURCHASE_TOKEN_ENCRYPTION_KEY"),
  tokenHashKey: requiredEnvironment("PURCHASE_TOKEN_HASH_KEY"),
});
const pubsubAuth = new OAuth2Client();
const app = createApp({
  store,
  playApi: createPlayApi(),
  pubsubAuth,
  config: {
    packageName,
    pubsubAudience: process.env.RTDN_AUDIENCE ?? "",
    pubsubServiceAccountEmail: process.env.RTDN_SERVICE_ACCOUNT_EMAIL ?? "",
    pubsubSubscriptionName: process.env.RTDN_PUBSUB_SUBSCRIPTION_NAME ?? "",
    requireHttps: process.env.NODE_ENV === "production",
    trustProxy: process.env.TRUST_PROXY === "true",
  },
});

const server = app.listen(Number(process.env.PORT ?? 8080), "0.0.0.0", () => {
  console.info("Subscription verification service is listening.");
});

function shutdown() {
  server.close(() => {
    store.close();
    process.exit(0);
  });
}

process.on("SIGINT", shutdown);
process.on("SIGTERM", shutdown);

function requiredEnvironment(name) {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`${name} must be configured.`);
  return value;
}
