import crypto from "node:crypto";
import Database from "better-sqlite3";

export class SubscriptionStore {
  constructor(databasePath, { tokenEncryptionKey, tokenHashKey }) {
    this.database = new Database(databasePath);
    this.database.pragma("journal_mode = WAL");
    this.database.pragma("foreign_keys = ON");
    this.database.exec(`
      CREATE TABLE IF NOT EXISTS subscriptions (
        token_hash TEXT PRIMARY KEY,
        token_ciphertext TEXT NOT NULL,
        product_id TEXT NOT NULL,
        base_plan_id TEXT,
        state TEXT NOT NULL,
        expiry_time_ms INTEGER,
        last_verified_time_ms INTEGER NOT NULL,
        acknowledged INTEGER NOT NULL,
        updated_at_ms INTEGER NOT NULL
      );
      CREATE TABLE IF NOT EXISTS processed_notifications (
        message_id TEXT PRIMARY KEY,
        processed_at_ms INTEGER NOT NULL
      );
    `);
    this.tokenEncryptionKey = parseKey(tokenEncryptionKey, "token encryption");
    this.tokenHashKey = parseKey(tokenHashKey, "token hash");
    this.upsertSubscription = this.database.prepare(`
      INSERT INTO subscriptions (
        token_hash, token_ciphertext, product_id, base_plan_id, state,
        expiry_time_ms, last_verified_time_ms, acknowledged, updated_at_ms
      ) VALUES (
        @tokenHash, @tokenCiphertext, @productId, @basePlanId, @state,
        @expiryTimeMillis, @lastVerifiedTimeMillis, @acknowledged, @updatedAtMillis
      )
      ON CONFLICT(token_hash) DO UPDATE SET
        token_ciphertext = excluded.token_ciphertext,
        product_id = excluded.product_id,
        base_plan_id = excluded.base_plan_id,
        state = excluded.state,
        expiry_time_ms = excluded.expiry_time_ms,
        last_verified_time_ms = excluded.last_verified_time_ms,
        acknowledged = excluded.acknowledged,
        updated_at_ms = excluded.updated_at_ms
    `);
    this.insertNotification = this.database.prepare(`
      INSERT OR IGNORE INTO processed_notifications (message_id, processed_at_ms)
      VALUES (?, ?)
    `);
    this.notificationExists = this.database.prepare(
      "SELECT 1 FROM processed_notifications WHERE message_id = ?",
    );
  }

  tokenHash(token) {
    return crypto
      .createHmac("sha256", this.tokenHashKey)
      .update(token, "utf8")
      .digest("hex");
  }

  saveSubscription(token, entitlement, updatedAtMillis = Date.now()) {
    const tokenHash = this.tokenHash(token);
    this.upsertSubscription.run({
      tokenHash,
      tokenCiphertext: encryptToken(token, this.tokenEncryptionKey),
      productId: entitlement.productId,
      basePlanId: entitlement.basePlanId,
      state: entitlement.state,
      expiryTimeMillis: entitlement.expiryTimeMillis,
      lastVerifiedTimeMillis: entitlement.lastVerifiedTimeMillis,
      acknowledged: entitlement.acknowledged ? 1 : 0,
      updatedAtMillis,
    });
    return tokenHash;
  }

  findSubscription(token) {
    return this.database
      .prepare(`
        SELECT product_id AS productId, base_plan_id AS basePlanId, state,
               expiry_time_ms AS expiryTimeMillis,
               last_verified_time_ms AS lastVerifiedTimeMillis,
               acknowledged
        FROM subscriptions WHERE token_hash = ?
      `)
      .get(this.tokenHash(token));
  }

  hasProcessedNotification(messageId) {
    return Boolean(this.notificationExists.get(messageId));
  }

  recordNotification(messageId, processedAtMillis = Date.now()) {
    return this.insertNotification.run(messageId, processedAtMillis).changes === 1;
  }

  healthCheck() {
    return this.database.prepare("SELECT 1 AS ready").get().ready === 1;
  }

  close() {
    this.database.close();
  }
}

function parseKey(value, label) {
  if (typeof value !== "string") {
    throw new TypeError(`A ${label} key is required.`);
  }
  const key = /^[0-9a-fA-F]{64}$/.test(value)
    ? Buffer.from(value, "hex")
    : Buffer.from(value, "base64");
  if (key.length !== 32) {
    throw new TypeError(`The ${label} key must encode exactly 32 bytes.`);
  }
  return key;
}

function encryptToken(token, key) {
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const ciphertext = Buffer.concat([
    cipher.update(token, "utf8"),
    cipher.final(),
  ]);
  return [
    "v1",
    iv.toString("base64url"),
    cipher.getAuthTag().toString("base64url"),
    ciphertext.toString("base64url"),
  ].join(".");
}
