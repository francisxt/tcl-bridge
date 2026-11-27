const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-tclvoice-ced3868a-74a3-43e1-9a41-91e02aae9649";
const ALICE_UID = "alice_tcl_user";
const BOB_UID = "bob_other_user";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function getDb(context) {
  return context.firestore({ databaseId: DATABASE_ID });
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

test("Unauthenticated user cannot read or write tv_commands or tv_devices", async () => {
  const unauthDb = getDb(testEnv.unauthenticatedContext());
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tv_commands`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_1").set({
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      source: "remote_app",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tv_devices`).get());
});

test("Authenticated owner can create, query, complete once, and delete tv_commands matching Kotlin payloads", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const created = new Date(Date.now() - 5000);

  // Mirrors CloudBridgeRepository.enqueueCommand() payload (no @DocumentId `id`, no null optional keys)
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_youtube_1").set({
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      actionCode: "open_youtube",
      source: "remote_app",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mirrors CloudBridgeRepository.observeCommands() and observePendingCommands()
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).orderBy("createdAt", "desc").limit(30).get()
  );
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).where("status", "==", "PENDING").get()
  );

  // Mirrors CloudBridgeRepository.markCommandCompleted() partial update
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_youtube_1").update({
      status: "EXECUTED",
      resultMessage: "YouTube abierto correctamente",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: cannot update once EXECUTED
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_youtube_1").update({
      status: "FAILED",
      resultMessage: "Tampered after completion",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can delete command history item
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_youtube_1").delete()
  );
});

test("Rejects shadow fields, @DocumentId id field, future timestamps, and non-PENDING initial status", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const now = new Date(Date.now() - 1000);

  // Shadow field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_shadow").set({
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      source: "remote_app",
      status: "PENDING",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Forbidden @DocumentId 'id' field in payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_id_field").set({
      id: "cmd_id_field",
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      source: "remote_app",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-PENDING status on create
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_skip_state").set({
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      source: "remote_app",
      status: "EXECUTED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp tampering
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_commands`).doc("cmd_future").set({
      userId: ALICE_UID,
      phrase: "Abre YouTube",
      source: "remote_app",
      status: "PENDING",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or writing Alice's commands and devices", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = getDb(ctx);
    await db.collection(`users/${ALICE_UID}/tv_commands`).doc("alice_cmd").set({
      userId: ALICE_UID,
      phrase: "Abre Netflix",
      source: "alexa_cloud",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    });
    await db.collection(`users/${ALICE_UID}/tv_devices`).doc("tcl_living_room").set({
      userId: ALICE_UID,
      deviceName: "TCL Google TV Sala",
      deviceRole: "TV_RECEIVER",
      online: true,
      createdAt: created,
      updatedAt: created,
    });
  });

  const bobDb = getDb(testEnv.authenticatedContext(BOB_UID));
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tv_commands`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tv_commands`).doc("alice_cmd").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/tv_commands`).doc("alice_cmd").update({
      status: "EXECUTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/tv_devices`).get());
});

test("Authenticated owner can register and update tv_devices while protecting immutable fields", async () => {
  const aliceDb = getDb(testEnv.authenticatedContext(ALICE_UID));
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_devices`).doc("tcl_tv_1").set({
      userId: ALICE_UID,
      deviceName: "TCL Google TV",
      deviceRole: "TV_RECEIVER",
      online: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/tv_devices`).doc("tcl_tv_1").update({
      deviceRole: "REMOTE_CONTROLLER",
      online: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/tv_devices`).doc("tcl_tv_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
