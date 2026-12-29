export function exitToStore() {
  const storeUrl = window.PLAYABLE_AD_CONFIG.storeUrl.trim();
  if (typeof window.ExitApi?.exit === "function") {
    window.ExitApi.exit();
    return { status: "exit-requested" };
  }
  if (storeUrl && /^https:\/\/play\.google\.com\//.test(storeUrl)) {
    window.location.assign(storeUrl);
    return { status: "navigating" };
  }
  return { status: "destination-missing" };
}
