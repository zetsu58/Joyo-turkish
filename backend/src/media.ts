import { DeleteObjectCommand, HeadObjectCommand, PutObjectCommand, S3Client, GetObjectCommand } from "@aws-sdk/client-s3";
import { getSignedUrl } from "@aws-sdk/s3-request-presigner";
import { randomUUID } from "node:crypto";
import { z } from "zod";
import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { prisma } from "./db.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply) => Promise<string | null>;
const allowedTypes = {
  "image/jpeg": { extension: "jpg", maxBytes: 10 * 1024 * 1024 },
  "image/png": { extension: "png", maxBytes: 10 * 1024 * 1024 },
  "image/webp": { extension: "webp", maxBytes: 10 * 1024 * 1024 },
  "application/pdf": { extension: "pdf", maxBytes: 10 * 1024 * 1024 },
  "video/mp4": { extension: "mp4", maxBytes: 50 * 1024 * 1024 }
} as const;

let storageClient: S3Client | null = null;
function getStorage() {
  const bucket = process.env.S3_BUCKET?.trim();
  const accessKeyId = process.env.S3_ACCESS_KEY_ID?.trim();
  const secretAccessKey = process.env.S3_SECRET_ACCESS_KEY?.trim();
  if (!bucket || !accessKeyId || !secretAccessKey) return null;
  if (!storageClient) {
    const endpoint = process.env.S3_ENDPOINT?.trim();
    storageClient = new S3Client({
      region: process.env.S3_REGION?.trim() || "us-east-1",
      ...(endpoint ? { endpoint, forcePathStyle: true } : {}),
      credentials: { accessKeyId, secretAccessKey }
    });
  }
  return { client: storageClient, bucket };
}

export async function registerMediaRoutes(app: FastifyInstance, authenticate: AuthUser) {
  app.post("/api/v1/media/presign", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const storage = getStorage();
    if (!storage) return reply.code(503).send({ error: "MEDIA_STORAGE_NOT_CONFIGURED" });
    const parsed = z.object({
      mimeType: z.enum(["image/jpeg", "image/png", "image/webp", "application/pdf", "video/mp4"]),
      sizeBytes: z.number().int().positive()
    }).safeParse(req.body);
    if (!parsed.success) return reply.code(400).send({ error: "INVALID_MEDIA_INPUT" });
    const policy = allowedTypes[parsed.data.mimeType];
    if (parsed.data.sizeBytes > policy.maxBytes) return reply.code(413).send({ error: "MEDIA_TOO_LARGE" });

    const objectKey = `users/${userId}/${randomUUID()}.${policy.extension}`;
    const asset = await prisma.mediaAsset.create({
      data: { userId, objectKey, mimeType: parsed.data.mimeType, sizeBytes: parsed.data.sizeBytes, status: "PENDING" }
    });
    try {
      const uploadUrl = await getSignedUrl(storage.client, new PutObjectCommand({
        Bucket: storage.bucket,
        Key: objectKey,
        ContentType: parsed.data.mimeType
      }), { expiresIn: 120 });
      return reply.code(201).send({
        assetId: asset.id,
        uploadUrl,
        method: "PUT",
        requiredHeaders: { "Content-Type": parsed.data.mimeType },
        expiresInSeconds: 120
      });
    } catch (error) {
      await prisma.mediaAsset.delete({ where: { id: asset.id } });
      req.log.error({ err: error, userId }, "media upload URL generation failed");
      return reply.code(503).send({ error: "MEDIA_STORAGE_UNAVAILABLE" });
    }
  });

  app.post("/api/v1/media/:assetId/complete", async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const storage = getStorage();
    if (!storage) return reply.code(503).send({ error: "MEDIA_STORAGE_NOT_CONFIGURED" });
    const params = z.object({ assetId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_MEDIA_ID" });
    const asset = await prisma.mediaAsset.findFirst({ where: { id: params.data.assetId, userId } });
    if (!asset) return reply.code(404).send({ error: "MEDIA_NOT_FOUND" });
    if (asset.status === "READY") return { assetId: asset.id, status: "READY" };

    let head;
    try {
      head = await storage.client.send(new HeadObjectCommand({ Bucket: storage.bucket, Key: asset.objectKey }));
    } catch (error) {
      req.log.warn({ err: error, assetId: asset.id }, "uploaded media object not found");
      return reply.code(409).send({ error: "MEDIA_UPLOAD_NOT_FOUND" });
    }
    if (head.ContentLength !== asset.sizeBytes || head.ContentType !== asset.mimeType) {
      await storage.client.send(new DeleteObjectCommand({ Bucket: storage.bucket, Key: asset.objectKey })).catch(() => undefined);
      await prisma.mediaAsset.update({ where: { id: asset.id }, data: { status: "REJECTED" } });
      return reply.code(422).send({ error: "MEDIA_METADATA_MISMATCH" });
    }
    await prisma.mediaAsset.update({ where: { id: asset.id }, data: { status: "READY" } });
    return { assetId: asset.id, status: "READY", mimeType: asset.mimeType, sizeBytes: asset.sizeBytes };
  });

  app.get("/api/v1/media/:assetId/url", async (req, reply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return;
    const storage = getStorage();
    if (!storage) return reply.code(503).send({ error: "MEDIA_STORAGE_NOT_CONFIGURED" });
    const params = z.object({ assetId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_MEDIA_ID" });
    const asset = await prisma.mediaAsset.findFirst({ where: { id: params.data.assetId, status: "READY" } });
    if (!asset) return reply.code(404).send({ error: "MEDIA_NOT_FOUND" });
    let canRead = asset.userId === userId;
    if (!canRead) {
      const publicAttachment = await prisma.mediaAsset.findFirst({
        where: { id: asset.id, OR: [{ profileAvatar: { isNot: null } }, { momentPost: { isNot: null } }] },
        select: { id: true }
      });
      canRead = Boolean(publicAttachment);
    }
    if (!canRead) {
      const evidence = await prisma.agencyTransferEvidence.findUnique({
        where: { mediaAssetId: asset.id },
        include: { transfer: { select: { publisherId: true, fromAgencyId: true, toAgencyId: true } } }
      });
      if (evidence) {
        canRead = evidence.transfer.publisherId === userId;
        if (!canRead) {
          const manager = await prisma.agencyMember.findFirst({
            where: {
              userId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] },
              agencyId: { in: [evidence.transfer.fromAgencyId, evidence.transfer.toAgencyId] }
            }, select: { id: true }
          });
          canRead = Boolean(manager);
        }
        const adminIds = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
        if (adminIds.has(userId)) canRead = true;
      }
    }
    if (!canRead) {
      const bankOrder = await prisma.coinBankOrder.findFirst({
        where: { evidenceAssetId: asset.id },
        select: { buyerId: true, agencyId: true }
      });
      if (bankOrder) {
        canRead = bankOrder.buyerId === userId;
        if (!canRead) {
          const manager = await prisma.agencyMember.findFirst({
            where: { userId, agencyId: bankOrder.agencyId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] } },
            select: { id: true }
          });
          canRead = Boolean(manager);
        }
        const admins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
        if (admins.has(userId)) canRead = true;
      }
    }
    if (!canRead) {
      const stockRequest = await prisma.agencyCoinStockRequest.findUnique({ where: { evidenceAssetId: asset.id }, select: { agencyId: true } });
      if (stockRequest) {
        const manager = await prisma.agencyMember.findFirst({ where: { userId, agencyId: stockRequest.agencyId, status: "ACTIVE", role: { in: ["OWNER", "ADMIN"] } }, select: { id: true } });
        canRead = Boolean(manager);
        const admins = new Set((process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "").split(",").map(value => value.trim()).filter(Boolean));
        if (admins.has(userId)) canRead = true;
      }
    }
    if (!canRead) return reply.code(404).send({ error: "MEDIA_NOT_FOUND" });
    const url = await getSignedUrl(storage.client, new GetObjectCommand({
      Bucket: storage.bucket, Key: asset.objectKey
    }), { expiresIn: 300 });
    return { assetId: asset.id, url, expiresInSeconds: 300 };
  });
}
