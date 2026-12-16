const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_staunton_123";
const BOB_UID = "bob_staunton_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "Alice",
    puzzleRating: 1200,
    puzzleStreak: 0,
    bestPuzzleStreak: 0,
    puzzlesSolved: 0,
    puzzlesAttempted: 0,
    solvedPuzzleIds: [],
    masteredOpeningIds: [],
    boardThemeId: "walnut",
    pieceSetId: "staunton",
    appAppearance: "DARK",
    figurineNotation: false,
    showCoordinates: true,
    showLegalMoves: true,
    showEvalBar: true,
    showBestMoveArrow: true,
    soundEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validGamePayload(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    whiteName: "Alice",
    blackName: "Staunton Classic",
    eventName: "Staunton Match",
    siteName: "Staunton Android",
    datePlayed: "2026.12.16",
    result: "1-0",
    termination: "Checkmate",
    ecoCode: "C50",
    openingName: "Italian Game",
    pgn: '[Event "Staunton Match"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bc4 1-0\n',
    finalFen: "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3",
    moveCount: 5,
    engineName: "Staunton Classic",
    playerSide: "WHITE",
    analyzed: false,
    notes: "",
    createdAt: ts,
    updatedAt: ts,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write profiles or games", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("games").get()
  );
  await assertFails(
    unauth
      .collection("users")
      .doc(ALICE_UID)
      .collection("games")
      .doc("g1")
      .set(validGamePayload(ALICE_UID))
  );
});

test("Owner can create and update UserProfile using allowed action branches", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );

  // Action: update puzzle stats
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      puzzleRating: 1218,
      puzzleStreak: 1,
      bestPuzzleStreak: 1,
      puzzlesSolved: 1,
      puzzlesAttempted: 1,
      solvedPuzzleIds: ["pz_001"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: update mastered openings
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      masteredOpeningIds: ["c50_italian_giuoco"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action: update preferences
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      boardThemeId: "custom",
      customLightHex: 0xffeef0e2,
      customDarkHex: 0xff456754,
      customHighlightHex: 0xffe6c85c,
      figurineNotation: true,
      appAppearance: "LIGHT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field (shadow update)
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      puzzleStreak: 2,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Rejects @DocumentId 'id' field in create payloads", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const payload = { ...validGamePayload(ALICE_UID), id: "game_bad" };
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("games").doc("game_bad").set(payload)
  );
});

test("Owner can list, create, analyze, annotate, and delete SavedGame", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const games = alice.collection("users").doc(ALICE_UID).collection("games");

  // Empty subcollection list must succeed
  await assertSucceeds(games.get());

  // Create
  await assertSucceeds(games.doc("game_1").set(validGamePayload(ALICE_UID)));

  // List populated
  await assertSucceeds(games.get());

  // Update analysis branch
  await assertSucceeds(
    games.doc("game_1").update({
      analyzed: true,
      whiteAccuracy: 91.4,
      blackAccuracy: 78.2,
      evalsCp: [15, 22, 40, -10, 110],
      pgn: '[Event "Staunton Match"]\n\n1. e4 {[%eval 0.22]} e5 1-0\n',
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Update notes branch
  await assertSucceeds(
    games.doc("game_1").update({
      notes: "Strong central play in the Italian.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid enum result rejected
  await assertFails(
    games.doc("game_2").set({ ...validGamePayload(ALICE_UID), result: "WIN" })
  );

  // Delete
  await assertSucceeds(games.doc("game_1").delete());
});

test("Cross-user isolation: Bob cannot read or mutate Alice's data or list users", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("games")
      .doc("alice_g1")
      .set(validGamePayload(ALICE_UID));
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.collection("users").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("games").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("games").doc("alice_g1").get()
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("games").doc("alice_g1").delete()
  );
  await assertFails(
    bob
      .collection("users")
      .doc(ALICE_UID)
      .collection("games")
      .doc("spoof")
      .set(validGamePayload(BOB_UID))
  );
});
