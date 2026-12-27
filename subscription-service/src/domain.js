export const PRODUCT_ID = "ad_free_premium";
export const SUPPORTED_BASE_PLANS = new Set(["monthly", "yearly"]);
export const ENTITLED_STATES = new Set([
  "ACTIVE",
  "IN_GRACE_PERIOD",
  "CANCELED_BUT_ACTIVE",
]);

const AD_FREE_SUBSCRIPTION_STATES = new Set([
  "SUBSCRIPTION_STATE_ACTIVE",
  "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
  "SUBSCRIPTION_STATE_CANCELED",
]);

export function entitlementFromPurchase(purchase, nowMillis = Date.now()) {
  if (!purchase || typeof purchase !== "object") {
    throw new TypeError("Google Play returned an invalid subscription.");
  }

  const stateName = purchase.subscriptionState;
  const lineItem = purchase.lineItems?.find(
    (item) => item.productId === PRODUCT_ID,
  );
  const expiryTimeMillis = lineItem?.expiryTime
    ? Date.parse(lineItem.expiryTime)
    : null;
  if (expiryTimeMillis !== null && !Number.isFinite(expiryTimeMillis)) {
    throw new TypeError("Google Play returned an invalid expiry time.");
  }

  const basePlanId = lineItem?.offerDetails?.basePlanId ?? null;
  let state = mapPurchaseState(stateName, expiryTimeMillis, nowMillis);
  if (
    state === "ACTIVE" &&
    (!lineItem || !SUPPORTED_BASE_PLANS.has(basePlanId))
  ) {
    state = "UNKNOWN";
  }
  if (
    state === "IN_GRACE_PERIOD" &&
    (!lineItem || !SUPPORTED_BASE_PLANS.has(basePlanId))
  ) {
    state = "UNKNOWN";
  }
  if (
    state === "CANCELED_BUT_ACTIVE" &&
    (!lineItem || !SUPPORTED_BASE_PLANS.has(basePlanId))
  ) {
    state = "UNKNOWN";
  }

  return {
    state,
    productId: lineItem?.productId ?? PRODUCT_ID,
    basePlanId,
    expiryTimeMillis,
    lastVerifiedTimeMillis: nowMillis,
    schemaVersion: 1,
    acknowledged:
      purchase.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    linkedPurchaseToken: purchase.linkedPurchaseToken ?? null,
  };
}

function mapPurchaseState(stateName, expiryTimeMillis, nowMillis) {
  switch (stateName) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      return expiryTimeMillis > nowMillis ? "ACTIVE" : "EXPIRED";
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD":
      return expiryTimeMillis > nowMillis ? "IN_GRACE_PERIOD" : "EXPIRED";
    case "SUBSCRIPTION_STATE_CANCELED":
      return expiryTimeMillis > nowMillis ? "CANCELED_BUT_ACTIVE" : "EXPIRED";
    case "SUBSCRIPTION_STATE_PENDING":
    case "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED":
      return "PENDING";
    case "SUBSCRIPTION_STATE_ON_HOLD":
      return "ON_HOLD";
    case "SUBSCRIPTION_STATE_PAUSED":
      return "PAUSED";
    case "SUBSCRIPTION_STATE_EXPIRED":
      return "EXPIRED";
    default:
      return "UNKNOWN";
  }
}

export function publicEntitlement(entitlement, nowMillis = Date.now()) {
  return {
    state: entitlement.state,
    productId: entitlement.productId,
    basePlanId: entitlement.basePlanId,
    expiryTimeMillis: entitlement.expiryTimeMillis,
    lastVerifiedTimeMillis: entitlement.lastVerifiedTimeMillis,
    schemaVersion: entitlement.schemaVersion,
    adFree: ENTITLED_STATES.has(entitlement.state) &&
      Number.isSafeInteger(entitlement.expiryTimeMillis) &&
      entitlement.expiryTimeMillis > nowMillis,
  };
}
