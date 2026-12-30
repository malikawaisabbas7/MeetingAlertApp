import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test, { after, before, beforeEach } from "node:test";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  RulesTestEnvironment,
} from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc, updateDoc, deleteDoc } from "firebase/firestore";

const FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST;

if (!FIRESTORE_EMULATOR_HOST) {
  test("Firestore Security Rules tests skipped (FIRESTORE_EMULATOR_HOST not set)", { skip: "Run via firebase emulators:exec" }, () => {});
} else {
  let testEnv: RulesTestEnvironment;

  before(async () => {
    const rulesPath = path.resolve(__dirname, "../../../firestore.rules");
    const rules = fs.readFileSync(rulesPath, "utf8");
    const [host, portStr] = FIRESTORE_EMULATOR_HOST.split(":");
    testEnv = await initializeTestEnvironment({
      projectId: "meetingalertapp-test",
      firestore: {
        host,
        port: Number(portStr),
        rules,
      },
    });
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  after(async () => {
    await testEnv.cleanup();
  });

  test("User A can read/write own profile and events, but User B cannot read or update User A", async () => {
    const userA = testEnv.authenticatedContext("userA").firestore();
    const userB = testEnv.authenticatedContext("userB").firestore();

    await assertSucceeds(
      setDoc(doc(userA, "users/userA"), { userId: "userA", fullName: "Awais" })
    );
    await assertSucceeds(
      setDoc(doc(userA, "users/userA/mentionEvents/evt1"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 95,
        status: "ALERTING",
      })
    );

    await assertFails(getDoc(doc(userB, "users/userA")));
    await assertFails(getDoc(doc(userB, "users/userA/mentionEvents/evt1")));
    await assertFails(
      updateDoc(doc(userB, "users/userA/mentionEvents/evt1"), { status: "RESOLVED" })
    );
  });

  test("Owner UID cannot be reassigned on update", async () => {
    const userA = testEnv.authenticatedContext("userA").firestore();
    await assertSucceeds(
      setDoc(doc(userA, "users/userA/mentionEvents/evt1"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 90,
        status: "ALERTING",
      })
    );
    await assertFails(
      updateDoc(doc(userA, "users/userA/mentionEvents/evt1"), { userId: "userB" })
    );
  });

  test("Invalid alert status is rejected on create and update", async () => {
    const userA = testEnv.authenticatedContext("userA").firestore();
    await assertFails(
      setDoc(doc(userA, "users/userA/mentionEvents/evtBad"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 90,
        status: "INVALID_STATUS",
      })
    );
    await assertSucceeds(
      setDoc(doc(userA, "users/userA/mentionEvents/evt1"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 90,
        status: "ALERTING",
      })
    );
    await assertFails(
      updateDoc(doc(userA, "users/userA/mentionEvents/evt1"), { status: "INVALID_STATUS" })
    );
  });

  test("Client deletion of users/{userId} and client writes to deliveries are rejected", async () => {
    const userA = testEnv.authenticatedContext("userA").firestore();
    await assertSucceeds(setDoc(doc(userA, "users/userA"), { userId: "userA" }));
    await assertFails(deleteDoc(doc(userA, "users/userA")));
    await assertFails(
      setDoc(doc(userA, "users/userA/mentionEvents/evt1/deliveries/d1"), {
        status: "SENT",
      })
    );
  });

  test("Cross-user devices, cross-user event creation, out-of-range confidence, and unauthenticated reads are rejected", async () => {
    const unauth = testEnv.unauthenticatedContext().firestore();
    const userA = testEnv.authenticatedContext("userA").firestore();
    const userB = testEnv.authenticatedContext("userB").firestore();

    await assertFails(getDoc(doc(unauth, "users/userA")));
    await assertSucceeds(
      setDoc(doc(userA, "users/userA/devices/d1"), { userId: "userA", deviceType: "ANDROID" })
    );
    await assertFails(getDoc(doc(userB, "users/userA/devices/d1")));
    await assertFails(
      setDoc(doc(userB, "users/userA/mentionEvents/evtX"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 90,
        status: "ALERTING",
      })
    );
    await assertFails(
      setDoc(doc(userA, "users/userA/mentionEvents/evtBadScore"), {
        userId: "userA",
        sessionId: "s1",
        matchedKeyword: "Awais",
        confidenceScore: 105,
        status: "ALERTING",
      })
    );
    await assertSucceeds(
      setDoc(doc(userA, "users/userA/meetingProfiles/p1"), { userId: "userA", name: "Uni" })
    );
    await assertFails(
      updateDoc(doc(userA, "users/userA/meetingProfiles/p1"), { userId: "userB" })
    );
  });
}
