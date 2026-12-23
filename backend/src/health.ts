export type ReadinessChecks = {
  database: "connected" | "unavailable";
  redis: "connected" | "unavailable" | "not_configured";
};

export async function getReadiness(dependencies: {
  database: () => Promise<unknown>;
  redis?: () => Promise<string>;
}): Promise<{ ready: boolean; checks: ReadinessChecks }> {
  const databaseCheck: Promise<ReadinessChecks["database"]> = dependencies.database()
    .then(() => "connected" as const)
    .catch(() => "unavailable" as const);
  const redisCheck: Promise<ReadinessChecks["redis"]> = dependencies.redis
    ? dependencies.redis().then(response => response === "PONG" ? "connected" as const : "unavailable" as const)
      .catch(() => "unavailable" as const)
    : Promise.resolve("not_configured" as const);
  const [database, redis] = await Promise.all([databaseCheck, redisCheck]);
  const ready = database === "connected" && redis !== "unavailable";
  return { ready, checks: { database, redis } };
}
