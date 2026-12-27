import { google } from "googleapis";

export function createPlayApi({ auth } = {}) {
  const googleAuth = auth ?? new google.auth.GoogleAuth({
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
  });
  const publisher = google.androidpublisher({ version: "v3", auth: googleAuth });

  return {
    async getSubscription(packageName, purchaseToken) {
      const response = await publisher.purchases.subscriptionsv2.get({
        packageName,
        token: purchaseToken,
      });
      return response.data;
    },

    async acknowledge(packageName, productId, purchaseToken) {
      await publisher.purchases.subscriptions.acknowledge({
        packageName,
        subscriptionId: productId,
        token: purchaseToken,
        requestBody: {},
      });
    },
  };
}
