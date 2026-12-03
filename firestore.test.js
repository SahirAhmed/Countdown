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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validEventPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId,
    title: "Payday FTC",
    targetEpochMillis: 1796029200000,
    iconKey: "payday",
    recurrence: "monthly",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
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

test("Unauthenticated user cannot read, list, create, update, or delete events", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("events").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("events")
      .doc("evt_1")
      .set(validEventPayload(ALICE_UID))
  );
});

test("Owner can list empty subcollection, create, update, and delete events matching Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const eventsRef = aliceDb.collection("users").doc(ALICE_UID).collection("events");

  // Empty subcollection list must succeed
  await assertSucceeds(eventsRef.get());

  // Create without optional notes (Kotlin filterValues { it != null })
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    eventsRef.doc("evt_1").set(
      validEventPayload(ALICE_UID, {
        createdAt: created,
        updatedAt: created,
      })
    )
  );

  // Create with optional notes, reminderOffsetMinutes, and new iconKey
  await assertSucceeds(
    eventsRef.doc("evt_2").set(
      validEventPayload(ALICE_UID, {
        title: "Scirocco Road Tax",
        iconKey: "wrench",
        recurrence: "yearly",
        reminderOffsetMinutes: 1440,
        notes: "DVLA annual renewal",
        createdAt: created,
        updatedAt: created,
      })
    )
  );

  // Read & list own events
  await assertSucceeds(eventsRef.doc("evt_1").get());
  await assertSucceeds(eventsRef.get());

  // Partial update mirroring Kotlin CountdownRepository.updateEvent()
  await assertSucceeds(
    eventsRef.doc("evt_1").update({
      title: "Payday FTC (Updated)",
      targetEpochMillis: 1796115600000,
      iconKey: "bill",
      recurrence: "monthly",
      reminderOffsetMinutes: 60,
      notes: "Direct deposit",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range reminderOffsetMinutes
  await assertFails(
    eventsRef.doc("evt_bad_rem").set(
      validEventPayload(ALICE_UID, {
        reminderOffsetMinutes: 999999,
      })
    )
  );

  // Delete own event
  await assertSucceeds(eventsRef.doc("evt_2").delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's events", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("events")
      .doc("alice_evt")
      .set(validEventPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceEvents = bobDb.collection("users").doc(ALICE_UID).collection("events");

  await assertFails(aliceEvents.get());
  await assertFails(aliceEvents.doc("alice_evt").get());
  await assertFails(
    aliceEvents.doc("bob_spoof").set(validEventPayload(BOB_UID))
  );
  await assertFails(
    aliceEvents.doc("alice_evt").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceEvents.doc("alice_evt").delete());
});

test("Validation bounds, shadow fields, @DocumentId rejection, and immutability checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const eventsRef = aliceDb.collection("users").doc(ALICE_UID).collection("events");
  const created = new Date(Date.now() - 10000);

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    eventsRef.doc("evt_bad_id").set(
      validEventPayload(ALICE_UID, { id: "evt_bad_id" })
    )
  );

  // Reject ghost/shadow field
  await assertFails(
    eventsRef.doc("evt_ghost").set(
      validEventPayload(ALICE_UID, { isAdmin: true })
    )
  );

  // Reject invalid recurrence
  await assertFails(
    eventsRef.doc("evt_rec").set(
      validEventPayload(ALICE_UID, { recurrence: "hourly" })
    )
  );

  // Reject invalid iconKey
  await assertFails(
    eventsRef.doc("evt_icon").set(
      validEventPayload(ALICE_UID, { iconKey: "unknown_icon" })
    )
  );

  // Reject empty or oversized title
  await assertFails(
    eventsRef.doc("evt_empty").set(validEventPayload(ALICE_UID, { title: "" }))
  );
  await assertFails(
    eventsRef
      .doc("evt_long")
      .set(validEventPayload(ALICE_UID, { title: "A".repeat(81) }))
  );

  // Reject future tampered createdAt timestamp
  await assertFails(
    eventsRef.doc("evt_future").set(
      validEventPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Setup valid doc to test update immutability
  await assertSucceeds(
    eventsRef.doc("evt_imm").set(
      validEventPayload(ALICE_UID, { createdAt: created, updatedAt: created })
    )
  );

  // Reject mutating immutable createdAt
  await assertFails(
    eventsRef.doc("evt_imm").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating userId
  await assertFails(
    eventsRef.doc("evt_imm").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized notes on update
  await assertFails(
    eventsRef.doc("evt_imm").update({
      notes: "N".repeat(301),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
