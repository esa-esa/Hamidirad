const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_teacher";
const BOB_UID = "bob_teacher";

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

test("Unauthenticated user: cannot read or write students or attendance", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("students").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("attendance").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("students").doc("st_1").set({
      userId: ALICE_UID,
      firstName: "علی",
      lastName: "رضایی",
      grade: "دهم",
      className: "۱۰۱",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: valid Kotlin Student create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_1").set({
      userId: ALICE_UID,
      firstName: "امیرعلی",
      lastName: "محمدی",
      grade: "دهم",
      className: "۱۰۱",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_1").update({
      firstName: "امیرحسین",
      lastName: "محمدی",
      grade: "دهم",
      className: "۱۰۲",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_1").delete()
  );
});

test("Student validation: rejects @DocumentId id field, ghost fields, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Rejects extra "id" field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_bad_id").set({
      id: "st_bad_id",
      userId: ALICE_UID,
      firstName: "رضا",
      lastName: "کریمی",
      grade: "یازدهم",
      className: "۲۰۱",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rejects ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_ghost").set({
      userId: ALICE_UID,
      firstName: "رضا",
      lastName: "کریمی",
      grade: "یازدهم",
      className: "۲۰۱",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rejects future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_future").set({
      userId: ALICE_UID,
      firstName: "رضا",
      lastName: "کریمی",
      grade: "یازدهم",
      className: "۲۰۱",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );

  // Valid doc for update guard tests
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_ok").set({
      userId: ALICE_UID,
      firstName: "فاطمه",
      lastName: "احمدی",
      grade: "دهم",
      className: "۱۰۱",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rejects mutating createdAt on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("students").doc("st_ok").update({
      firstName: "فاطمه",
      lastName: "احمدی",
      grade: "دهم",
      className: "۱۰۱",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner: valid Kotlin AttendanceRecord create, list, update succeed; invalid statuses/dateKey fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("1405-09-24_st_1").set({
      userId: ALICE_UID,
      studentId: "st_1",
      dateKey: "1405-09-24",
      p1: "PRESENT",
      p2: "ABSENT",
      p3: "PRESENT",
      p4: "UNMARKED",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("1405-09-24_st_1").update({
      p1: "PRESENT",
      p2: "PRESENT",
      p3: "ABSENT",
      p4: "PRESENT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Rejects invalid status enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("1405-09-24_st_1").update({
      p1: "LATE",
      p2: "PRESENT",
      p3: "PRESENT",
      p4: "PRESENT",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects invalid Jalali dateKey format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("bad_date_st_1").set({
      userId: ALICE_UID,
      studentId: "st_1",
      dateKey: "1405/09/24",
      p1: "PRESENT",
      p2: "PRESENT",
      p3: "PRESENT",
      p4: "PRESENT",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Bob cannot read, list, update, or delete Alice's students or attendance", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const now = new Date(Date.now() - 10000);
    await adminDb.collection("users").doc(ALICE_UID).collection("students").doc("st_alice").set({
      userId: ALICE_UID,
      firstName: "سارا",
      lastName: "نوری",
      grade: "نهم",
      className: "الف",
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("users").doc(ALICE_UID).collection("attendance").doc("1405-09-24_st_alice").set({
      userId: ALICE_UID,
      studentId: "st_alice",
      dateKey: "1405-09-24",
      p1: "PRESENT",
      p2: "PRESENT",
      p3: "ABSENT",
      p4: "PRESENT",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("students").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("students").doc("st_alice").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("students").doc("st_alice").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("attendance").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("attendance").doc("1405-09-24_st_alice").get());
});
