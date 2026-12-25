const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ELDER_UID = "elder_101";
const CAREGIVER_UID = "caregiver_202";
const STRANGER_UID = "stranger_303";
const INVITE_CODE = "VMA8K4P2";
const LINK_ID = `${ELDER_UID}_${CAREGIVER_UID}`;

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

test("Unauthenticated user cannot read or write any caregiver portal collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ELDER_UID).get());
  await assertFails(unauthDb.collection("care_invites").doc(INVITE_CODE).get());
  await assertFails(unauthDb.collection("caregiver_links").get());
  await assertFails(unauthDb.collection(`users/${ELDER_UID}/shared_medicines`).get());
  await assertFails(unauthDb.collection(`users/${ELDER_UID}/missed_alerts`).get());
});

test("User profile & care invite: owner creates, updates; stranger blocked from listing invites", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    elderDb.collection("users").doc(ELDER_UID).set({
      userId: ELDER_UID,
      displayName: "Lakshmi Devi",
      careCode: INVITE_CODE,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    elderDb.collection("care_invites").doc(INVITE_CODE).set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(strangerDb.collection("users").doc(ELDER_UID).get());
  await assertFails(strangerDb.collection("care_invites").get());
  await assertSucceeds(strangerDb.collection("care_invites").doc(INVITE_CODE).get());
});

test("Caregiver linking & privilege escalation guards: caregiver cannot self-approve or self-grant permissions", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    elderDb.collection("care_invites").doc(INVITE_CODE).set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject caregiver attempting to self-approve or self-grant edit permissions
  await assertFails(
    caregiverDb.collection("caregiver_links").doc(LINK_ID).set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Ananya",
      relation: "Daughter",
      inviteCode: INVITE_CODE,
      status: "APPROVED",
      canViewSchedule: true,
      canViewDoseStatus: true,
      canReceiveMissedAlerts: true,
      canEditReminders: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid PENDING request with all privacy permissions initially false
  await assertSucceeds(
    caregiverDb.collection("caregiver_links").doc(LINK_ID).set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Ananya",
      relation: "Daughter",
      inviteCode: INVITE_CODE,
      status: "PENDING",
      canViewSchedule: false,
      canViewDoseStatus: false,
      canReceiveMissedAlerts: false,
      canEditReminders: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Caregiver cannot update their own link to APPROVED
  await assertFails(
    caregiverDb.collection("caregiver_links").doc(LINK_ID).update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Primary user approves and sets granular privacy toggles
  await assertSucceeds(
    elderDb.collection("caregiver_links").doc(LINK_ID).update({
      status: "APPROVED",
      canViewSchedule: true,
      canViewDoseStatus: true,
      canReceiveMissedAlerts: true,
      canEditReminders: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Scoped queries succeed, unfiltered list fails
  await assertSucceeds(
    caregiverDb.collection("caregiver_links").where("caregiverUid", "==", CAREGIVER_UID).get()
  );
  await assertFails(caregiverDb.collection("caregiver_links").get());
});

test("Shared medicines, privacy consent for edits, reminder proposals & missed dose alerts", async () => {
  const elderDb = testEnv.authenticatedContext(ELDER_UID).firestore();
  const caregiverDb = testEnv.authenticatedContext(CAREGIVER_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("caregiver_links").doc(LINK_ID).set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Ananya",
      relation: "Daughter",
      inviteCode: INVITE_CODE,
      status: "APPROVED",
      canViewSchedule: true,
      canViewDoseStatus: true,
      canReceiveMissedAlerts: true,
      canEditReminders: false,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Elder shares a medicine with caregiver in viewerUids
  await assertSucceeds(
    elderDb.collection(`users/${ELDER_UID}/shared_medicines`).doc("med_1").set({
      patientUid: ELDER_UID,
      localMedicineId: 1,
      name: "Metformin 500mg",
      dosage: "1 tablet",
      mealTiming: "AFTER_FOOD",
      slotKeys: "MORNING,BEDTIME",
      morningHour: 8,
      morningMinute: 0,
      afternoonHour: 13,
      afternoonMinute: 0,
      eveningHour: 18,
      eveningMinute: 0,
      bedtimeHour: 21,
      bedtimeMinute: 30,
      languageCode: "te",
      notes: "With warm water",
      active: true,
      viewerUids: [CAREGIVER_UID],
      updatedByUid: ELDER_UID,
      updatedByName: "Lakshmi Devi",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Caregiver with canViewSchedule=true can query shared_medicines via viewerUids
  await assertSucceeds(
    caregiverDb
      .collection(`users/${ELDER_UID}/shared_medicines`)
      .where("viewerUids", "array-contains", CAREGIVER_UID)
      .get()
  );

  // Stranger cannot list shared_medicines unfiltered, spoof caregiverUid query, or read doc directly
  await assertFails(
    strangerDb.collection(`users/${ELDER_UID}/shared_medicines`).get()
  );
  await assertFails(
    strangerDb
      .collection(`users/${ELDER_UID}/shared_medicines`)
      .where("viewerUids", "array-contains", CAREGIVER_UID)
      .get()
  );
  await assertFails(strangerDb.collection(`users/${ELDER_UID}/shared_medicines`).doc("med_1").get());

  // Caregiver WITHOUT canEditReminders consent CANNOT directly edit shared_medicines
  await assertFails(
    caregiverDb.collection(`users/${ELDER_UID}/shared_medicines`).doc("med_1").update({
      dosage: "2 tablets",
      updatedByUid: CAREGIVER_UID,
      updatedByName: "Ananya",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Caregiver CAN submit a reminder change proposal awaiting primary user consent
  await assertSucceeds(
    caregiverDb.collection(`users/${ELDER_UID}/reminder_requests`).doc("req_1").set({
      patientUid: ELDER_UID,
      caregiverUid: CAREGIVER_UID,
      caregiverName: "Ananya",
      actionType: "ADD",
      targetMedicineId: "",
      medicineName: "Amlodipine 5mg",
      dosage: "1 tablet",
      mealTiming: "AFTER_FOOD",
      slotKeys: "MORNING",
      notes: "Doctor added for BP",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Primary user approves proposal
  await assertSucceeds(
    elderDb.collection(`users/${ELDER_UID}/reminder_requests`).doc("req_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Once APPROVED, terminal state prevents re-mutation
  await assertFails(
    elderDb.collection(`users/${ELDER_UID}/reminder_requests`).doc("req_1").update({
      status: "DECLINED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Elder grants direct edit consent to caregiver
  await assertSucceeds(
    elderDb.collection("caregiver_links").doc(LINK_ID).update({
      canEditReminders: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Now consented caregiver CAN update shared_medicines (without altering viewerUids)
  await assertSucceeds(
    caregiverDb.collection(`users/${ELDER_UID}/shared_medicines`).doc("med_1").update({
      dosage: "1.5 tablets",
      updatedByUid: CAREGIVER_UID,
      updatedByName: "Ananya",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Missed dose alert created by Elder and acknowledged by Caregiver
  await assertSucceeds(
    elderDb.collection(`users/${ELDER_UID}/missed_alerts`).doc("alert_1").set({
      patientUid: ELDER_UID,
      patientName: "Lakshmi Devi",
      medicineName: "Metformin 500mg",
      dosage: "1 tablet",
      slotKey: "MORNING",
      dateKey: "2026-11-19",
      scheduledTimeText: "08:00",
      alertRecipientUids: [CAREGIVER_UID],
      acknowledgedByUids: [],
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    caregiverDb
      .collection(`users/${ELDER_UID}/missed_alerts`)
      .where("alertRecipientUids", "array-contains", CAREGIVER_UID)
      .get()
  );

  await assertSucceeds(
    caregiverDb.collection(`users/${ELDER_UID}/missed_alerts`).doc("alert_1").update({
      status: "ACKNOWLEDGED",
      acknowledgedByUids: [CAREGIVER_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
