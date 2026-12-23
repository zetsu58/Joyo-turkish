function runProbeWithTimeout<T>(probe: () => Promise<T>, timeoutMs: number): Promise<T> {
  let timer: NodeJS.Timeout | undefined;
  const timeout = new Promise<never>((_, reject) => {
    timer = setTimeout(() => reject(new Error("HEALTH_CHECK_TIMEOUT")), timeoutMs);
    timer.unref();
  });
  return Promise.race([Promise.resolve().then(probe), timeout]).finally(() => {
    if (timer) clearTimeout(timer);
  });
}

export type ReadinessChecks = {
  database: "connected" | "unavailable";
  redis: "connected" | "unavailable" | "not_configured";
};

export async function getReadiness(dependencies: {
  database: () => Promise<unknown>;
  redis?: () => Promise<string>;
}, timeoutMs = 2_500): Promise<{ ready: boolean; checks: ReadinessChecks }> {
  const databaseCheck: Promise<ReadinessChecks["database"]> = runProbeWithTimeout(dependencies.database, timeoutMs)
    .then(() => "connected" as const)
    .catch(() => "unavailable" as const);
  const redisCheck: Promise<ReadinessChecks["redis"]> = dependencies.redis
    ? runProbeWithTimeout(dependencies.redis, timeoutMs).then(response => response === "PONG" ? "connected" as const : "unavailable" as const)
      .catch(() => "unavailable" as const)
    : Promise.resolve("not_configured" as const);
  const [database, redis] = await Promise.all([databaseCheck, redisCheck]);
  const ready = database === "connected" && redis !== "unavailable";
  return { ready, checks: { database, redis } };
}
