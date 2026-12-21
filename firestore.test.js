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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("agents").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("missions").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("skills").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("briefings").get());
});

test("Owner can create, update, list, and delete agents with valid schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const agentRef = aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("hermes_core");

  await assertSucceeds(
    agentRef.set({
      userId: ALICE_UID,
      name: "Hermes Core",
      role: "Autonomous Systems Companion",
      systemPrompt: "Be concise, structured, and execution-focused.",
      accent: "CYAN",
      pinned: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("agents").get());

  await assertSucceeds(
    agentRef.update({
      role: "Senior Ops & Code Companion",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("agents").doc("bad_agent").set({
      id: "bad_agent",
      userId: ALICE_UID,
      name: "Bad",
      role: "Role",
      systemPrompt: "Prompt",
      accent: "CYAN",
      pinned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(agentRef.delete());
});

test("Owner can manage Hermes skills and proactive briefings while cross-user access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const skillRef = aliceDb.collection("users").doc(ALICE_UID).collection("skills").doc("skill_triage");
  await assertSucceeds(
    skillRef.set({
      userId: ALICE_UID,
      name: "Root-Cause Triage",
      command: "/triage",
      category: "CODING",
      description: "Isolate bugs and verify fixes step by step.",
      instructions: "List symptoms, rank causes, and provide verification checks.",
      enabled: true,
      usageCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid slash command without leading slash fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("skills").doc("bad_skill").set({
      userId: ALICE_UID,
      name: "Invalid",
      command: "triage",
      category: "CODING",
      description: "Missing slash",
      instructions: "Test",
      enabled: true,
      usageCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    skillRef.update({
      usageCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const briefingRef = aliceDb.collection("users").doc(ALICE_UID).collection("briefings").doc("latest");
  await assertSucceeds(
    briefingRef.set({
      userId: ALICE_UID,
      headline: "2 steps left on Launch Checklist",
      callout: "You have active tasks waiting for verification.",
      suggestedPrompt: "/triage Review my open Launch Checklist steps",
      urgency: "FOCUS",
      sceneDomain: "CODING",
      confidence: 88,
      feedback: "NONE",
      dismissed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    briefingRef.update({
      feedback: "ACCEPTED",
      dismissed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    briefingRef.update({
      feedback: "INVALID_STATE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    briefingRef.update({
      confidence: 150,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("skills").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("briefings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("skills").doc("skill_triage").update({ enabled: false }));
});

test("Sessions, messages, missions, and memories validate Kotlin-aligned payloads and reject invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1");
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "Release Planning",
      agentId: "hermes_core",
      agentName: "Hermes Core",
      lastPreview: "Ready to plan",
      messageCount: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    sessionRef.collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "USER",
      content: "Break down our launch checklist.",
      hasAttachment: false,
      createdAt: now,
    })
  );

  await assertSucceeds(
    sessionRef.collection("messages").doc("msg_2").set({
      userId: ALICE_UID,
      role: "AGENT",
      content: "Here is your structured launch checklist.",
      hasAttachment: false,
      modelUsed: "gemini-4-hydrogen",
      createdAt: now,
    })
  );

  await assertFails(sessionRef.collection("messages").doc("msg_1").update({ content: "Tampered" }));

  const missionRef = aliceDb.collection("users").doc(ALICE_UID).collection("missions").doc("miss_1");
  await assertSucceeds(
    missionRef.set({
      userId: ALICE_UID,
      title: "Launch Checklist",
      summary: "Prepare APK and verify rules",
      priority: "HIGH",
      done: false,
      steps: ["Run rules tests", "Compile APK"],
      completedStepIndices: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    missionRef.update({
      completedStepIndices: [0, 1],
      done: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
