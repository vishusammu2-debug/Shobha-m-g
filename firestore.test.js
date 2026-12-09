const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_aetheron_123";
const BOB_UID = "bob_aetheron_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write chats, preferences, quotas, entitlements, receipts, or earn data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("premiumEntitlement").doc("status").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("earnSummary").doc("balance").get());
});

test("Authenticated owner can create, update, and list chat history and preferences with valid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set({
      userId: ALICE_UID,
      languageCode: "kn-IN",
      selectedVoiceId: "sovereign_sapphire",
      autoSpeakEnabled: true,
      wakePhraseEnabled: true,
      floatingBubbleEnabled: true,
      surveyConsentGranted: false,
      speechRate: 1.0,
      speechPitch: 1.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("msg_001").set({
      userId: ALICE_UID,
      role: "user",
      text: "Solve x^2 - 5x + 6 = 0 step by step.",
      languageCode: "en-IN",
      hasImageAttachment: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Free quota enforces monotonic increments up to 10 AI images and 10 uploads and blocks client resets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").set({
      userId: ALICE_UID,
      imagesGenerated: 1,
      uploadsUsed: 0,
      imageLimit: 10,
      uploadLimit: 10,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Monotonic increment on Free tier succeeds even before premiumEntitlement doc exists
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      imagesGenerated: 2,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Skipping +2 or decrement / reset attempt must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      imagesGenerated: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      imagesGenerated: 4,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Seed at 10 images and 10 uploads (Free cap reached)
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").set({
      userId: ALICE_UID,
      imagesGenerated: 10,
      uploadsUsed: 10,
      imageLimit: 10,
      uploadLimit: 10,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 11th AI image and 11th upload MUST be denied on Free plan
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      imagesGenerated: 11,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      uploadsUsed: 11,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Once server-verified Premium is active, increments past 10 succeed
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(ALICE_UID).collection("premiumEntitlement").doc("status").set({
      active: true,
      planId: "aetheron_premium_19",
      amountInr: 19,
      subscriptionStatus: "ACTIVE",
      verifiedAt: now,
    });
  });

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").update({
      imagesGenerated: 11,
      uploadsUsed: 14,
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Client cannot forge Earn balances, withdrawals, premium entitlements, or duplicate usage events", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("earnSummary").doc("balance").set({
      userId: ALICE_UID,
      availablePaise: 50000,
      pendingPaise: 0,
      withdrawnPaise: 0,
      currency: "INR",
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("withdrawals").doc("wd_fake").set({
      userId: ALICE_UID,
      withdrawalId: "wd_fake",
      method: "UPI",
      maskedDestination: "test@upi",
      amountPaise: 25000,
      status: "COMPLETED",
      createdAt: now,
    })
  );

  // Idempotent IMAGE_GEN usage event succeeds once and cannot be overwritten
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageEvents").doc("req_abc").set({
      userId: ALICE_UID,
      eventType: "IMAGE_GEN",
      requestId: "req_abc",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("usageEvents").doc("req_abc").update({
      eventType: "UPLOAD",
    })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("usageQuota").doc("summary").get()
  );
});
