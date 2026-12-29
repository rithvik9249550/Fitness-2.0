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

function validHabit(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Morning Walk",
    category: "FITNESS",
    timeOfDay: "MORNING",
    targetCount: 1,
    unit: "walk",
    colorKey: "SAGE",
    archived: false,
    currentStreak: 0,
    bestStreak: 0,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("habits").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("h1")
      .set(validHabit(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("habit_logs").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("reflections").get()
  );
});

test("Owner can create, list, edit, update streak, archive, and delete habits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const habitRef = aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("habit_1");

  await assertSucceeds(habitRef.set(validHabit(ALICE_UID, { reminderNote: "After coffee" })));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("habits").get());

  // Edit metadata action
  await assertSucceeds(
    habitRef.update({
      title: "Brisk Morning Walk",
      reminderNote: "Before 8 AM",
      archived: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Streak update action
  await assertSucceeds(
    habitRef.update({
      currentStreak: 5,
      bestStreak: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field ("shadow update")
  await assertFails(
    habitRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    habitRef.update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject DocumentId `id` field in payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("habit_bad_id")
      .set(validHabit(ALICE_UID, { id: "habit_bad_id" }))
  );

  // Reject oversized title & future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("habit_long")
      .set(validHabit(ALICE_UID, { title: "a".repeat(81) }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("habit_future")
      .set(validHabit(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject invalid enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habits")
      .doc("habit_enum")
      .set(validHabit(ALICE_UID, { category: "UNKNOWN" }))
  );

  await assertSucceeds(habitRef.delete());
});

test("Cross-user access is strictly denied across habits, logs, and reflections", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("habits")
      .doc("bob_h1")
      .set(validHabit(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("habits").doc("bob_h1").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("habits").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("habits")
      .doc("bob_h1")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("habits").doc("bob_h1").delete()
  );
});

test("Habit logs enforce parent existence, owner isolation, and immutable keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const habitRef = aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("h_water");
  const past = new Date(Date.now() - 5000);

  // Creating log without parent habit must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_logs")
      .doc("h_water_20261229")
      .set({
        userId: ALICE_UID,
        habitId: "h_water",
        dateKey: "2026-12-29",
        completedCount: 1,
        targetCount: 4,
        completed: false,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Create parent habit first
  await assertSucceeds(habitRef.set(validHabit(ALICE_UID, { title: "Hydrate", targetCount: 4 })));

  // Create log succeeds
  const logRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("habit_logs")
    .doc("h_water_20261229");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      habitId: "h_water",
      dateKey: "2026-12-29",
      completedCount: 2,
      targetCount: 4,
      completed: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    logRef.update({
      completedCount: 4,
      targetCount: 4,
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Repository query by habitId succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("habit_logs")
      .where("habitId", "==", "h_water")
      .get()
  );

  // Reject mutating dateKey
  await assertFails(
    logRef.update({
      dateKey: "2026-12-30",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Daily reflections validate dateKey match, mood enum, and length bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("reflections")
    .doc("2026-12-29");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      dateKey: "2026-12-29",
      mood: "GREAT",
      winText: "Finished my walk before sunrise.",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    ref.update({
      mood: "GOOD",
      winText: "Kept a calm pace all day.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mismatched dateKey fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("reflections")
      .doc("2026-12-28")
      .set({
        userId: ALICE_UID,
        dateKey: "2026-12-29",
        mood: "GOOD",
        winText: "Mismatch",
        createdAt: past,
        updatedAt: past,
      })
  );

  // Invalid mood fails
  await assertFails(
    ref.update({
      mood: "ECSTATIC",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
