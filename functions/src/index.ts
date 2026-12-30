import * as admin from "firebase-admin";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onDocumentCreated } from "firebase-functions/v2/firestore";

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-smssyncc-1e5a27ed-599e-49dd-8a0d-73989657ccdb";
const ADMIN_EMAIL = "tiktokamadou2000@gmail.com";
const db = getFirestore(DATABASE_ID);

function assertVerifiedAdmin(auth: { uid: string; token: Record<string, unknown> } | undefined): string {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication is required.");
  }
  const email = typeof auth.token.email === "string" ? auth.token.email.toLowerCase() : "";
  const verified = auth.token.email_verified === true;
  if (email !== ADMIN_EMAIL || !verified) {
    throw new HttpsError("permission-denied", "Only the verified ADMIN account can perform this action.");
  }
  return auth.uid;
}

/**
 * Callable endpoint used to bootstrap the server-side /admins/{uid} document
 * and custom role claim strictly for the verified ADMIN email.
 */
export const syncAdminRole = onCall(async (request) => {
  const adminUid = assertVerifiedAdmin(request.auth);

  await admin.auth().setCustomUserClaims(adminUid, { role: "ADMIN" });

  await db.collection("admins").doc(adminUid).set(
    {
      uid: adminUid,
      email: ADMIN_EMAIL,
      verifiedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await db.collection("users").doc(adminUid).set(
    {
      uid: adminUid,
      email: ADMIN_EMAIL,
      role: "ADMIN",
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { ok: true, role: "ADMIN", uid: adminUid };
});

/**
 * Admin-only callable to revoke or restore a device's SMS synchronization privilege.
 */
export const setDeviceRevocation = onCall(async (request) => {
  assertVerifiedAdmin(request.auth);
  const deviceId = typeof request.data?.deviceId === "string" ? request.data.deviceId.trim() : "";
  const revoked = Boolean(request.data?.revoked);

  if (!/^[a-zA-Z0-9_-]{1,128}$/.test(deviceId)) {
    throw new HttpsError("invalid-argument", "Invalid deviceId format.");
  }

  const deviceRef = db.collection("devices").doc(deviceId);
  const snap = await deviceRef.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Device not found.");
  }

  await deviceRef.update({
    revoked,
    syncEnabled: !revoked,
    updatedAt: FieldValue.serverTimestamp(),
  });

  return { ok: true, deviceId, revoked };
});

/**
 * Admin-only callable to permanently delete a synchronized SMS message.
 */
export const deleteSyncedMessage = onCall(async (request) => {
  assertVerifiedAdmin(request.auth);
  const messageId = typeof request.data?.messageId === "string" ? request.data.messageId.trim() : "";

  if (!/^[a-zA-Z0-9_-]{1,128}$/.test(messageId)) {
    throw new HttpsError("invalid-argument", "Invalid messageId format.");
  }

  const msgRef = db.collection("messages").doc(messageId);
  await msgRef.delete();

  return { ok: true, messageId };
});

/**
 * Server-side audit trigger whenever a new SMS document is stored in Firestore.
 * Keeps device lastSeen authoritative on the backend.
 */
export const onMessageSynced = onDocumentCreated(
  {
    document: "messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    const deviceId = typeof data.deviceId === "string" ? data.deviceId : "";
    if (!/^[a-zA-Z0-9_-]{1,128}$/.test(deviceId)) return;

    await db.collection("devices").doc(deviceId).set(
      {
        lastSeen: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
);
