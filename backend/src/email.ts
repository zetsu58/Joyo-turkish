import { config } from "./config.js";
async function sendCodeEmail(email: string, code: string, subject: string, purpose: "verification" | "reset") {
  if (!config.RESEND_API_KEY) {
    if (config.NODE_ENV === "production") throw new Error("Email provider is not configured");
    console.info(`[development] Verification code for ${email}: ${code}`);
    return;
  }
  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { Authorization: `Bearer ${config.RESEND_API_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      from: config.EMAIL_FROM, to: [email], subject,
      html: `<main style="font-family:Arial,sans-serif;max-width:520px;margin:auto"><h1>Joyo</h1><p>${purpose === "verification" ? "Hesabını doğrulamak" : "Şifreni sıfırlamak"} için bu kodu kullan:</p><strong style="font-size:30px;letter-spacing:8px">${code}</strong><p>Kod 10 dakika geçerlidir. Sen istemediysen bu e-postayı yok say.</p></main>`
    })
  });
  if (!response.ok) throw new Error(`Email delivery failed: ${response.status}`);
}

export async function sendVerificationEmail(email: string, code: string) {
  return sendCodeEmail(email, code, "Joyo e-posta doğrulama kodun", "verification");
}

export async function sendPasswordResetEmail(email: string, code: string) {
  return sendCodeEmail(email, code, "Joyo şifre sıfırlama kodun", "reset");
}
