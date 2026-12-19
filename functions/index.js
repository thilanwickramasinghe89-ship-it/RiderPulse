"use strict";

// RiderPulse: 6-digit email verification code.
//   sendCode   -> makes a code, stores only a salted hash in Firestore, emails the code
//   verifyCode -> checks the code, then marks the account's email as verified
// Both are callable functions: the app must be signed in (Firebase Auth), nobody else can call them.

const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");
const crypto = require("crypto");
const nodemailer = require("nodemailer");

admin.initializeApp();
// Mumbai: nearest region to Sri Lanka. The app calls the same region (see Account.kt).
setGlobalOptions({ region: "asia-south1", maxInstances: 5, memory: "256MiB" });

const CODE_TTL_MS = 10 * 60 * 1000; // a code works for 10 minutes
const RESEND_MS = 60 * 1000; // one email per minute
const MAX_PER_HOUR = 5; // and at most 5 emails per hour
const MAX_TRIES = 5; // wrong guesses allowed per code

const db = () => admin.firestore();

function hashCode(code, salt, uid) {
  return crypto.createHash("sha256").update(`${salt}:${uid}:${code}`).digest("hex");
}

function sameHash(a, b) {
  const x = Buffer.from(a, "hex");
  const y = Buffer.from(b, "hex");
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

function maskEmail(email) {
  const [name, domain] = email.split("@");
  return `${name.slice(0, 1)}***@${domain}`;
}

function mailer() {
  const user = process.env.SMTP_USER;
  const pass = process.env.SMTP_PASS;
  if (!user || !pass) {
    throw new HttpsError("failed-precondition", "The email service is not set up yet.");
  }
  const port = Number(process.env.SMTP_PORT || 465);
  return nodemailer.createTransport({
    host: process.env.SMTP_HOST || "smtp.gmail.com",
    port,
    secure: port === 465,
    auth: { user, pass },
  });
}

async function sendMail(to, code) {
  const from = process.env.MAIL_FROM || `RiderPulse <${process.env.SMTP_USER}>`;
  const text =
    `Your RiderPulse verification code is ${code}\n\n` +
    `It works for 10 minutes. If you did not create a RiderPulse account, ignore this email.\n\n` +
    `ඔබේ RiderPulse verification code එක: ${code} (මිනිත්තු 10ක් වලංගුයි)`;
  const html =
    `<div style="font-family:Arial,sans-serif;max-width:420px;margin:auto;padding:24px;color:#12201e">` +
    `<h2 style="color:#0b6e5f;margin:0 0 8px">RiderPulse</h2>` +
    `<p style="margin:0 0 16px">Your verification code is</p>` +
    `<div style="font-size:34px;letter-spacing:8px;font-weight:bold;background:#f2f6f5;border-radius:12px;` +
    `padding:16px;text-align:center">${code}</div>` +
    `<p style="color:#4a5c58;font-size:13px">It works for 10 minutes. If you did not create a RiderPulse account, ignore this email.</p>` +
    `<p style="color:#4a5c58;font-size:13px">ඔබේ verification code එක මිනිත්තු 10ක් වලංගුයි.</p></div>`;
  await mailer().sendMail({
    from,
    to,
    subject: `Your RiderPulse code: ${code}`,
    text,
    html,
  });
}

exports.sendCode = onCall(async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign in first.");
  const uid = request.auth.uid;
  const user = await admin.auth().getUser(uid);
  if (!user.email) throw new HttpsError("failed-precondition", "This account has no email address.");
  if (user.emailVerified) return { alreadyVerified: true };

  const code = String(crypto.randomInt(0, 1000000)).padStart(6, "0");
  const salt = crypto.randomBytes(16).toString("hex");
  const ref = db().collection("emailCodes").doc(uid);
  const now = Date.now();

  await db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const d = snap.exists ? snap.data() : {};
    if (d.sentAt && now - d.sentAt < RESEND_MS) {
      const wait = Math.ceil((RESEND_MS - (now - d.sentAt)) / 1000);
      throw new HttpsError("resource-exhausted", `Please wait ${wait} seconds before asking for a new code.`);
    }
    const sameHour = d.hourStart && now - d.hourStart < 60 * 60 * 1000;
    const hourStart = sameHour ? d.hourStart : now;
    const hourCount = sameHour ? d.hourCount || 0 : 0;
    if (hourCount >= MAX_PER_HOUR) {
      throw new HttpsError("resource-exhausted", "Too many codes requested. Try again in an hour.");
    }
    tx.set(ref, {
      hash: hashCode(code, salt, uid),
      salt,
      email: user.email,
      expiresAt: now + CODE_TTL_MS,
      attempts: 0,
      sentAt: now,
      hourStart,
      hourCount: hourCount + 1,
    });
  });

  try {
    await sendMail(user.email, code);
  } catch (e) {
    console.error("sendMail failed", e && e.message);
    await ref.update({ sentAt: 0 }).catch(() => {});
    if (e instanceof HttpsError) throw e;
    throw new HttpsError("internal", "Could not send the email. Check the address and try again.");
  }
  return { sent: true, email: maskEmail(user.email), resendIn: RESEND_MS / 1000 };
});

exports.verifyCode = onCall(async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign in first.");
  const uid = request.auth.uid;
  const code = String((request.data && request.data.code) || "").trim();
  if (!/^\d{6}$/.test(code)) throw new HttpsError("invalid-argument", "Enter the 6-digit code.");

  const ref = db().collection("emailCodes").doc(uid);
  let outcome = "ok";
  let left = 0;

  await db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      outcome = "none";
      return;
    }
    const d = snap.data();
    if (Date.now() > d.expiresAt) {
      tx.delete(ref);
      outcome = "expired";
      return;
    }
    if (d.attempts >= MAX_TRIES) {
      outcome = "locked";
      return;
    }
    if (sameHash(hashCode(code, d.salt, uid), d.hash)) {
      tx.delete(ref);
      outcome = "ok";
      return;
    }
    tx.update(ref, { attempts: d.attempts + 1 });
    left = MAX_TRIES - d.attempts - 1;
    outcome = "wrong";
  });

  if (outcome === "none") throw new HttpsError("failed-precondition", "No code was requested. Tap Send new code.");
  if (outcome === "expired") throw new HttpsError("deadline-exceeded", "This code has expired. Tap Send new code.");
  if (outcome === "locked") throw new HttpsError("permission-denied", "Too many wrong tries. Tap Send new code.");
  if (outcome === "wrong") {
    throw new HttpsError("invalid-argument", left > 0 ? `Wrong code. ${left} tries left.` : "Wrong code. Tap Send new code.");
  }

  await admin.auth().updateUser(uid, { emailVerified: true });
  return { verified: true };
});
