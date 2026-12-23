type Env = Record<string, string | undefined>;

const clean = (value: string | undefined): string | undefined => {
  const trimmed = value?.trim();
  return trimmed ? trimmed : undefined;
};

export function validateIntegrationEnvironment(env: Env): void {
  const liveKit = [env.LIVEKIT_URL, env.LIVEKIT_API_KEY, env.LIVEKIT_API_SECRET].map(clean);
  if (liveKit.some(Boolean) && !liveKit.every(Boolean)) {
    throw new Error("LIVEKIT_URL, LIVEKIT_API_KEY and LIVEKIT_API_SECRET must be configured together");
  }
  if (liveKit[0]) {
    let url: URL;
    try { url = new URL(liveKit[0]); } catch { throw new Error("LIVEKIT_URL must be a valid URL"); }
    if (!["https:", "wss:"].includes(url.protocol) || !url.hostname || url.username || url.password || url.search || url.hash) {
      throw new Error("LIVEKIT_URL must use https or wss without credentials, query or fragment");
    }
  }

  const playPackage = clean(env.GOOGLE_PLAY_PACKAGE_NAME);
  const playCredentials = clean(env.GOOGLE_PLAY_SERVICE_ACCOUNT_JSON);
  if (Boolean(playCredentials) !== Boolean(playPackage)) {
    throw new Error("GOOGLE_PLAY_PACKAGE_NAME and GOOGLE_PLAY_SERVICE_ACCOUNT_JSON must be configured together");
  }
  if (playPackage && !/^[a-z][a-z0-9_]*(?:\.[a-z][a-z0-9_]*)+$/.test(playPackage)) {
    throw new Error("GOOGLE_PLAY_PACKAGE_NAME must be a valid Android application ID");
  }
  if (playCredentials) {
    let credentials: unknown;
    try { credentials = JSON.parse(playCredentials); } catch { throw new Error("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON must contain valid JSON"); }
    if (!credentials || typeof credentials !== "object" || Array.isArray(credentials)) {
      throw new Error("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON must be a service-account object");
    }
    const value = credentials as Record<string, unknown>;
    if (value.type !== "service_account" || typeof value.client_email !== "string" ||
        !/^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(value.client_email) ||
        typeof value.private_key !== "string" || !value.private_key.includes("BEGIN PRIVATE KEY") ||
        typeof value.project_id !== "string" || !value.project_id.trim()) {
      throw new Error("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON is missing valid service-account fields");
    }
  }

  const rtdn = [env.GOOGLE_PLAY_RTDN_PUSH_AUDIENCE, env.GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL].map(clean);
  if (rtdn.some(Boolean) && !rtdn.every(Boolean)) {
    throw new Error("GOOGLE_PLAY_RTDN_PUSH_AUDIENCE and GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL must be configured together");
  }
  if (rtdn[0]) {
    let audience: URL;
    try { audience = new URL(rtdn[0]); } catch { throw new Error("GOOGLE_PLAY_RTDN_PUSH_AUDIENCE must be a valid HTTPS URL"); }
    if (audience.protocol !== "https:" || !audience.hostname || audience.username || audience.password || audience.search || audience.hash) {
      throw new Error("GOOGLE_PLAY_RTDN_PUSH_AUDIENCE must use HTTPS without credentials or fragment");
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(rtdn[1] ?? "")) {
      throw new Error("GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL must be a valid email");
    }
  }

  const payoutKey = clean(env.WALLET_PAYOUT_ENCRYPTION_KEY);
  if (payoutKey) {
    const bytes = Buffer.from(payoutKey, "base64");
    if (bytes.length !== 32 || bytes.toString("base64").replace(/=+$/, "") !== payoutKey.replace(/=+$/, "")) {
      throw new Error("WALLET_PAYOUT_ENCRYPTION_KEY must be valid base64 for exactly 32 bytes");
    }
  }

  const storage = [env.S3_BUCKET, env.S3_ACCESS_KEY_ID, env.S3_SECRET_ACCESS_KEY].map(clean);
  if (storage.some(Boolean) && !storage.every(Boolean)) {
    throw new Error("S3_BUCKET, S3_ACCESS_KEY_ID and S3_SECRET_ACCESS_KEY must be configured together");
  }
  const endpoint = clean(env.S3_ENDPOINT);
  if (endpoint) {
    let url: URL;
    try { url = new URL(endpoint); } catch { throw new Error("S3_ENDPOINT must be a valid URL"); }
    if (!url.hostname || url.username || url.password || url.search || url.hash ||
        !["https:", "http:"].includes(url.protocol) ||
        (url.protocol === "http:" && !["localhost", "127.0.0.1"].includes(url.hostname))) {
      throw new Error("S3_ENDPOINT must use HTTPS except for local development and must not contain credentials, query or fragment");
    }
  }
}
