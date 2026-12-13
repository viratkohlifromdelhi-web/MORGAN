const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
let env;
before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-morgan",
    database: { host: "127.0.0.1", port: 9011, rules: fs.readFileSync("./database.rules.json", "utf8") }
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => env.clearDatabase());
const db = uid => env.authenticatedContext(uid).database();
for (const game of ["chessRooms", "dotsRooms", "ludoRooms", "snakesRooms"]) {
  test(game + " supports lobby discovery and keeps active games private", async () => {
    const host = db("alice").ref(game + "/TEST");
    const guest = db("bob").ref(game + "/TEST");
    const outsider = db("carol").ref(game + "/TEST");
    await assertSucceeds(host.set({
      meta: { status: "waiting", hostUid: "alice" },
      players: {alice: {uid: "alice", seat: 0}}, game: {moveSeq: 0}
    }));
    await assertFails(db("carol").ref(game).once("value"));
    await assertSucceeds(db("carol").ref(game).orderByChild("meta/status").equalTo("waiting").once("value"));
    await assertSucceeds(guest.update({"players/bob": {uid:"bob",seat:1}}));
    await assertSucceeds(host.child("meta/status").set("playing"));
    await assertSucceeds(guest.child("game/moveSeq").set(1));
    await assertFails(outsider.once("value"));
    await assertFails(outsider.child("game/moveSeq").set(2));
    await assertFails(outsider.child("players/carol").set({uid:"carol"}));
  });
}
test("Truth or Dare permits participants and rejects an unrelated account", async () => {
  const path = "truth_or_dare/group";
  await assertSucceeds(db("alice").ref(path).set({hostUid:"alice",members:{alice:true,bob:true},status:"RATING"}));
  await assertSucceeds(db("bob").ref(path + "/currentRound/ratings/bob").set(8));
  await assertFails(db("carol").ref(path).once("value"));
  await assertFails(db("carol").ref(path + "/status").set("LEADERBOARD"));
});
test("An email alias cannot enable admin overrides", async () => {
  const user = env.authenticatedContext("bob",{email:"aditya@chatapp.local"});
  await assertFails(user.database().ref("adminOverrides/ludoDiceEngine/enabled").set(true));
});
