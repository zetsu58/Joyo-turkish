export type ReadinessChecks = {
  database: "connected" | "unavailable";
  redis: "connected" | "unavailable" | "not_configured";
};

export async function getReadiness(dependencies: {
  database: () => Promise<unknown>;
  redis?: () => Promise<string>;
}): Promise<{ ready: boolean; checks: ReadinessChecks }> {
  let database: ReadinessChecks["database"] = "connected";
  let redis: ReadinessChecks["redis"] = dependencies.redis ? "connected" : "not_configured";
  try { await dependencies.database(); } catch { database = "unavailable"; }
  if (dependencies.redis) {
    try {
      const response = await dependencies.redis();
      if (response !== "PONG") redis = "unavailable";
    } catch { redis = "unavailable"; }
  }
  const ready = database === "connected" && redis !== "unavailable";
  return { ready, checks: { database, redis } };
}
