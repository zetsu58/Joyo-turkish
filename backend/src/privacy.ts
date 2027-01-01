import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { z } from "zod";
import { prisma } from "./db.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply) => Promise<string | null>;

const privacyPatch = z.object({
  anonymousEverywhere: z.boolean().optional(),
  hiddenRoomIdentity: z.boolean().optional(),
  anonymousLeaderboard: z.boolean().optional(),
  invisibleRoomEntry: z.boolean().optional(),
  hideWinnerNotifications: z.boolean().optional(),
  protectProfile: z.boolean().optional(),
  hideAge: z.boolean().optional(),
  messageCloudSyncEnabled: z.boolean().optional(),
  hideCharmLevel: z.boolean().optional(),
  hidePublisherBadge: z.boolean().optional(),
  hideProfileViewHistory: z.boolean().optional(),
  disableGreeting: z.boolean().optional()
}).strict().refine(value => Object.keys(value).length > 0, {
  message: "At least one privacy preference is required"
});

const privacySelect = {
  anonymousEverywhere: true,
  hiddenRoomIdentity: true,
  anonymousLeaderboard: true,
  invisibleRoomEntry: true,
  hideWinnerNotifications: true,
  protectProfile: true,
  hideAge: true,
  messageCloudSyncEnabled: true,
  hideCharmLevel: true,
  hidePublisherBadge: true,
  hideProfileViewHistory: true,
  disableGreeting: true
} as const;

export async function registerPrivacyRoutes(app: FastifyInstance, authenticate: AuthUser) {
  app.get("/api/v1/privacy/me", {
    config: { rateLimit: { max: 60, timeWindow: "1 minute" } }
  }, async (req, reply) => {
    reply.header("Cache-Control", "private, no-store");
    reply.header("Vary", "Authorization");
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const profile = await prisma.profile.upsert({
      where: { userId },
      create: { userId },
      update: {},
      select: privacySelect
    });
    return profile;
  });

  app.patch("/api/v1/privacy/me", {
    config: { rateLimit: { max: 30, timeWindow: "1 minute" } }
  }, async (req, reply) => {
    reply.header("Cache-Control", "private, no-store");
    reply.header("Vary", "Authorization");
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const parsed = privacyPatch.safeParse(req.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: "INVALID_PRIVACY_SETTINGS", details: parsed.error.flatten() });
    }
    const profile = await prisma.profile.upsert({
      where: { userId },
      create: { userId, ...parsed.data },
      update: parsed.data,
      select: privacySelect
    });
    return profile;
  });
}
