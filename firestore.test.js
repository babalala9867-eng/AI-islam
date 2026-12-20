const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_1";
const ADMIN_EMAIL = "kandaharisalab@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Only verified admin can write appConfig, languages, and libraries", async () => {
  const now = new Date(Date.now() - 1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const spoofDb = testEnv.authenticatedContext("spoof", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@test.com", email_verified: true }).firestore();

  const mainPayload = {
    appTitle: "AI Islam",
    shamelaBadge: "Al-Maktaba Al-Shamela",
    welcomeTitle: "Ask any Islamic question",
    welcomeSubtitle: "Fast, referenced answers.",
    askPlaceholder: "Ask AI Islam...",
    scopeNote: "Religious questions only.",
    announcementBanner: "",
    announcementEnabled: false,
    starter1Title: "Tafsir",
    starter1Prompt: "Explain Ayat al-Kursi.",
    starter2Title: "Zakat",
    starter2Prompt: "Explain Zakat.",
    starter3Title: "Duas",
    starter3Prompt: "Morning adhkar.",
    starter4Title: "Sabr",
    starter4Prompt: "Patience in Islam.",
    customSystemPrompt: "",
    emblemIconKey: "rosette",
    themePreset: "emerald_gold",
    updatedAt: now,
  };

  await assertSucceeds(adminDb.collection("appConfig").doc("main").set(mainPayload));
  await assertSucceeds(aliceDb.collection("appConfig").doc("main").get());
  await assertFails(aliceDb.collection("appConfig").doc("main").set(mainPayload));
  await assertFails(spoofDb.collection("appConfig").doc("main").set(mainPayload));

  const libPayload = {
    titleEn: "Tafsir Collection",
    titleAr: "كتب التفسير",
    description: "Classical exegesis.",
    keyWorks: ["Tafsir Ibn Kathir"],
    samplePrompt: "Explain Surah Al-Fatiha.",
    iconKey: "quran",
    enabled: true,
    updatedAt: now,
  };
  await assertSucceeds(adminDb.collection("libraries").doc("tafsir_extra").set(libPayload));
  await assertFails(aliceDb.collection("libraries").doc("tafsir_extra").set(libPayload));
});

test("Support ticket isolation and admin reply rules", async () => {
  const now = new Date(Date.now() - 1000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("supportTickets").doc("t1").set({
      userId: ALICE_UID,
      userEmail: "alice@test.com",
      userName: "Alice",
      category: "help",
      subject: "Need help with Pashto voice",
      message: "Voice recognition stops early.",
      status: "open",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User cannot forge adminReply on create
  await assertFails(
    aliceDb.collection("supportTickets").doc("t2").set({
      userId: ALICE_UID,
      userEmail: "alice@test.com",
      userName: "Alice",
      category: "help",
      subject: "Forged",
      message: "Trying to reply myself",
      status: "open",
      adminReply: "Fake",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's ticket
  await assertFails(bobDb.collection("supportTickets").doc("t1").get());
  // Alice cannot update her ticket to resolved
  await assertFails(aliceDb.collection("supportTickets").doc("t1").update({ status: "resolved", updatedAt: now }));
  // Admin can list and reply
  await assertSucceeds(adminDb.collection("supportTickets").get());
  await assertSucceeds(
    adminDb.collection("supportTickets").doc("t1").update({
      status: "resolved",
      adminReply: "We updated Pashto speech locale.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("appUsers PII is isolated to owner and admin", async () => {
  const now = new Date(Date.now() - 1000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("appUsers").doc(ALICE_UID).set({
      displayName: "Alice",
      email: "alice@test.com",
      preferredLanguage: "en",
      messageCount: 1,
      createdAt: now,
      lastActiveAt: now,
    })
  );
  await assertFails(bobDb.collection("appUsers").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("appUsers").get());
  await assertSucceeds(adminDb.collection("appUsers").get());
});
