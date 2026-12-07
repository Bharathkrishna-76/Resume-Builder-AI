const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_123";
const BOB_UID = "bob_student_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStudentPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    uid,
    displayName: "Alice Sharma",
    email: "alice@example.com",
    profilePhoto: "https://example.com/alice.png",
    accountStatus: "ACTIVE",
    subscriptionStatus: "FREE",
    aiConsentGranted: false,
    createdAt: now,
    lastLoginAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validResumePayload(uid, resumeId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    resumeId,
    ownerUid: uid,
    title: "Software Engineer Resume",
    category: "IT_PROFESSIONAL",
    templateId: "classic_ats",
    sectionOrder: ["summary", "education", "experience", "skills", "projects"],
    personalInformation: {
      fullName: "Alice Sharma",
      professionalTitle: "Android Developer",
      email: "alice@example.com",
      phone: "+1-555-0100",
      location: "Austin, TX",
      linkedIn: "https://linkedin.com/in/alice",
      github: "https://github.com/alice",
      portfolio: "https://alice.dev",
      website: "",
      summary: "Kotlin and Jetpack Compose engineer.",
      objective: "",
    },
    education: [
      {
        institution: "State University",
        qualification: "B.S. Computer Science",
        specialization: "Software Engineering",
        startYear: "2020",
        endYear: "2024",
        grade: "3.9 GPA",
        description: "Dean's List",
      },
    ],
    experience: [],
    internships: [],
    skills: ["Kotlin", "Jetpack Compose"],
    technicalSkills: ["Android SDK", "Room", "Firestore"],
    softSkills: ["Communication"],
    projects: [],
    certifications: [],
    languages: [],
    achievements: [],
    awards: [],
    volunteerExperience: [],
    references: [],
    revision: 1,
    createdAt: now,
    updatedAt: now,
    lastSyncedAt: now,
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

test("Unauthenticated users cannot read or write student profiles or resumes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("students").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("students").get());
  await assertFails(
    unauthDb
      .collection("students")
      .doc(ALICE_UID)
      .set(validStudentPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .get()
  );
});

test("Student can create, read, update own profile, but cannot self-grant PREMIUM or list students", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("students").doc(ALICE_UID);

  // Create succeeds with FREE status
  await assertSucceeds(profileRef.set(validStudentPayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  // Listing all students is strictly denied (PII protection)
  await assertFails(aliceDb.collection("students").get());

  // Valid partial update succeeds
  await assertSucceeds(
    profileRef.update({
      displayName: "Alice M. Sharma",
      aiConsentGranted: true,
      lastLoginAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Privilege escalation (changing subscriptionStatus to PREMIUM) is denied
  await assertFails(
    profileRef.update({
      subscriptionStatus: "PREMIUM",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field injection is denied
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered future timestamp is denied
  await assertFails(
    profileRef.update({
      displayName: "Future User",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's profile or resumes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("students")
      .doc(ALICE_UID)
      .set(validStudentPayload(ALICE_UID));
    await db
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .doc("res_001")
      .set(validResumePayload(ALICE_UID, "res_001"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("students").doc(ALICE_UID).get());
  await assertFails(
    bobDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .get()
  );
  await assertFails(
    bobDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .doc("res_001")
      .get()
  );
  await assertFails(
    bobDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .doc("res_001")
      .update({
        title: "Hijacked",
        updatedAt: new Date(Date.now() - 500),
      })
  );
  await assertFails(
    bobDb
      .collection("students")
      .doc(ALICE_UID)
      .collection("resumes")
      .doc("res_001")
      .delete()
  );
});

test("Owner can create, list, update, soft-delete, and hard-delete own resumes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const resumesCol = aliceDb
    .collection("students")
    .doc(ALICE_UID)
    .collection("resumes");

  // Empty subcollection list succeeds
  await assertSucceeds(resumesCol.get());

  // Create valid resume
  const resRef = resumesCol.doc("res_101");
  await assertSucceeds(resRef.set(validResumePayload(ALICE_UID, "res_101")));

  // List & orderBy query succeeds
  await assertSucceeds(resumesCol.orderBy("updatedAt", "desc").get());

  // Valid revision-incremented update succeeds
  await assertSucceeds(
    resRef.update({
      title: "Senior Android Engineer Resume",
      templateId: "modern_minimal",
      revision: 2,
      updatedAt: new Date(Date.now() - 1000),
      lastSyncedAt: new Date(Date.now() - 1000),
    })
  );

  // Soft delete succeeds
  await assertSucceeds(
    resRef.update({
      deletedAt: new Date(Date.now() - 500),
      revision: 3,
      updatedAt: new Date(Date.now() - 500),
      lastSyncedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt tampering fails
  await assertFails(
    resRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Invalid category fails
  await assertFails(
    resRef.update({
      category: "INVALID_CATEGORY",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // OwnerUid spoofing on create fails
  await assertFails(
    resumesCol
      .doc("res_spoof")
      .set(validResumePayload(BOB_UID, "res_spoof"))
  );

  // Hard delete succeeds for owner
  await assertSucceeds(resRef.delete());
});
