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

function baseProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "SteveBuilder",
    edition: "MOBILE_BEDROCK",
    renderDistance: 4,
    parallelThreads: 2,
    activeTexturePack: "CLASSIC",
    totalBlocksPlaced: 0,
    totalMobsDefeated: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function baseWorld(uid, ts, mode = "SURVIVAL", locked = false) {
  return {
    userId: uid,
    name: "Mi Mundo",
    seed: 987654,
    gameMode: mode,
    difficulty: "NORMAL",
    dimension: "OVERWORLD",
    hardcoreLocked: locked,
    dayTimeTicks: 6000,
    weather: "CLEAR",
    playerX: 0.5,
    playerY: 20.0,
    playerZ: 0.5,
    health: 20,
    hunger: 20,
    xpLevel: 0,
    inventoryData: "",
    modifiedBlocksData: "",
    createdAt: ts,
    updatedAt: ts,
  };
}

function baseRoom(hostId, ts, publicRoom = true) {
  return {
    hostId,
    hostName: "Alice",
    roomName: "Reino Esmeralda",
    roomType: publicRoom ? "PUBLIC_SERVER" : "PRIVATE_REALM",
    inviteCode: "VOX123",
    seed: 12345,
    gameMode: "SURVIVAL",
    dimension: "OVERWORLD",
    publicRoom,
    maxPlayers: 8,
    memberUids: [hostId],
    worldDeltaData: "",
    createdAt: ts,
    updatedAt: ts,
  };
}

function basePack(authorId, ts, published = true) {
  return {
    authorId,
    authorName: "Alice",
    title: "Ciudadela Redstone",
    category: "REDSTONE_MOD",
    description: "Puertas automáticas y granjas.",
    seed: 4242,
    blueprintDelta: "0,18,0,28,1",
    downloads: 0,
    published,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("multiplayer_rooms").where("publicRoom", "==", true).get());
  await assertFails(unauthDb.collection("community_packs").where("published", "==", true).get());
});

test("User profile & worlds: owner CRUD works, cross-user and hardcore unlock denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseProfile(ALICE_UID, ts)));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // World create & update
  const worldRef = aliceDb.collection("users").doc(ALICE_UID).collection("worlds").doc("world_1");
  await assertSucceeds(worldRef.set(baseWorld(ALICE_UID, ts, "HARDCORE", false)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("worlds").get());

  // Lock hardcore world
  await assertSucceeds(worldRef.update({ hardcoreLocked: true, health: 0, updatedAt: new Date(Date.now() - 1000) }));
  // Cannot unlock hardcore world once locked
  await assertFails(worldRef.update({ hardcoreLocked: false, updatedAt: new Date(Date.now() - 500) }));

  // Bob cannot read or write Alice's worlds
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("worlds").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("worlds").doc("world_1").get());
});

test("Multiplayer rooms: public list, member join, block sync, and private isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("multiplayer_rooms").doc("pub_1").set(baseRoom(ALICE_UID, ts, true)));
  await assertSucceeds(aliceDb.collection("multiplayer_rooms").doc("priv_1").set(baseRoom(ALICE_UID, ts, false)));

  // Bob can query public rooms, NOT unfiltered rooms or private room
  await assertSucceeds(bobDb.collection("multiplayer_rooms").where("publicRoom", "==", true).get());
  await assertFails(bobDb.collection("multiplayer_rooms").get());
  await assertFails(bobDb.collection("multiplayer_rooms").doc("priv_1").get());

  // Bob joins public room, then syncs worldDeltaData
  await assertSucceeds(
    bobDb.collection("multiplayer_rooms").doc("pub_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("multiplayer_rooms").doc("pub_1").update({
      worldDeltaData: "1,18,1,2,0",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot delete Alice's room
  await assertFails(bobDb.collection("multiplayer_rooms").doc("pub_1").delete());
});

test("Community packs: published list, download increment, and author-only edit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("community_packs").doc("pack_1").set(basePack(ALICE_UID, ts, true)));
  await assertSucceeds(bobDb.collection("community_packs").where("published", "==", true).get());
  await assertFails(bobDb.collection("community_packs").get());

  // Bob can increment downloads by +1, cannot edit title or jump downloads by +50
  await assertSucceeds(
    bobDb.collection("community_packs").doc("pack_1").update({
      downloads: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("community_packs").doc("pack_1").update({
      downloads: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("community_packs").doc("pack_1").update({
      title: "Hacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
