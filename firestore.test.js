const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "tiktokamadou2000@gmail.com";
const DEVICE_A_UID = "user_phone_a";
const DEVICE_B_UID = "user_phone_b";
const DEVICE_A_ID = "dev_phone_a_01";
const DEVICE_B_ID = "dev_phone_b_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(DEVICE_A_UID).get());
  await assertFails(db.collection("devices").where("userId", "==", DEVICE_A_UID).get());
  await assertFails(db.collection("messages").get());
});

test("Device user can create own DEVICE_USER profile but cannot self-assign ADMIN", async () => {
  const db = testEnv.authenticatedContext(DEVICE_A_UID, {
    email: "phone1@example.com",
    email_verified: true,
  }).firestore();
  const ts = pastDate();

  await assertSucceeds(
    db.collection("users").doc(DEVICE_A_UID).set({
      uid: DEVICE_A_UID,
      email: "phone1@example.com",
      displayName: "Phone 1",
      role: "DEVICE_USER",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Role escalation on update must fail
  await assertFails(
    db.collection("users").doc(DEVICE_A_UID).update({
      role: "ADMIN",
      updatedAt: pastDate(1000),
    })
  );

  // Self-assign ADMIN on create must fail
  await assertFails(
    db.collection("users").doc(DEVICE_B_UID).set({
      uid: DEVICE_B_UID,
      email: "phone2@example.com",
      displayName: "Bad User",
      role: "ADMIN",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Spoofed unverified admin email is rejected", async () => {
  const spoofDb = spoofedAdminContext().firestore();
  const ts = pastDate();
  await assertFails(
    spoofDb.collection("users").doc("spoof_999").set({
      uid: "spoof_999",
      email: ADMIN_EMAIL,
      displayName: "Spoof",
      role: "ADMIN",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(spoofDb.collection("messages").get());
});

test("Device registration, ownership isolation, and admin revocation", async () => {
  const userADb = testEnv.authenticatedContext(DEVICE_A_UID, {
    email: "phone1@example.com",
    email_verified: true,
  }).firestore();
  const userBDb = testEnv.authenticatedContext(DEVICE_B_UID, {
    email: "phone2@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = adminContext().firestore();
  const ts = pastDate();

  // Non-existent device check succeeds (allows first-time device registration without PERMISSION_DENIED)
  const freshSnap = await assertSucceeds(userADb.collection("devices").doc("dev_fresh_check_01").get());
  if (freshSnap.exists) {
    throw new Error("Expected fresh device doc not to exist");
  }

  // Register device A
  await assertSucceeds(
    userADb.collection("devices").doc(DEVICE_A_ID).set({
      deviceId: DEVICE_A_ID,
      userId: DEVICE_A_UID,
      userEmail: "phone1@example.com",
      deviceName: "Pixel Personal",
      platform: "android",
      syncEnabled: true,
      revoked: false,
      messageCount: 0,
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered own query succeeds; unfiltered query fails
  await assertSucceeds(
    userADb.collection("devices").where("userId", "==", DEVICE_A_UID).get()
  );
  await assertFails(userADb.collection("devices").get());

  // Cross-user read/update denied
  await assertFails(userBDb.collection("devices").doc(DEVICE_A_ID).get());
  await assertFails(
    userBDb.collection("devices").doc(DEVICE_A_ID).update({
      deviceName: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot revoke or tamper with immutable fields
  await assertFails(
    userADb.collection("devices").doc(DEVICE_A_ID).update({
      revoked: true,
      updatedAt: pastDate(1000),
    })
  );

  // Admin can list all devices and revoke sync access
  await assertSucceeds(adminDb.collection("devices").get());
  await assertSucceeds(
    adminDb.collection("devices").doc(DEVICE_A_ID).update({
      revoked: true,
      syncEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot un-revoke self
  await assertFails(
    userADb.collection("devices").doc(DEVICE_A_ID).update({
      revoked: false,
      syncEnabled: true,
      updatedAt: pastDate(500),
    })
  );
});

test("SMS messages: only active device owner can write; ONLY ADMIN can read, update readStatus, or delete", async () => {
  const userADb = testEnv.authenticatedContext(DEVICE_A_UID, {
    email: "phone1@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = adminContext().firestore();
  const ts = pastDate();

  // Seed active device A
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("devices").doc(DEVICE_A_ID).set({
      deviceId: DEVICE_A_ID,
      userId: DEVICE_A_UID,
      userEmail: "phone1@example.com",
      deviceName: "Galaxy S24",
      platform: "android",
      syncEnabled: true,
      revoked: false,
      messageCount: 0,
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    });
    await ctx.firestore().collection("devices").doc(DEVICE_B_ID).set({
      deviceId: DEVICE_B_ID,
      userId: DEVICE_B_UID,
      userEmail: "phone2@example.com",
      deviceName: "Pixel 8",
      platform: "android",
      syncEnabled: false,
      revoked: false,
      messageCount: 0,
      lastSeen: ts,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const msgId = "msg_sha256_001";
  await assertSucceeds(
    userADb.collection("messages").doc(msgId).set({
      messageId: msgId,
      deviceId: DEVICE_A_ID,
      deviceName: "Galaxy S24",
      userId: DEVICE_A_UID,
      sender: "+212600112233",
      body: "رمز التحقق الخاص بك هو 482910 — Code OTP",
      receivedAt: Date.now() - 2000,
      syncedAt: pastDate(1000),
      readStatus: "unread",
    })
  );

  // Device user with syncEnabled=false cannot upload SMS
  const userBDb = testEnv.authenticatedContext(DEVICE_B_UID, {
    email: "phone2@example.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    userBDb.collection("messages").doc("msg_sha256_002").set({
      messageId: "msg_sha256_002",
      deviceId: DEVICE_B_ID,
      deviceName: "Pixel 8",
      userId: DEVICE_B_UID,
      sender: "Orange",
      body: "Bonjour",
      receivedAt: Date.now() - 2000,
      syncedAt: pastDate(1000),
      readStatus: "unread",
    })
  );

  // Device user CANNOT read synced messages (even their own)
  await assertFails(userADb.collection("messages").doc(msgId).get());
  await assertFails(
    userADb.collection("messages").where("userId", "==", DEVICE_A_UID).get()
  );

  // Ghost field injection fails
  await assertFails(
    userADb.collection("messages").doc("msg_ghost").set({
      messageId: "msg_ghost",
      deviceId: DEVICE_A_ID,
      deviceName: "Galaxy S24",
      userId: DEVICE_A_UID,
      sender: "Bank",
      body: "Alert",
      receivedAt: Date.now() - 2000,
      syncedAt: pastDate(1000),
      readStatus: "unread",
      isVerified: true,
    })
  );

  // Future timestamp fails
  await assertFails(
    userADb.collection("messages").doc("msg_future").set({
      messageId: "msg_future",
      deviceId: DEVICE_A_ID,
      deviceName: "Galaxy S24",
      userId: DEVICE_A_UID,
      sender: "Bank",
      body: "Future",
      receivedAt: Date.now(),
      syncedAt: new Date(Date.now() + 60000),
      readStatus: "unread",
    })
  );

  // Admin can list, read, mark read, and delete
  await assertSucceeds(adminDb.collection("messages").get());
  await assertSucceeds(adminDb.collection("messages").doc(msgId).get());
  await assertSucceeds(
    adminDb.collection("messages").doc(msgId).update({
      readStatus: "read",
    })
  );
  // Admin cannot mutate message body
  await assertFails(
    adminDb.collection("messages").doc(msgId).update({
      body: "Tampered",
    })
  );
  await assertSucceeds(adminDb.collection("messages").doc(msgId).delete());

  // Optional sourceApp / packageName fields for WhatsApp & other messaging apps
  const waMsgId = "msg_wa_001";
  await assertSucceeds(
    userADb.collection("messages").doc(waMsgId).set({
      messageId: waMsgId,
      deviceId: DEVICE_A_ID,
      deviceName: "Galaxy S24",
      userId: DEVICE_A_UID,
      sender: "Ahmed",
      body: "السلام عليكم من واتساب",
      receivedAt: Date.now() - 1500,
      syncedAt: pastDate(500),
      readStatus: "unread",
      sourceApp: "WhatsApp",
      packageName: "com.whatsapp",
    })
  );
  await assertFails(userADb.collection("messages").doc(waMsgId).get());
  await assertSucceeds(adminDb.collection("messages").doc(waMsgId).get());
  await assertFails(
    userADb.collection("messages").doc("msg_wa_bad").set({
      messageId: "msg_wa_bad",
      deviceId: DEVICE_A_ID,
      deviceName: "Galaxy S24",
      userId: DEVICE_A_UID,
      sender: "Ahmed",
      body: "Bad source",
      receivedAt: Date.now() - 1500,
      syncedAt: pastDate(500),
      readStatus: "unread",
      sourceApp: "",
      packageName: "com.whatsapp",
    })
  );
});
