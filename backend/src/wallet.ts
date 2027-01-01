import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { GoogleAuth, OAuth2Client } from "google-auth-library";
import { createCipheriv, createDecipheriv, createHash, randomBytes } from "node:crypto";
import { Prisma } from "@prisma/client";
import { prisma } from "./db.js";
import { getRoomGiftDefinition, isValidGiftIdempotencyKey, roomGiftRequestSchema, roomIdSchema } from "./room-gifts.js";
import { isValidCanonicalUuid, isValidPayoutReference, isValidTurkishIban, isValidWalletIdempotencyKey, isValidWithdrawalAmount, normalizeTurkishIban } from "./wallet-validation.js";
import { decodeCanonicalPubSubData, getCoinProduct, getVipProduct, isValidPlayOrderId, isValidPlayPackageName, isValidPlayPurchaseToken, isValidPubSubMessageId, parseAllowedStatus, parseBoundedAdminLimit, isPlayAccountBoundToUser, isPlaySubscriptionAutoRenewing } from "./play-billing-validation.js";

type AuthUser = (req: FastifyRequest, reply: FastifyReply, allowUnverified?: boolean) => Promise<string | null>;
const sha256 = (value: string) => createHash("sha256").update(value).digest("hex");
const publisherScope = "https://www.googleapis.com/auth/androidpublisher";
let googleAuth: GoogleAuth | null = null;

function getGoogleAuth(): GoogleAuth {
  const raw = process.env.GOOGLE_PLAY_SERVICE_ACCOUNT_JSON;
  if (!raw) throw new Error("PLAY_BILLING_NOT_CONFIGURED");
  if (!googleAuth) googleAuth = new GoogleAuth({ credentials: JSON.parse(raw), scopes: [publisherScope] });
  return googleAuth;
}
async function publisherRequest(path: string, method = "GET"): Promise<any> {
  const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
  if (!packageName) throw new Error("PLAY_BILLING_NOT_CONFIGURED");
  const client = await getGoogleAuth().getClient();
  const tokenResult = await client.getAccessToken();
  const token = typeof tokenResult === "string" ? tokenResult : tokenResult.token;
  if (!token) throw new Error("PLAY_BILLING_AUTH_FAILED");
  const response = await fetch(`https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(packageName)}${path}`, {
    method, headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    ...(method === "POST" ? { body: "{}" } : {})
  });
  if (!response.ok) {
    const body = await response.text();
    throw new Error(`PLAY_API_${response.status}:${body.slice(0, 300)}`);
  }
  return response.status === 204 ? null : response.json();
}
function encryptPayout(value: string): string {
  const rawKey = process.env.WALLET_PAYOUT_ENCRYPTION_KEY;
  if (!rawKey) throw new Error("PAYOUT_ENCRYPTION_NOT_CONFIGURED");
  const key = Buffer.from(rawKey, "base64");
  if (key.length !== 32) throw new Error("PAYOUT_ENCRYPTION_KEY_MUST_BE_32_BYTES_BASE64");
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", key, iv);
  const ciphertext = Buffer.concat([cipher.update(value, "utf8"), cipher.final()]);
  return [iv.toString("base64"), cipher.getAuthTag().toString("base64"), ciphertext.toString("base64")].join(".");
}
function decryptPayout(value: string): string {
  const rawKey = process.env.WALLET_PAYOUT_ENCRYPTION_KEY;
  if (!rawKey) throw new Error("PAYOUT_ENCRYPTION_NOT_CONFIGURED");
  const key = Buffer.from(rawKey, "base64");
  if (key.length !== 32) throw new Error("PAYOUT_ENCRYPTION_KEY_MUST_BE_32_BYTES_BASE64");
  const [ivPart, tagPart, ciphertextPart] = value.split(".");
  if (!ivPart || !tagPart || !ciphertextPart) throw new Error("INVALID_ENCRYPTED_PAYOUT");
  const decipher = createDecipheriv("aes-256-gcm", key, Buffer.from(ivPart, "base64"));
  decipher.setAuthTag(Buffer.from(tagPart, "base64"));
  return Buffer.concat([
    decipher.update(Buffer.from(ciphertextPart, "base64")),
    decipher.final()
  ]).toString("utf8");
}
function effectiveVip(wallet: { vipTier: string; vipExpiresAt: Date | null } | null) {
  if (!wallet || wallet.vipTier === "STANDARD") return { vipTier: "STANDARD", vipExpiresAtMillis: null };
  if (wallet.vipExpiresAt && wallet.vipExpiresAt.getTime() <= Date.now()) {
    return { vipTier: "STANDARD", vipExpiresAtMillis: null };
  }
  return { vipTier: wallet.vipTier, vipExpiresAtMillis: wallet.vipExpiresAt?.getTime() ?? null };
}
function serializeTransaction(tx: any) {
  return {
    id: tx.id, type: tx.type, category: tx.category, status: tx.status,
    amount: tx.amountCoins !== 0n ? Number(tx.amountCoins) : Number(tx.amountDiamonds),
    description: tx.description, referenceCode: tx.referenceCode,
    createdAtMillis: tx.createdAt.getTime()
  };
}
export async function registerWalletRoutes(app: FastifyInstance, authenticate: AuthUser) {
  app.get("/api/v1/wallet", async (req, reply) => {
    const userId = await authenticate(req, reply); if (!userId) return;
    const wallet = await prisma.walletAccount.upsert({
      where: { userId }, create: { userId }, update: {}
    });
    const vip = effectiveVip(wallet);
    return {
      userId, coinBalance: Number(wallet.coinBalance), diamondBalance: Number(wallet.diamondBalance),
      ...vip
    };
  });

  app.get("/api/v1/wallet/transactions", async (req, reply) => {
    const userId = await authenticate(req, reply); if (!userId) return;
    const query = req.query as { category?: string; limit?: string };
    const limit = parseBoundedAdminLimit(query.limit);
    if (limit === null) return reply.code(400).send({ error: "INVALID_LIMIT" });
    const rows = await prisma.walletLedgerEntry.findMany({
      where: { userId, ...(query.category && query.category !== "ALL" ? { category: query.category } : {}) },
      orderBy: { createdAt: "desc" }, take: limit
    });
    return rows.map(serializeTransaction);
  });


  // Server-authoritative room gift settlement. Prices and diamond rewards are
  // fixed here; client-supplied amounts are never accepted.
  app.post("/api/v1/rooms/:roomId/gifts", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (req, reply) => {
    const senderId = await authenticate(req, reply); if (!senderId) return;
    const params = req.params as { roomId?: string };
    const parsedRoomId = roomIdSchema.safeParse(params.roomId);
    const parsedBody = roomGiftRequestSchema.safeParse(req.body);
    const idempotencyKey = req.headers["x-idempotency-key"];
    if (!parsedRoomId.success || !parsedBody.success || !isValidGiftIdempotencyKey(idempotencyKey)) {
      return reply.code(400).send({ error: "INVALID_GIFT_INPUT" });
    }
    const roomId = parsedRoomId.data;
    const { recipientId, giftType } = parsedBody.data;
    if (recipientId === senderId) return reply.code(400).send({ error: "SELF_GIFT_NOT_ALLOWED" });
    const gift = getRoomGiftDefinition(giftType);
    if (!gift) return reply.code(400).send({ error: "UNKNOWN_GIFT_TYPE" });
    try {
      const result = await prisma.$transaction(async (tx) => {
        const prior = await tx.roomGift.findUnique({ where: { idempotencyKey } });
        if (prior) {
          if (prior.senderId !== senderId || prior.roomId !== roomId ||
              prior.recipientId !== recipientId || prior.giftType !== giftType) {
            throw new Error("IDEMPOTENCY_KEY_REUSED");
          }
          const [senderWallet, recipientWallet] = await Promise.all([
            tx.walletAccount.findUnique({ where: { userId: senderId } }),
            tx.walletAccount.findUnique({ where: { userId: recipientId } })
          ]);
          return {
            duplicate: true, giftId: prior.id, coinCost: prior.coinCost.toString(),
            diamondReward: prior.diamondReward.toString(),
            senderCoinBalance: senderWallet?.coinBalance.toString() ?? "0",
            recipientDiamondBalance: recipientWallet?.diamondBalance.toString() ?? "0"
          };
        }
        const room = await tx.voiceRoom.findUnique({ where: { id: roomId } });
        if (!room || !room.isActive) throw new Error("ROOM_NOT_ACTIVE");
        const block = await tx.userBlock.findFirst({
          where: { OR: [{ blockerId: senderId, blockedId: recipientId }, { blockerId: recipientId, blockedId: senderId }] },
          select: { id: true }
        });
        if (block) throw new Error("GIFT_BLOCKED_BY_PRIVACY");
        const [senderMember, recipientMember] = await Promise.all([
          tx.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId, userId: senderId } } }),
          tx.voiceRoomMember.findUnique({ where: { roomId_userId: { roomId, userId: recipientId } } })
        ]);
        if (!senderMember || !recipientMember) throw new Error("ROOM_MEMBERSHIP_REQUIRED");
        const [sender, recipient] = await Promise.all([
          tx.walletAccount.upsert({ where: { userId: senderId }, create: { userId: senderId }, update: {} }),
          tx.walletAccount.upsert({ where: { userId: recipientId }, create: { userId: recipientId }, update: {} })
        ]);
        if (gift.minVip && (sender.vipTier === "STANDARD" ||
            (sender.vipExpiresAt && sender.vipExpiresAt.getTime() <= Date.now()))) {
          throw new Error("VIP_REQUIRED_FOR_GIFT");
        }
        if (sender.coinBalance < gift.coinCost) throw new Error("INSUFFICIENT_COINS");
        const updatedSender = await tx.walletAccount.update({
          where: { userId: senderId }, data: { coinBalance: { decrement: gift.coinCost } }
        });
        const updatedRecipient = await tx.walletAccount.update({
          where: { userId: recipientId }, data: { diamondBalance: { increment: gift.diamondReward } }
        });
        const giftRow = await tx.roomGift.create({ data: {
          roomId, senderId, recipientId, giftType, coinCost: gift.coinCost,
          diamondReward: gift.diamondReward, idempotencyKey
        }});
        await tx.walletLedgerEntry.create({ data: {
          userId: senderId, type: "GIFT_SENT", category: "GIFT", status: "COMPLETED",
          amountCoins: -gift.coinCost, amountDiamonds: 0n,
          coinBalanceAfter: updatedSender.coinBalance, diamondBalanceAfter: updatedSender.diamondBalance,
          description: `${giftType} oda hediyesi gönderildi`, referenceCode: idempotencyKey
        }});
        await tx.walletLedgerEntry.create({ data: {
          userId: recipientId, type: "GIFT_RECEIVED", category: "GIFT", status: "COMPLETED",
          amountCoins: 0n, amountDiamonds: gift.diamondReward,
          coinBalanceAfter: updatedRecipient.coinBalance, diamondBalanceAfter: updatedRecipient.diamondBalance,
          description: `${giftType} oda hediyesi alındı`, referenceCode: idempotencyKey
        }});
        return {
          duplicate: false, giftId: giftRow.id, coinCost: gift.coinCost.toString(),
          diamondReward: gift.diamondReward.toString(),
          senderCoinBalance: updatedSender.coinBalance.toString(),
          recipientDiamondBalance: updatedRecipient.diamondBalance.toString()
        };
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return result;
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "IDEMPOTENCY_KEY_REUSED") return reply.code(409).send({ error: message });
      if (message === "ROOM_NOT_ACTIVE") return reply.code(404).send({ error: message });
      if (message === "GIFT_BLOCKED_BY_PRIVACY") return reply.code(403).send({ error: message });
      if (message === "ROOM_MEMBERSHIP_REQUIRED" || message === "VIP_REQUIRED_FOR_GIFT" ||
          message === "INSUFFICIENT_COINS") return reply.code(409).send({ error: message });
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === "P2002") {
        return reply.code(409).send({ error: "GIFT_ALREADY_PROCESSED" });
      }
      req.log.error({ err: error, roomId, senderId }, "room gift settlement failed");
      return reply.code(409).send({ error: "GIFT_SETTLEMENT_CONFLICT" });
    }
  });

  app.post("/api/v1/billing/play/verify", { config: { rateLimit: { max: 12, timeWindow: "1 minute" } } }, async (req, reply) => {
    const userId = await authenticate(req, reply); if (!userId) return;
    const body = req.body as any;
    const productId = typeof body?.productId === "string" ? body.productId : "";
    const purchaseToken = typeof body?.purchaseToken === "string" ? body.purchaseToken.trim() : "";
    const packageName = typeof body?.packageName === "string" ? body.packageName : "";
    const idempotencyKey = req.headers["x-idempotency-key"];
    if (!isValidPlayPurchaseToken(purchaseToken) || !isValidWalletIdempotencyKey(idempotencyKey)) {
      return reply.code(400).send({ error: "INVALID_PURCHASE_INPUT" });
    }
    const expectedPackage = process.env.GOOGLE_PLAY_PACKAGE_NAME;
    if (!isValidPlayPackageName(expectedPackage) || packageName !== expectedPackage) return reply.code(400).send({ error: "PACKAGE_NAME_MISMATCH" });
    const coins = getCoinProduct(productId);
    const vipTier = getVipProduct(productId);
    if (!coins && !vipTier) return reply.code(400).send({ error: "UNKNOWN_PRODUCT" });
    const tokenHash = sha256(purchaseToken);
    const existing = await prisma.playPurchase.findUnique({ where: { purchaseTokenHash: tokenHash } });
    const priorKey = await prisma.playPurchase.findUnique({ where: { idempotencyKey } });
    if (priorKey && priorKey.purchaseTokenHash !== tokenHash) return reply.code(409).send({ error: "IDEMPOTENCY_KEY_REUSED" });
    if (existing) {
      if (existing.userId !== userId || existing.productId !== productId ||
          (Boolean(coins) && body?.orderId && existing.orderId && existing.orderId !== body.orderId)) {
        return reply.code(409).send({ error: "PURCHASE_ALREADY_CLAIMED" });
      }

      if (vipTier) {
        // Subscription purchase tokens survive renewals. Re-read the authoritative
        // subscriptionsv2 resource so a renewal extends the entitlement without
        // crediting a second VIP purchase or rejecting the changed latestOrderId.
        try {
          const sub = await publisherRequest(`/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`);
          const line = Array.isArray(sub.lineItems) ? sub.lineItems.find((x: any) => x.productId === productId) : null;
          const expiry = line?.expiryTime ? new Date(line.expiryTime) : null;
          if (!line || !expiry || expiry.getTime() <= Date.now() || !String(sub.subscriptionState ?? "").includes("ACTIVE")) {
            return reply.code(409).send({ error: "SUBSCRIPTION_NOT_ACTIVE" });
          }
          const latestOrderId = typeof sub.latestOrderId === "string" ? sub.latestOrderId : existing.orderId;
          const updatedWallet = await prisma.$transaction(async (tx) => {
            await tx.playPurchase.update({
              where: { purchaseTokenHash: tokenHash },
              data: { orderId: latestOrderId }
            });
            return tx.walletAccount.upsert({
              where: { userId },
              create: { userId, vipTier, vipExpiresAt: expiry },
              update: { vipTier, vipExpiresAt: expiry }
            });
          });
          try {
            await publisherRequest(
              `/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:acknowledge`,
              "POST"
            );
          } catch (ackError) {
            req.log.error({ err: ackError, productId, tokenHash }, "Play subscription acknowledgement remains pending");
            return reply.code(503).send({ error: "PLAY_PURCHASE_FINALIZATION_PENDING", retryable: true });
          }
          const vip = effectiveVip(updatedWallet);
          return { verified: true, transactionId: existing.ledgerEntryId, newCoinBalance: Number(updatedWallet.coinBalance), vipAutoRenewing: isPlaySubscriptionAutoRenewing(line), ...vip };
        } catch (refreshError) {
          req.log.error({ err: refreshError, productId }, "Play subscription renewal refresh failed");
          return reply.code(502).send({ error: "PLAY_SUBSCRIPTION_REFRESH_FAILED" });
        }
      }

      try {
        await publisherRequest(
          `/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:consume`,
          "POST"
        );
      } catch (ackError) {
        req.log.error({ err: ackError, productId, tokenHash }, "Play purchase consumption remains pending");
        return reply.code(503).send({ error: "PLAY_PURCHASE_FINALIZATION_PENDING", retryable: true });
      }
      const wallet = await prisma.walletAccount.findUnique({ where: { userId } });
      const vip = effectiveVip(wallet);
      return { verified: true, transactionId: existing.ledgerEntryId, newCoinBalance: wallet ? Number(wallet.coinBalance) : null, vipAutoRenewing: null, ...vip };
    }
    try {
      let purchase: any;
      if (coins) {
        purchase = await publisherRequest(`/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}`);
        if (purchase.purchaseState !== 0) return reply.code(409).send({ error: "PURCHASE_NOT_COMPLETED" });
        if (!isPlayAccountBoundToUser(userId, purchase.obfuscatedExternalAccountId)) {
          return reply.code(409).send({ error: "PLAY_ACCOUNT_MISMATCH" });
        }
        if (body?.orderId != null && (!isValidPlayOrderId(body.orderId) || purchase.orderId !== body.orderId)) return reply.code(409).send({ error: "ORDER_ID_MISMATCH" });
      } else {
        const sub = await publisherRequest(`/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`);
        const line = Array.isArray(sub.lineItems) ? sub.lineItems.find((x: any) => x.productId === productId) : null;
        const expiry = line?.expiryTime ? new Date(line.expiryTime) : null;
        const obfuscatedAccountId = sub.externalAccountIdentifiers?.obfuscatedExternalAccountId;
        if (!isPlayAccountBoundToUser(userId, obfuscatedAccountId)) {
          return reply.code(409).send({ error: "PLAY_ACCOUNT_MISMATCH" });
        }
        if (!line || !expiry || expiry.getTime() <= Date.now() || !String(sub.subscriptionState ?? "").includes("ACTIVE")) {
          return reply.code(409).send({ error: "SUBSCRIPTION_NOT_ACTIVE" });
        }
        purchase = { orderId: sub.latestOrderId ?? null, expiryTime: expiry.toISOString(), autoRenewing: isPlaySubscriptionAutoRenewing(line) };
      }
      const orderId = typeof purchase.orderId === "string" ? purchase.orderId : null;
      const ledger = await prisma.$transaction(async (tx) => {
        const prior = await tx.playPurchase.findUnique({ where: { purchaseTokenHash: tokenHash } });
        if (prior) {
          if (prior.userId !== userId || prior.productId !== productId ||
              (Boolean(coins) && orderId && prior.orderId && prior.orderId !== orderId)) {
            throw new Error("PURCHASE_ALREADY_CLAIMED");
          }
          return tx.walletLedgerEntry.findUniqueOrThrow({ where: { id: prior.ledgerEntryId } });
        }
        const wallet = await tx.walletAccount.upsert({ where: { userId }, create: { userId }, update: {} });
        const expiry = vipTier ? new Date(purchase.expiryTime) : null;
        const updated = await tx.walletAccount.update({
          where: { userId },
          data: coins ? { coinBalance: { increment: BigInt(coins) } } : {
            vipTier, vipExpiresAt: expiry
          }
        });
        const entry = await tx.walletLedgerEntry.create({ data: {
          userId, type: coins ? "PLAY_PURCHASE" : "VIP_SUBSCRIPTION", category: coins ? "RECHARGE" : "VIP",
          status: "COMPLETED", amountCoins: BigInt(coins ?? 0), amountDiamonds: 0n,
          coinBalanceAfter: updated.coinBalance, diamondBalanceAfter: updated.diamondBalance,
          description: coins ? `${coins} jeton Google Play yüklemesi` : `${vipTier} aboneliği`,
          referenceCode: orderId ?? idempotencyKey
        }});
        await tx.playPurchase.create({ data: {
          userId, productId, purchaseTokenHash: tokenHash, orderId,
          idempotencyKey, ledgerEntryId: entry.id, purchaseTime: new Date()
        }});
        return entry;
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      try {
        if (coins) await publisherRequest(`/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:consume`, "POST");
        else await publisherRequest(`/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(purchaseToken)}:acknowledge`, "POST");
      } catch (ackError) {
        req.log.error({ err: ackError, productId, tokenHash }, "Play purchase finalization remains pending");
        return reply.code(503).send({ error: "PLAY_PURCHASE_FINALIZATION_PENDING", retryable: true });
      }
      const wallet = await prisma.walletAccount.findUniqueOrThrow({ where: { userId } });
      const vip = effectiveVip(wallet);
      return { verified: true, transactionId: ledger.id, newCoinBalance: Number(wallet.coinBalance), vipAutoRenewing: vipTier ? purchase.autoRenewing === true : null, ...vip };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message.includes("PLAY_BILLING_NOT_CONFIGURED")) return reply.code(503).send({ error: "PLAY_BILLING_NOT_CONFIGURED" });
      if (message.includes("PURCHASE_ALREADY_CLAIMED")) return reply.code(409).send({ error: "PURCHASE_ALREADY_CLAIMED" });
      req.log.error({ err: error, productId }, "Play receipt verification failed");
      return reply.code(502).send({ error: "PLAY_RECEIPT_VERIFICATION_FAILED" });
    }
  });

  app.post("/api/v1/wallet/withdrawals", { config: { rateLimit: { max: 3, timeWindow: "1 hour" } } }, async (req, reply) => {
    const userId = await authenticate(req, reply); if (!userId) return;
    const body = req.body as any;
    const iban = normalizeTurkishIban(body?.ibanOrAccount);
    const amount = body?.diamondsAmount;
    const idempotencyKey = req.headers["x-idempotency-key"];
    if (!isValidTurkishIban(iban) || !isValidWithdrawalAmount(amount) ||
        !isValidWalletIdempotencyKey(idempotencyKey)) {
      return reply.code(400).send({ error: "INVALID_WITHDRAWAL_INPUT" });
    }
    const user = await prisma.user.findUnique({
      where: { id: userId },
      select: {
        payoutVerifiedAt: true,
        identityVerifications: {
          where: { status: "VERIFIED", revokedAt: null },
          select: { id: true },
          take: 1
        }
      }
    });
    if (!user?.payoutVerifiedAt || user.identityVerifications.length === 0) {
      return reply.code(403).send({ error: "PAYOUT_IDENTITY_NOT_VERIFIED" });
    }
    let encryptedIban: string;
    try { encryptedIban = encryptPayout(iban); }
    catch (error) {
      req.log.error({ err: error }, "payout encryption is not configured");
      return reply.code(503).send({ error: "PAYOUT_NOT_CONFIGURED" });
    }
    try {
      const result = await prisma.$transaction(async (tx) => {
        const prior = await tx.withdrawalRequest.findUnique({ where: { idempotencyKey } });
        if (prior) {
          if (prior.userId !== userId || prior.amountDiamonds !== BigInt(amount) ||
              decryptPayout(prior.encryptedIban) !== iban) {
            throw new Error("IDEMPOTENCY_KEY_CONFLICT");
          }
          return prior;
        }
        const wallet = await tx.walletAccount.findUnique({ where: { userId } });
        if (!wallet || wallet.diamondBalance < BigInt(amount)) throw new Error("INSUFFICIENT_DIAMONDS");
        const updated = await tx.walletAccount.update({ where: { userId }, data: { diamondBalance: { decrement: BigInt(amount) } } });
        const entry = await tx.walletLedgerEntry.create({ data: {
          userId, type: "WITHDRAWAL_REQUEST", category: "WITHDRAWAL", status: "PENDING",
          amountCoins: 0n, amountDiamonds: -BigInt(amount), coinBalanceAfter: updated.coinBalance,
          diamondBalanceAfter: updated.diamondBalance, description: "Elmas çekim talebi (incelemede)",
          referenceCode: idempotencyKey
        }});
        return tx.withdrawalRequest.create({ data: {
          userId, amountDiamonds: BigInt(amount), encryptedIban, idempotencyKey, ledgerEntryId: entry.id
        }});
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return {
        id: result.ledgerEntryId, type: "WITHDRAWAL_REQUEST", category: "WITHDRAWAL", status: "PENDING",
        amount: -amount, description: "Elmas çekim talebi alındı; manuel inceleme bekliyor.",
        referenceCode: idempotencyKey, createdAtMillis: result.createdAt.getTime()
      };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "INSUFFICIENT_DIAMONDS") return reply.code(409).send({ error: message });
      if (message === "IDEMPOTENCY_KEY_CONFLICT") return reply.code(409).send({ error: message });
      req.log.error({ err: error }, "withdrawal request failed");
      return reply.code(409).send({ error: "WITHDRAWAL_REQUEST_CONFLICT" });
    }
  });

  // Google Play RTDN push endpoint. Pub/Sub must be configured for authenticated
  // push with the dedicated service account and audience below.
  app.post("/api/v1/billing/play/rtdn", { config: { rateLimit: { max: 120, timeWindow: "1 minute" } } }, async (req, reply) => {
    const audience = process.env.GOOGLE_PLAY_RTDN_PUSH_AUDIENCE;
    const expectedEmail = process.env.GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL;
    const authorization = req.headers.authorization;
    if (!audience || !expectedEmail || typeof authorization !== "string" || !authorization.startsWith("Bearer ")) {
      return reply.code(401).send({ error: "RTDN_PUSH_AUTH_NOT_CONFIGURED" });
    }
    let claims: any;
    try {
      const ticket = await new OAuth2Client().verifyIdToken({ idToken: authorization.slice(7), audience });
      claims = ticket.getPayload();
    } catch {
      return reply.code(401).send({ error: "INVALID_RTDN_PUSH_TOKEN" });
    }
    if (!claims?.email_verified || claims.email !== expectedEmail) {
      return reply.code(403).send({ error: "UNAUTHORIZED_RTDN_PUSH_IDENTITY" });
    }

    const envelope = req.body as any;
    const messageId = envelope?.message?.messageId;
    const encoded = envelope?.message?.data;
    if (!isValidPubSubMessageId(messageId) || typeof encoded !== "string") {
      return reply.code(400).send({ error: "INVALID_RTDN_ENVELOPE" });
    }
    const decodedPayload = decodeCanonicalPubSubData(encoded);
    if (decodedPayload === null) return reply.code(400).send({ error: "INVALID_RTDN_PAYLOAD" });
    let notification: any;
    try { notification = JSON.parse(decodedPayload); }
    catch { return reply.code(400).send({ error: "INVALID_RTDN_PAYLOAD" }); }
    if (!notification || typeof notification !== "object" || Array.isArray(notification)) {
      return reply.code(400).send({ error: "INVALID_RTDN_PAYLOAD" });
    }
    const packageName = process.env.GOOGLE_PLAY_PACKAGE_NAME;
    if (!isValidPlayPackageName(packageName) || notification?.packageName !== packageName) {
      return reply.code(400).send({ error: "RTDN_PACKAGE_MISMATCH" });
    }
    const subNotice = notification?.subscriptionNotification;
    const voidedNotice = notification?.voidedPurchaseNotification;
    const purchaseToken = typeof subNotice?.purchaseToken === "string" ? subNotice.purchaseToken :
      typeof voidedNotice?.purchaseToken === "string" ? voidedNotice.purchaseToken : "";
    const productId = typeof subNotice?.subscriptionId === "string" ? subNotice.subscriptionId : "";
    const notificationType = subNotice?.notificationType != null ? String(subNotice.notificationType) :
      voidedNotice ? "VOIDED_PURCHASE" : "OTHER";
    if (purchaseToken && !isValidPlayPurchaseToken(purchaseToken)) {
      return reply.code(400).send({ error: "INVALID_RTDN_PURCHASE_TOKEN" });
    }
    const purchaseTokenHash = purchaseToken ? sha256(purchaseToken) : null;
    let event: any;
    try {
      event = await prisma.playRtdnEvent.create({ data: {
        messageId, packageName, notificationType, purchaseTokenHash, payload: notification
      }});
    } catch (error) {
      if (!(error instanceof Prisma.PrismaClientKnownRequestError) || error.code !== "P2002") throw error;
      event = await prisma.playRtdnEvent.findUnique({ where: { messageId } });
      if (event?.processedAt) return { received: true, duplicate: true };
      if (!event) throw error;
    }

    try {
      if (subNotice) {
        if (!isValidPlayPurchaseToken(purchaseToken) || !productId || !getVipProduct(productId)) {
          throw new Error("UNSUPPORTED_SUBSCRIPTION_NOTIFICATION");
        }
        const ownedPurchase = await prisma.playPurchase.findUnique({ where: { purchaseTokenHash: sha256(purchaseToken) } });
        if (!ownedPurchase || ownedPurchase.productId !== productId) {
          // Retry delivery: the client may not yet have submitted its first receipt.
          throw new Error("SUBSCRIPTION_PURCHASE_NOT_YET_LINKED");
        }
        const sub = await publisherRequest(`/purchases/subscriptionsv2/tokens/${encodeURIComponent(purchaseToken)}`);
        const line = Array.isArray(sub.lineItems) ? sub.lineItems.find((x: any) => x.productId === productId) : null;
        const expiry = line?.expiryTime ? new Date(line.expiryTime) : null;
        const state = String(sub.subscriptionState ?? "");
        const revokedOrExpired = Number(subNotice.notificationType) === 12 ||
          Number(subNotice.notificationType) === 13 || state.includes("REVOKED") || state.includes("EXPIRED");
        const entitled = !revokedOrExpired && Boolean(expiry && expiry.getTime() > Date.now()) &&
          (state.includes("ACTIVE") || state.includes("CANCELED") || state.includes("IN_GRACE_PERIOD"));
        await prisma.$transaction(async (tx) => {
          const wallet = await tx.walletAccount.findUnique({ where: { userId: ownedPurchase.userId } });
          if (!wallet) return;
          const currentExpiry = wallet.vipExpiresAt?.getTime() ?? 0;
          const notifiedExpiry = expiry?.getTime() ?? 0;
          // Ignore stale notifications for an older token/period.
          if (currentExpiry > notifiedExpiry) return;
          await tx.walletAccount.update({ where: { userId: ownedPurchase.userId }, data: entitled && expiry ? {
            vipTier: getVipProduct(productId)!, vipExpiresAt: expiry
          } : { vipTier: "STANDARD", vipExpiresAt: null } });
        });
      } else if (voidedNotice) {
        // Persist the voided notice. Wallet balances are changed only by an
        // explicitly authorized reconciliation action below.
        await prisma.playVoidedPurchase.upsert({
          where: { messageId },
          create: {
            messageId,
            purchaseTokenHash: purchaseToken ? sha256(purchaseToken) : null,
            orderId: typeof voidedNotice.orderId === "string" ? voidedNotice.orderId : null,
            productType: Number.isInteger(voidedNotice.productType) ? voidedNotice.productType : null,
            refundType: Number.isInteger(voidedNotice.refundType) ? voidedNotice.refundType : null
          },
          update: {}
        });
        req.log.warn({ messageId }, "Google Play voided purchase queued for authorized reconciliation");
      }
      await prisma.playRtdnEvent.update({ where: { messageId }, data: { processedAt: new Date(), lastError: null } });
      return { received: true, processed: true };
    } catch (error) {
      const message = error instanceof Error ? error.message : "RTDN_PROCESSING_FAILED";
      await prisma.playRtdnEvent.update({ where: { messageId }, data: { lastError: message.slice(0, 500) } });
      req.log.error({ err: error, messageId }, "Google Play RTDN processing failed; Pub/Sub should retry");
      return reply.code(503).send({ error: "RTDN_PROCESSING_FAILED" });
    }
  });

  // Administrative refund reconciliation is protected by a server-side UUID
  // allowlist. Never infer administrator rights from client-supplied fields.
  const reconciliationAdmins = new Set(
    (process.env.WALLET_RECONCILIATION_ADMIN_USER_IDS ?? "")
      .split(",").map((value) => value.trim()).filter(Boolean)
  );
  const requireReconciliationAdmin = async (req: FastifyRequest, reply: FastifyReply) => {
    const userId = await authenticate(req, reply);
    if (!userId) return null;
    if (!reconciliationAdmins.has(userId)) {
      reply.code(403).send({ error: "ADMIN_ACCESS_REQUIRED" });
      return null;
    }
    return userId;
  };

  const payoutVerificationAdmins = new Set(
    (process.env.PAYOUT_VERIFICATION_ADMIN_USER_IDS ?? "")
      .split(",").map(value => value.trim()).filter(Boolean)
  );
  const requirePayoutVerificationAdmin = async (req: FastifyRequest, reply: FastifyReply) => {
    const adminId = await authenticate(req, reply);
    if (!adminId) return null;
    if (!payoutVerificationAdmins.has(adminId)) {
      reply.code(403).send({ error: "PAYOUT_VERIFICATION_ADMIN_REQUIRED" });
      return null;
    }
    return adminId;
  };

  app.post("/api/v1/admin/wallet/users/:userId/payout-verification", async (req, reply) => {
    const adminId = await requirePayoutVerificationAdmin(req, reply); if (!adminId) return;
    const params = z.object({ userId: z.string().uuid() }).safeParse(req.params);
    const body = z.object({ verificationId: z.string().uuid() }).strict().safeParse(req.body);
    if (!params.success || !body.success) return reply.code(400).send({ error: "INVALID_PAYOUT_VERIFICATION_INPUT" });
    const verification = await prisma.identityVerification.findFirst({
      where: {
        id: body.data.verificationId,
        userId: params.data.userId,
        status: "VERIFIED",
        revokedAt: null,
        verifiedAt: { lte: new Date() }
      },
      select: { id: true, verifiedAt: true }
    });
    if (!verification) return reply.code(409).send({ error: "ACTIVE_IDENTITY_VERIFICATION_REQUIRED" });
    const updated = await prisma.user.updateMany({
      where: { id: params.data.userId, status: "ACTIVE" },
      data: { payoutVerifiedAt: verification.verifiedAt }
    });
    if (updated.count !== 1) return reply.code(404).send({ error: "ACTIVE_USER_NOT_FOUND" });
    req.log.info({ adminId, userId: params.data.userId, verificationId: verification.id }, "payout identity verified");
    return { verified: true, payoutVerifiedAt: verification.verifiedAt.toISOString() };
  });

  app.delete("/api/v1/admin/wallet/users/:userId/payout-verification", async (req, reply) => {
    const adminId = await requirePayoutVerificationAdmin(req, reply); if (!adminId) return;
    const params = z.object({ userId: z.string().uuid() }).safeParse(req.params);
    if (!params.success) return reply.code(400).send({ error: "INVALID_USER_ID" });
    const updated = await prisma.user.updateMany({
      where: { id: params.data.userId },
      data: { payoutVerifiedAt: null }
    });
    if (!updated.count) return reply.code(404).send({ error: "USER_NOT_FOUND" });
    req.log.info({ adminId, userId: params.data.userId }, "payout identity verification revoked");
    return { verified: false };
  });

  app.get("/api/v1/admin/billing/play/voided-purchases", async (req, reply) => {
    const adminId = await requireReconciliationAdmin(req, reply); if (!adminId) return;
    const query = req.query as { status?: string; limit?: string };
    const allowedStatuses = ["PENDING", "REVIEW_REQUIRED", "REVERSED", "IGNORED"] as const;
    const status = parseAllowedStatus(query.status, allowedStatuses, "PENDING");
    const limit = parseBoundedAdminLimit(query.limit);
    if (status === null) return reply.code(400).send({ error: "INVALID_STATUS" });
    if (limit === null) return reply.code(400).send({ error: "INVALID_LIMIT" });
    const rows = await prisma.playVoidedPurchase.findMany({
      where: { status }, orderBy: { createdAt: "asc" }, take: limit
    });
    const results = await Promise.all(rows.map(async (row) => {
      const purchase = row.purchaseTokenHash
        ? await prisma.playPurchase.findUnique({ where: { purchaseTokenHash: row.purchaseTokenHash } })
        : row.orderId ? await prisma.playPurchase.findUnique({ where: { orderId: row.orderId } }) : null;
      const original = purchase
        ? await prisma.walletLedgerEntry.findUnique({ where: { id: purchase.ledgerEntryId } })
        : null;
      return {
        id: row.id, messageId: row.messageId, orderId: row.orderId,
        productType: row.productType, refundType: row.refundType, status: row.status,
        createdAtMillis: row.createdAt.getTime(),
        matchedPurchase: purchase ? {
          productId: purchase.productId, userId: purchase.userId,
          purchaseTimeMillis: purchase.purchaseTime.getTime(),
          originalCoins: original ? original.amountCoins.toString() : null,
          originalLedgerStatus: original?.status ?? null
        } : null
      };
    }));
    return results;
  });

  app.post("/api/v1/admin/billing/play/voided-purchases/:id/reconcile", async (req, reply) => {
    const adminId = await requireReconciliationAdmin(req, reply); if (!adminId) return;
    const params = req.params as { id?: string };
    const body = req.body as { action?: string };
    const id = typeof params.id === "string" ? params.id : "";
    if (!isValidCanonicalUuid(id) || !["REVERSE", "REVIEW", "IGNORE"].includes(body?.action ?? "")) {
      return reply.code(400).send({ error: "INVALID_RECONCILIATION_INPUT" });
    }
    const action = body.action!;
    const record = await prisma.playVoidedPurchase.findUnique({ where: { id } });
    if (!record) return reply.code(404).send({ error: "VOIDED_PURCHASE_NOT_FOUND" });
    if (record.status === "REVERSED") return { reconciled: true, status: "REVERSED", reversalLedgerEntryId: record.reversalLedgerEntryId };
    if (record.status === "IGNORED") return reply.code(409).send({ error: "VOIDED_PURCHASE_ALREADY_IGNORED" });

    if (action === "REVIEW" || action === "IGNORE") {
      const updated = await prisma.playVoidedPurchase.updateMany({
        where: { id, status: { in: ["PENDING", "REVIEW_REQUIRED"] } },
        data: { status: action === "REVIEW" ? "REVIEW_REQUIRED" : "IGNORED", reviewedByUserId: adminId, reviewedAt: new Date() }
      });
      if (!updated.count) return reply.code(409).send({ error: "RECONCILIATION_STATE_CHANGED" });
      return { reconciled: true, status: action === "REVIEW" ? "REVIEW_REQUIRED" : "IGNORED" };
    }

    if (!record.purchaseTokenHash && !record.orderId) {
      return reply.code(409).send({ error: "PURCHASE_REFERENCE_MISSING" });
    }
    try {
      const result = await prisma.$transaction(async (tx) => {
        const current = await tx.playVoidedPurchase.findUniqueOrThrow({ where: { id } });
        if (current.status === "REVERSED") {
          return { status: "REVERSED", reversalLedgerEntryId: current.reversalLedgerEntryId };
        }
        const claimed = await tx.playVoidedPurchase.updateMany({
          where: { id, status: { in: ["PENDING", "REVIEW_REQUIRED"] } },
          data: { status: "REVERSED", reviewedByUserId: adminId, reviewedAt: new Date() }
        });
        if (claimed.count !== 1) throw new Error("RECONCILIATION_STATE_CHANGED");
        const purchase = current.purchaseTokenHash
          ? await tx.playPurchase.findUnique({ where: { purchaseTokenHash: current.purchaseTokenHash } })
          : current.orderId ? await tx.playPurchase.findUnique({ where: { orderId: current.orderId } }) : null;
        if (!purchase) throw new Error("PURCHASE_NOT_FOUND_FOR_VOID");
        if (getCoinProduct(purchase.productId) === null) throw new Error("NON_COIN_PURCHASE_REQUIRES_MANUAL_REVIEW");
        const original = await tx.walletLedgerEntry.findUnique({ where: { id: purchase.ledgerEntryId } });
        if (!original || original.type !== "PLAY_PURCHASE" || original.amountCoins <= 0n || original.status !== "COMPLETED") {
          throw new Error("ORIGINAL_CREDIT_NOT_REVERSIBLE");
        }
        const wallet = await tx.walletAccount.findUnique({ where: { userId: purchase.userId } });
        if (!wallet) throw new Error("WALLET_NOT_FOUND");
        // If refunded coins were already spent, the balance may become negative.
        // This records the debt instead of silently minting or dropping value.
        const updatedWallet = await tx.walletAccount.update({
          where: { userId: purchase.userId },
          data: { coinBalance: { decrement: original.amountCoins } }
        });
        const reversal = await tx.walletLedgerEntry.create({ data: {
          userId: purchase.userId, type: "PLAY_REFUND_REVERSAL", category: "REFUND", status: "COMPLETED",
          amountCoins: -original.amountCoins, amountDiamonds: 0n,
          coinBalanceAfter: updatedWallet.coinBalance, diamondBalanceAfter: updatedWallet.diamondBalance,
          description: "Google Play iade/iptal bakiyesi düzeltmesi",
          referenceCode: current.messageId
        }});
        await tx.playVoidedPurchase.update({
          where: { id },
          data: { reversalLedgerEntryId: reversal.id }
        });
        return { status: "REVERSED", reversalLedgerEntryId: reversal.id, newCoinBalance: Number(updatedWallet.coinBalance) };
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return { reconciled: true, ...result };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      const known = ["RECONCILIATION_STATE_CHANGED", "PURCHASE_NOT_FOUND_FOR_VOID", "NON_COIN_PURCHASE_REQUIRES_MANUAL_REVIEW", "ORIGINAL_CREDIT_NOT_REVERSIBLE", "WALLET_NOT_FOUND"];
      if (known.includes(message)) return reply.code(409).send({ error: message });
      const latest = await prisma.playVoidedPurchase.findUnique({ where: { id } });
      if (latest?.status === "REVERSED") return { reconciled: true, status: "REVERSED", reversalLedgerEntryId: latest.reversalLedgerEntryId };
      req.log.error({ err: error, voidedPurchaseId: id }, "Play voided purchase reconciliation failed");
      return reply.code(409).send({ error: "RECONCILIATION_FAILED" });
    }
  });

  app.get("/api/v1/admin/wallet/withdrawals", async (req, reply) => {
    const adminId = await requireReconciliationAdmin(req, reply); if (!adminId) return;
    const query = req.query as { status?: string; limit?: string };
    const allowed = ["PENDING", "APPROVED", "REJECTED", "PAID"] as const;
    const status = parseAllowedStatus(query.status, allowed, "PENDING");
    const limit = parseBoundedAdminLimit(query.limit);
    if (status === null) return reply.code(400).send({ error: "INVALID_STATUS" });
    if (limit === null) return reply.code(400).send({ error: "INVALID_LIMIT" });
    const rows = await prisma.withdrawalRequest.findMany({
      where: { status }, orderBy: { createdAt: "asc" }, take: limit
    });
    try {
      return rows.map((row) => ({
        id: row.id, userId: row.userId, amountDiamonds: row.amountDiamonds.toString(),
        iban: decryptPayout(row.encryptedIban), status: row.status,
        createdAtMillis: row.createdAt.getTime(), reviewedAtMillis: row.reviewedAt?.getTime() ?? null,
        paidAtMillis: row.paidAt?.getTime() ?? null, payoutReference: row.payoutReference
      }));
    } catch (error) {
      req.log.error({ err: error }, "withdrawal payout decryption failed");
      return reply.code(503).send({ error: "PAYOUT_DECRYPTION_NOT_CONFIGURED" });
    }
  });

  app.post("/api/v1/admin/wallet/withdrawals/:id/review", async (req, reply) => {
    const adminId = await requireReconciliationAdmin(req, reply); if (!adminId) return;
    const params = req.params as { id?: string };
    const body = req.body as { action?: string };
    const id = typeof params.id === "string" ? params.id : "";
    if (!isValidCanonicalUuid(id) || !["APPROVE", "REJECT"].includes(body?.action ?? "")) {
      return reply.code(400).send({ error: "INVALID_WITHDRAWAL_REVIEW_INPUT" });
    }
    try {
      const result = await prisma.$transaction(async (tx) => {
        const request = await tx.withdrawalRequest.findUnique({ where: { id } });
        if (!request) throw new Error("WITHDRAWAL_NOT_FOUND");
        if (request.status !== "PENDING") throw new Error("WITHDRAWAL_NOT_PENDING");
        const claimed = await tx.withdrawalRequest.updateMany({
          where: { id, status: "PENDING" },
          data: { status: body.action === "APPROVE" ? "APPROVED" : "REJECTED", reviewedAt: new Date(), reviewedByUserId: adminId }
        });
        if (claimed.count !== 1) throw new Error("WITHDRAWAL_NOT_PENDING");
        if (body.action === "APPROVE") {
          await tx.walletLedgerEntry.update({ where: { id: request.ledgerEntryId }, data: { status: "APPROVED", description: "Elmas çekim talebi onaylandı; ödeme bekliyor." } });
          return { status: "APPROVED" };
        }
        const wallet = await tx.walletAccount.findUnique({ where: { userId: request.userId } });
        if (!wallet) throw new Error("WALLET_NOT_FOUND");
        const updatedWallet = await tx.walletAccount.update({
          where: { userId: request.userId },
          data: { diamondBalance: { increment: request.amountDiamonds } }
        });
        await tx.walletLedgerEntry.create({ data: {
          userId: request.userId, type: "WITHDRAWAL_REJECTED_REFUND", category: "WITHDRAWAL",
          status: "COMPLETED", amountCoins: 0n, amountDiamonds: request.amountDiamonds,
          coinBalanceAfter: updatedWallet.coinBalance, diamondBalanceAfter: updatedWallet.diamondBalance,
          description: "Reddedilen çekim talebi elmas iadesi",
          referenceCode: request.idempotencyKey
        }});
        await tx.walletLedgerEntry.update({ where: { id: request.ledgerEntryId }, data: { status: "REJECTED", description: "Elmas çekim talebi reddedildi; tutar iade edildi." } });
        return { status: "REJECTED", refundedDiamonds: request.amountDiamonds.toString(), newDiamondBalance: updatedWallet.diamondBalance.toString() };
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return { reviewed: true, ...result };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "WITHDRAWAL_NOT_FOUND") return reply.code(404).send({ error: message });
      if (message === "WITHDRAWAL_NOT_PENDING" || message === "WALLET_NOT_FOUND") return reply.code(409).send({ error: message });
      req.log.error({ err: error, withdrawalId: id }, "withdrawal review failed");
      return reply.code(409).send({ error: "WITHDRAWAL_REVIEW_FAILED" });
    }
  });

  app.post("/api/v1/admin/wallet/withdrawals/:id/mark-paid", async (req, reply) => {
    const adminId = await requireReconciliationAdmin(req, reply); if (!adminId) return;
    const params = req.params as { id?: string };
    const body = req.body as { payoutReference?: string };
    const id = typeof params.id === "string" ? params.id : "";
    const payoutReference = typeof body?.payoutReference === "string" ? body.payoutReference.trim() : "";
    if (!isValidCanonicalUuid(id) || !isValidPayoutReference(payoutReference)) {
      return reply.code(400).send({ error: "INVALID_PAYOUT_CONFIRMATION" });
    }
    try {
      await prisma.$transaction(async (tx) => {
        const request = await tx.withdrawalRequest.findUnique({ where: { id } });
        if (!request) throw new Error("WITHDRAWAL_NOT_FOUND");
        if (request.status !== "APPROVED") throw new Error("WITHDRAWAL_NOT_APPROVED");
        const claimed = await tx.withdrawalRequest.updateMany({
          where: { id, status: "APPROVED" },
          data: { status: "PAID", paidAt: new Date(), payoutReference, reviewedByUserId: adminId }
        });
        if (claimed.count !== 1) throw new Error("WITHDRAWAL_NOT_APPROVED");
        await tx.walletLedgerEntry.update({
          where: { id: request.ledgerEntryId },
          data: { status: "COMPLETED", description: "Elmas çekim ödemesi manuel olarak tamamlandı." }
        });
      }, { isolationLevel: Prisma.TransactionIsolationLevel.Serializable });
      return { paid: true, status: "PAID", payoutReference };
    } catch (error) {
      const message = error instanceof Error ? error.message : "";
      if (message === "WITHDRAWAL_NOT_FOUND") return reply.code(404).send({ error: message });
      if (message === "WITHDRAWAL_NOT_APPROVED") return reply.code(409).send({ error: message });
      req.log.error({ err: error, withdrawalId: id }, "withdrawal settlement confirmation failed");
      return reply.code(409).send({ error: "WITHDRAWAL_SETTLEMENT_FAILED" });
    }
  });

}
