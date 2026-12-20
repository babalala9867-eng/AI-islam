const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write conversations, messages, or bookmarks", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      title: "Unauthorized",
      shamelaCategoryId: "all",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
});

test("Owner can create, update, pin, rename, and list conversations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  await assertSucceeds(
    convRef.set({
      title: "Tafsir Ayat al-Kursi",
      shamelaCategoryId: "tafsir",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get());

  await assertSucceeds(convRef.update({ pinned: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(convRef.update({ title: "Ayat al-Kursi Notes", updatedAt: new Date(Date.now() - 500) }));

  // Reject ghost field & immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_ghost").set({
      id: "conv_ghost",
      title: "Bad",
      shamelaCategoryId: "all",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    convRef.update({ createdAt: new Date(Date.now() - 100), updatedAt: new Date(Date.now() - 100) })
  );
  // Reject future timestamp
  await assertFails(
    convRef.update({ title: "Future", updatedAt: new Date(Date.now() + 60000) })
  );
});

test("Cross-user access to conversations and messages is denied", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const bobConv = ctx.firestore().collection("users").doc(BOB_UID).collection("conversations").doc("bob_conv");
    await bobConv.set({
      title: "Bob Private",
      shamelaCategoryId: "fiqh",
      pinned: false,
      createdAt: created,
      updatedAt: created,
    });
    await bobConv.collection("messages").doc("m1").set({
      role: "user",
      text: "Private question",
      shamelaCategoryId: "fiqh",
      bookmarked: false,
      failed: false,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("conversations").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("conversations").doc("bob_conv").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("conversations").doc("bob_conv").collection("messages").get()
  );
});

test("Owner can create, update, bookmark, and delete messages & bookmarks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const msgRef = aliceDb
    .collection("users").doc(ALICE_UID)
    .collection("conversations").doc("conv_1")
    .collection("messages").doc("msg_1");

  await assertSucceeds(
    msgRef.set({
      role: "model",
      text: "According to Tafsir Ibn Kathir...",
      shamelaCategoryId: "tafsir",
      bookmarked: false,
      failed: false,
      hasImage: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(msgRef.update({ bookmarked: true, updatedAt: new Date(Date.now() - 500) }));
  // Cannot mutate role
  await assertFails(msgRef.update({ role: "user", updatedAt: new Date(Date.now() - 400) }));

  const bmRef = aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("msg_1");
  await assertSucceeds(
    bmRef.set({
      conversationId: "conv_1",
      messageId: "msg_1",
      text: "According to Tafsir Ibn Kathir...",
      shamelaCategoryId: "tafsir",
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get());
  await assertFails(bmRef.update({ text: "Tampered" }));
  await assertSucceeds(bmRef.delete());
});
