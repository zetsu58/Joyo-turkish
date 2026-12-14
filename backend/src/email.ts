import { config } from "./config.js";
export async function sendVerificationEmail(email: string, code: string) {
  if (!config.RESEND_API_KEY) {
    if (config.NODE_ENV === "production") throw new Error("Email provider is not configured");
    console.info(`[development] Verification code for ${email}: ${code}`);
    return;
  }
  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { Authorization: `Bearer ${config.RESEND_API_KEY}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      from: config.EMAIL_FROM, to: [email], subject: "Joyo e-posta doğrulama kodun",
      html: `<main style="font-family:Arial,sans-serif;max-width:520px;margin:auto"><h1>Joyo</h1><p>Hesabını doğrulamak için bu kodu kullan:</p><strong style="font-size:30px;letter-spacing:8px">${code}</strong><p>Kod 10 dakika geçerlidir. Sen istemediysen bu e-postayı yok say.</p></main>`
    })
  });
  if (!response.ok) throw new Error(`Email delivery failed: ${response.status}`);
}
