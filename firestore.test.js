const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";
const DM_CHAT_ID = [ALICE_UID, BOB_UID].sort().join("_");
const ALICE_DEMO_CHAT_ID = `${ALICE_UID}_morgan_demo_aria`;

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write users, chats, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").where("email", "==", "alice@example.com").limit(1).get());
  await assertFails(unauthDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(),
    })
  );
});

// --- 2. User Profiles, World Directory & Cross-User Write Protection ---
test("Users can create/update own profile, browse World directory, and cannot edit others or escalate role", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      username: "alice_07",
      displayName: "Alice Morgan",
      email: "alice@example.com",
      photoURL: "https://example.com/alice.jpg",
      bio: "Hello from Morgan",
      searchKeywords: ["ali", "alice", "alice_07"],
      createdAt: pastDate(10000),
      lastSeen: pastDate(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M.",
      bio: "Updated bio",
      lastSeen: pastDate(1000),
    })
  );

  // Reject ghost/privileged field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
    })
  );

  // Signed-in users can query public profiles for Connect with the World (PII is isolated in private/details)
  await assertSucceeds(
    bobDb.collection("users").where("email", "==", "alice@example.com").limit(1).get()
  );
  await assertSucceeds(
    bobDb.collection("users").orderBy("createdAt", "desc").limit(30).get()
  );
  await assertSucceeds(
    bobDb.collection("users").orderBy("username").startAt("ali").endAt("ali\uf8ff").limit(30).get()
  );

  // Cross-user profile modification and deletion remain strictly forbidden
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ bio: "Hacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
});

// --- 3. Deterministic DMs & Group Chats ---
test("Deterministic DM creation, participant-only access, and group chats enforce strict boundaries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  await assertSucceeds(aliceDb.collection("chats").doc(DM_CHAT_ID).get());
  await assertFails(charlieDb.collection("chats").doc(DM_CHAT_ID).get());

  const created = pastDate(10000);
  await assertSucceeds(
    aliceDb.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(charlieDb.collection("chats").doc(DM_CHAT_ID).get());
  await assertFails(
    aliceDb.collection("chats").doc("group_bad").set({
      isGroup: true,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    })
  );
});

// --- 4. Phase 2 Rich Media, Voice Notes, Polls & Soft Delete ---
test("Rich media, voice notes, polls (with participant voting), and sender-only soft delete work securely", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const created = pastDate(20000);
    await db.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const aliceMsgs = aliceDb.collection("chats").doc(DM_CHAT_ID).collection("messages");
  const bobMsgs = bobDb.collection("chats").doc(DM_CHAT_ID).collection("messages");

  // Image message
  await assertSucceeds(
    aliceMsgs.doc("msg_img").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "image",
      text: "Sunset photo",
      mediaUrl: "https://tjzgdzsasqrqukgmacho.supabase.co/storage/v1/object/public/chat/a.jpg",
      fileName: "sunset.jpg",
      fileSize: 245000,
      createdAt: pastDate(6000),
      deleted: false,
    })
  );

  // Video message with poster thumbnail
  await assertSucceeds(
    aliceMsgs.doc("msg_vid").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "video",
      text: "",
      mediaUrl: "https://s3.us-west-004.backblazeb2.com/bucket/clip.mp4",
      thumbnailUrl: "https://tjzgdzsasqrqukgmacho.supabase.co/storage/v1/object/public/chat/thumb.jpg",
      fileName: "clip.mp4",
      fileSize: 12000000,
      createdAt: pastDate(5500),
      deleted: false,
    })
  );

  // Voice note message
  await assertSucceeds(
    bobMsgs.doc("msg_audio").set({
      senderId: BOB_UID,
      senderName: "Bob",
      type: "audio",
      text: "",
      mediaUrl: "https://tjzgdzsasqrqukgmacho.supabase.co/storage/v1/object/public/chat/voice.m4a",
      fileName: "voice.m4a",
      fileSize: 42000,
      durationSec: 12,
      createdAt: pastDate(5000),
      deleted: false,
    })
  );

  // Group Poll message
  await assertSucceeds(
    aliceMsgs.doc("msg_poll").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "poll",
      text: "Where should we grab coffee?",
      poll: {
        question: "Where should we grab coffee?",
        allowMultiple: false,
        options: [
          { id: "opt_1", text: "Blue Bottle", votes: [] },
          { id: "opt_2", text: "Sightglass", votes: [] },
        ],
      },
      createdAt: pastDate(4500),
      deleted: false,
    })
  );

  // Bob (participant, NOT creator) CAN vote on Alice's poll
  await assertSucceeds(
    bobMsgs.doc("msg_poll").update({
      poll: {
        question: "Where should we grab coffee?",
        allowMultiple: false,
        options: [
          { id: "opt_1", text: "Blue Bottle", votes: [BOB_UID] },
          { id: "opt_2", text: "Sightglass", votes: [] },
        ],
      },
    })
  );

  // Bob CANNOT mutate poll text while voting
  await assertFails(
    bobMsgs.doc("msg_poll").update({
      text: "Tampered text",
      poll: {
        question: "Tampered",
        allowMultiple: false,
        options: [
          { id: "opt_1", text: "Blue Bottle", votes: [BOB_UID] },
          { id: "opt_2", text: "Sightglass", votes: [] },
        ],
      },
    })
  );

  // Charlie (non-participant) CANNOT vote on poll
  await assertFails(
    charlieDb.collection("chats").doc(DM_CHAT_ID).collection("messages").doc("msg_poll").update({
      poll: {
        question: "Where should we grab coffee?",
        allowMultiple: false,
        options: [
          { id: "opt_1", text: "Blue Bottle", votes: [CHARLIE_UID] },
          { id: "opt_2", text: "Sightglass", votes: [] },
        ],
      },
    })
  );

  // Reject oversized file > 50 MB
  await assertFails(
    aliceMsgs.doc("msg_huge").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "video",
      text: "",
      mediaUrl: "https://example.com/huge.mp4",
      fileSize: 60000000,
      createdAt: pastDate(4000),
      deleted: false,
    })
  );

  // Alice CAN soft-delete her own message, Bob CANNOT
  await assertFails(
    bobMsgs.doc("msg_img").update({ text: "This message was deleted", deleted: true })
  );
  await assertSucceeds(
    aliceMsgs.doc("msg_img").update({ text: "This message was deleted", deleted: true })
  );
});

// --- 5. Demo Contact Sandbox Isolation ---
test("User can chat with Aria demo bot inside their own sandbox room, but never spoof Aria in real chats", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  // Alice creates her private demo sandbox with Aria
  await assertSucceeds(
    aliceDb.collection("chats").doc(ALICE_DEMO_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, "morgan_demo_aria"],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        morgan_demo_aria: { displayName: "Aria Chen (Demo)", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    })
  );

  // Alice can write Aria's simulated reply inside her own sandbox room
  await assertSucceeds(
    aliceDb.collection("chats").doc(ALICE_DEMO_CHAT_ID).collection("messages").doc("aria_1").set({
      senderId: "morgan_demo_aria",
      senderName: "Aria Chen (Demo)",
      type: "text",
      text: "Hey Alice! Try sending a **photo**, voice note, doodle, or poll.",
      createdAt: pastDate(3000),
      deleted: false,
    })
  );

  // Bob CANNOT access Alice's demo sandbox
  await assertFails(bobDb.collection("chats").doc(ALICE_DEMO_CHAT_ID).get());

  // Alice CANNOT spoof morgan_demo_aria inside a normal DM with Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(DM_CHAT_ID).collection("messages").doc("spoof_aria").set({
      senderId: "morgan_demo_aria",
      senderName: "Aria Chen (Demo)",
      type: "text",
      text: "Spoofed!",
      createdAt: pastDate(2000),
      deleted: false,
    })
  );
});

// --- 6. Reactions, Message Editing, Pinning & Multi-Photo Mosaics ---
test("Participants can react, pin messages, send 2-4 photo mosaics, and only original sender can edit own text", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "",
      lastMessageSenderId: "",
      lastMessageAt: created,
      createdAt: created,
    })
  );

  const aliceMsgs = aliceDb.collection("chats").doc(DM_CHAT_ID).collection("messages");
  const bobMsgs = bobDb.collection("chats").doc(DM_CHAT_ID).collection("messages");

  // Alice sends a text message and a 3-photo mosaic
  await assertSucceeds(
    aliceMsgs.doc("msg_txt").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "text",
      text: "Original text",
      createdAt: pastDate(5000),
      deleted: false,
    })
  );
  await assertSucceeds(
    aliceMsgs.doc("msg_mosaic").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "image",
      text: "",
      mediaUrl: "https://example.com/1.jpg",
      mediaUrls: ["https://example.com/1.jpg", "https://example.com/2.jpg", "https://example.com/3.jpg"],
      createdAt: pastDate(4500),
      deleted: false,
    })
  );

  // Bob can react with ❤️, Charlie cannot
  await assertSucceeds(bobMsgs.doc("msg_txt").update({ reactions: { "❤️": [BOB_UID] } }));
  await assertFails(
    charlieDb.collection("chats").doc(DM_CHAT_ID).collection("messages").doc("msg_txt").update({
      reactions: { "❤️": [CHARLIE_UID] },
    })
  );

  // Alice can edit her own text message; Bob cannot edit Alice's message
  await assertFails(bobMsgs.doc("msg_txt").update({ text: "Hijacked", edited: true }));
  await assertSucceeds(aliceMsgs.doc("msg_txt").update({ text: "Edited text", edited: true }));

  // Bob can pin Alice's message on the chat; Charlie cannot
  await assertSucceeds(
    bobDb.collection("chats").doc(DM_CHAT_ID).update({
      pinnedMessageId: "msg_txt",
      pinnedMessageText: "Edited text",
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc(DM_CHAT_ID).update({
      pinnedMessageId: "msg_txt",
      pinnedMessageText: "Charlie pin",
    })
  );
});

// --- 7. Profile Interests/Theme & Chat Read Receipts / Unread Badges ---
test("Users can save interests and Noir/Candy theme; participants can update lastReadAt and unreadCount", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoURL: "",
      bio: "Design + Photography",
      interests: ["#Minimalism", "#Design", "#Music"],
      theme: "noir",
      lastSeen: pastDate(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      interests: ["#Minimalism", "#Coffee"],
      theme: "candy",
    })
  );

  // Invalid theme string rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      theme: "neon_invalid",
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "Hey!",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: created,
      createdAt: created,
      unreadCount: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    })
  );

  // Bob marks chat read in a single write
  await assertSucceeds(
    bobDb.collection("chats").doc(DM_CHAT_ID).update({
      [`lastReadAt.${BOB_UID}`]: pastDate(1000),
      [`unreadCount.${BOB_UID}`]: 0,
    })
  );

  // Charlie (non-participant) cannot touch read state
  await assertFails(
    charlieDb.collection("chats").doc(DM_CHAT_ID).update({
      [`unreadCount.${BOB_UID}`]: 99,
    })
  );
});

// --- 8. Usernames Single-Doc Lookup & Hijack Prevention ---
test("usernames/{userid} allows single-doc get, blocks list scraping, and restricts create/update to owner", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unauthenticated single-doc get allowed for login/availability check
  await assertSucceeds(unauthDb.collection("usernames").doc("alice_07").get());
  // Listing usernames is strictly denied for everyone
  await assertFails(unauthDb.collection("usernames").get());
  await assertFails(aliceDb.collection("usernames").get());

  // Alice reserves her User ID
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_07").set({
      uid: ALICE_UID,
      authEmail: "alice_07@chatapp.local",
      pendingEmail: null,
      createdAt: pastDate(2000),
    })
  );

  // Invalid username format rejected
  await assertFails(
    aliceDb.collection("usernames").doc("ALICE!").set({
      uid: ALICE_UID,
      authEmail: "alice@chatapp.local",
      createdAt: pastDate(2000),
    })
  );

  // Alice can set pendingEmail and promote authEmail
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_07").update({
      pendingEmail: "alice.verified@gmail.com",
    })
  );
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_07").update({
      authEmail: "alice.verified@gmail.com",
      pendingEmail: null,
    })
  );

  // Bob cannot hijack or overwrite Alice's username
  await assertFails(
    bobDb.collection("usernames").doc("alice_07").update({
      authEmail: "bob@chatapp.local",
    })
  );
  await assertFails(
    bobDb.collection("usernames").doc("alice_07").delete()
  );
});

// --- 9. Strictly Owner-Only Private Details & Device Metadata ---
test("users/{uid}/private/details isolates phone, Gmail, and device metadata strictly to the owner", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceDetailsRef = aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("details");
  await assertSucceeds(
    aliceDetailsRef.set({
      username: "alice_07",
      phoneNumber: "+1 555-0102",
      gmail: "alice@gmail.com",
      emailVerified: false,
      dateOfBirth: "1998-04-12",
      gender: "Female",
      city: "San Francisco",
      deviceManufacturer: "Google",
      deviceModel: "Pixel 9",
      deviceBrand: "google",
      androidVersion: "15",
      sdkInt: 35,
      locale: "en-US",
      timeZone: "America/Los_Angeles",
      appVersion: "1.0",
      loginCount: 1,
      lastLoginAt: pastDate(1000),
      accountCreatedAt: pastDate(5000),
      updatedAt: pastDate(1000),
    })
  );

  // Alice can read and update her own private details
  await assertSucceeds(aliceDetailsRef.get());
  await assertSucceeds(aliceDetailsRef.update({ city: "New York", updatedAt: pastDate(500) }));

  // Unexpected/sensitive fields like raw password rejected
  await assertFails(aliceDetailsRef.update({ password: "secret123" }));

  // Bob and unauthenticated users CANNOT read or write Alice's private details
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("details").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("details").update({ city: "Hacked" }));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("private").doc("details").get());
});

// --- 10. Strictly Owner-Only Immutable Session Audit Logs ---
test("users/{uid}/sessions/{sessionId} allows owner create/read, blocks cross-user access and mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceSessions = aliceDb.collection("users").doc(ALICE_UID).collection("sessions");

  await assertSucceeds(
    aliceSessions.doc("sess_1").set({
      loggedInAt: pastDate(1000),
      deviceModel: "Pixel 9",
      androidVersion: "15",
      timeZone: "America/Los_Angeles",
      locale: "en-US",
      loginMethod: "signup",
    })
  );

  await assertSucceeds(aliceSessions.doc("sess_1").get());
  await assertSucceeds(aliceSessions.get());

  // Sessions are immutable audit logs
  await assertFails(aliceSessions.doc("sess_1").update({ loginMethod: "gmail" }));
  await assertFails(aliceSessions.doc("sess_1").delete());

  // Bob cannot read or forge Alice's session logs
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_forged").set({
      loggedInAt: pastDate(1000),
      deviceModel: "Rogue",
      androidVersion: "15",
      timeZone: "UTC",
      locale: "en-US",
      loginMethod: "userid",
    })
  );
});

// --- 11. Admin Role Anti-Escalation & Console-Provisioned Admin Profile Updates ---
test("Clients cannot self-promote isAdmin on create/update, while Console-set admins can still update profile fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Client CANNOT create account with isAdmin: true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Rogue Alice",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(2000),
      isAdmin: true,
    })
  );

  // Seed Bob as a real Console-provisioned admin
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Admin Bob",
      photoURL: "",
      bio: "Founder",
      lastSeen: pastDate(5000),
      isAdmin: true,
    });
  });

  // Admin Bob CAN read his own doc (including isAdmin: true) and update allowed profile fields
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      bio: "Updated admin bio",
      lastSeen: pastDate(1000),
    })
  );

  // Admin Bob CANNOT alter isAdmin from the client either
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      isAdmin: false,
    })
  );
});

// --- 12. Append-Only Activity Logs (appLogs/{logId}) ---
test("appLogs allows signed-in self-attributed append, blocks spoofing/mutation, and restricts reads strictly to Admins", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(BOB_UID, { inspector: true }).firestore();

  // Seed Bob as Admin
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Admin Bob",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(5000),
      isAdmin: true,
    });
  });

  const validLog = {
    logId: "log_001",
    eventType: "WORLD_OPENED",
    uid: ALICE_UID,
    username: "alice_07",
    screen: "World",
    sessionId: "sess-uuid-1",
    timestamp: pastDate(1000),
    clientTimeMs: Date.now() - 1000,
    deviceInfo: { model: "Pixel 9", androidVersion: "15" },
    payload: { source: "tab" },
  };

  // Signed-in Alice can append her own log
  await assertSucceeds(aliceDb.collection("appLogs").doc("log_001").set(validLog));

  // Unauthenticated or spoofed UID or mismatched logId fails
  await assertFails(unauthDb.collection("appLogs").doc("log_unauth").set({ ...validLog, logId: "log_unauth" }));
  await assertFails(aliceDb.collection("appLogs").doc("log_spoof").set({ ...validLog, logId: "log_spoof", uid: BOB_UID }));
  await assertFails(aliceDb.collection("appLogs").doc("log_mismatch").set(validLog));

  // Non-admin Alice CANNOT read or list appLogs
  await assertFails(aliceDb.collection("appLogs").doc("log_001").get());
  await assertFails(aliceDb.collection("appLogs").orderBy("clientTimeMs", "desc").limit(50).get());

  // Admin Bob CAN read and list appLogs
  await assertSucceeds(adminDb.collection("appLogs").doc("log_001").get());
  await assertSucceeds(adminDb.collection("appLogs").orderBy("clientTimeMs", "desc").limit(50).get());
  await assertSucceeds(adminDb.collection("appLogs").where("uid", "==", ALICE_UID).limit(40).get());

  // Append-only: nobody (not even Admin) can update or delete logs
  await assertFails(adminDb.collection("appLogs").doc("log_001").update({ screen: "Tampered" }));
  await assertFails(adminDb.collection("appLogs").doc("log_001").delete());
});

// --- 13. Admin Read-Only Inspection of Private Details & Sessions ---
test("Admins can read-only inspect another user's private/details and sessions, while non-admins remain blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Admin Bob",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(5000),
      isAdmin: true,
    });
    await db.collection("users").doc(ALICE_UID).collection("private").doc("details").set({
      username: "alice_07",
      phoneNumber: "+1 555-0102",
      gmail: "alice@gmail.com",
      emailVerified: true,
      updatedAt: pastDate(1000),
    });
    await db.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").set({
      loggedInAt: pastDate(1000),
      deviceModel: "Pixel 9",
      androidVersion: "15",
      timeZone: "UTC",
      locale: "en-US",
      loginMethod: "userid",
    });
  });

  const adminDb = testEnv.authenticatedContext(BOB_UID, { inspector: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  // Admin Bob can read Alice's private details & sessions
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("private").doc("details").get());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).collection("sessions").orderBy("loggedInAt", "desc").limit(20).get());

  // Admin Bob CANNOT write or mutate Alice's private details or sessions
  await assertFails(adminDb.collection("users").doc(ALICE_UID).collection("private").doc("details").update({ city: "Tampered" }));
  await assertFails(adminDb.collection("users").doc(ALICE_UID).collection("sessions").doc("sess_1").delete());

  // Regular user Charlie CANNOT read Alice's private details or sessions
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).collection("private").doc("details").get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).collection("sessions").get());
});

// --- 14. Default-Deny Catch-All & Realtime Database Rules JSON Integrity ---
test("Unused collections are denied by default and database.rules.json is valid RTDB JSON", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("groupInvites").doc("code1").get());
  await assertFails(aliceDb.collection("groupInvites").doc("code1").set({ chatId: "x" }));

  const rtdbRaw = fs.readFileSync("./database.rules.json", "utf8");
  const parsed = JSON.parse(rtdbRaw);
  if (!parsed || typeof parsed !== "object" || !parsed.rules || !parsed.rules.status || !parsed.rules.ludoRooms) {
    throw new Error("database.rules.json is missing required rules/status/ludoRooms structure");
  }
});

// --- 15. Super Admin (aditya@chatapp.local) Global Inspection & Strict Non-Admin Isolation ---
test("Super Admin aditya can inspect global chats, messages, private details, sessions, logs, and sync own admin flags", async () => {
  const ADITYA_UID = "jbycNE0K3rT07ZJvW8fksmkRyUz2";
  const created = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ADITYA_UID).set({
      uid: ADITYA_UID,
      username: "aditya",
      displayName: "Aditya Prakash",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(5000),
      isAdmin: false,
    });
    await db.collection("chats").doc(DM_CHAT_ID).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      participantInfo: {
        [ALICE_UID]: { displayName: "Alice", photoURL: "" },
        [BOB_UID]: { displayName: "Bob", photoURL: "" },
      },
      lastMessageText: "Private hello",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: created,
      createdAt: created,
    });
    await db.collection("chats").doc(DM_CHAT_ID).collection("messages").doc("m1").set({
      senderId: ALICE_UID,
      senderName: "Alice",
      type: "text",
      text: "Private hello",
      createdAt: pastDate(4000),
      deleted: false,
    });
  });

  const adityaDb = testEnv.authenticatedContext(ADITYA_UID, { email: "aditya@chatapp.local" }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@chatapp.local" }).firestore();

  // Super Admin aditya can promote own doc to isAdmin=true, isSuperAdmin=true
  await assertSucceeds(
    adityaDb.collection("users").doc(ADITYA_UID).update({
      isAdmin: true,
      isSuperAdmin: true,
      lastSeen: pastDate(1000),
    })
  );

  // Super Admin aditya can globally list chats and read messages read-only
  await assertSucceeds(adityaDb.collection("chats").orderBy("lastMessageAt", "desc").limit(30).get());
  await assertSucceeds(adityaDb.collection("chats").doc(DM_CHAT_ID).collection("messages").get());

  // Super Admin aditya cannot mutate another chat they aren't a participant of
  await assertFails(
    adityaDb.collection("chats").doc(DM_CHAT_ID).update({ lastMessageText: "Tampered" })
  );

  // Regular user Charlie cannot list global chats or read Alice-Bob DM
  await assertFails(charlieDb.collection("chats").orderBy("lastMessageAt", "desc").limit(30).get());
  await assertFails(charlieDb.collection("chats").doc(DM_CHAT_ID).collection("messages").get());
  await assertFails(
    charlieDb.collection("users").doc(CHARLIE_UID).set({
      uid: CHARLIE_UID,
      displayName: "Charlie",
      photoURL: "",
      bio: "",
      lastSeen: pastDate(1000),
      isSuperAdmin: true,
    })
  );
});

// --- Chat Requests & Instagram-Style Follow Graph ---
test("Chat Requests: send, cancel, accept, decline, re-send, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const pairId = [ALICE_UID, BOB_UID].sort().join("_");
  const now = pastDate(2000);

  // Alice sends pending request to Bob
  await assertSucceeds(
    aliceDb.collection("chat_requests").doc(pairId).set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      participants: [ALICE_UID, BOB_UID].sort(),
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice and Bob can query their own chat_requests
  await assertSucceeds(
    aliceDb.collection("chat_requests").where("participants", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chat_requests").where("participants", "array-contains", BOB_UID).get()
  );

  // Charlie cannot read or list Alice/Bob's request
  await assertFails(charlieDb.collection("chat_requests").doc(pairId).get());
  await assertFails(charlieDb.collection("chat_requests").get());

  // Sender (Alice) cannot self-accept her own outgoing request
  await assertFails(
    aliceDb.collection("chat_requests").doc(pairId).update({
      status: "accepted",
      updatedAt: pastDate(1000),
    })
  );

  // Bob declines the request
  await assertSucceeds(
    bobDb.collection("chat_requests").doc(pairId).update({
      status: "declined",
      updatedAt: pastDate(1000),
    })
  );

  // Alice (or Bob) can re-send after declined
  await assertSucceeds(
    aliceDb.collection("chat_requests").doc(pairId).update({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      status: "pending",
      updatedAt: pastDate(500),
    })
  );

  // Bob accepts the re-sent request
  await assertSucceeds(
    bobDb.collection("chat_requests").doc(pairId).update({
      status: "accepted",
      updatedAt: pastDate(200),
    })
  );

  // Accepted status is terminal for non-admin clients
  await assertFails(
    bobDb.collection("chat_requests").doc(pairId).update({
      status: "declined",
      updatedAt: pastDate(100),
    })
  );
});

test("Follow Graph: atomic follow/unfollow batch updates and strict anti-tamper guards", async () => {
  const now = pastDate(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      photoURL: "",
      bio: "",
      followersCount: 0,
      followingCount: 0,
      lastSeen: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Bob",
      photoURL: "",
      bio: "",
      followersCount: 0,
      followingCount: 0,
      lastSeen: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Alice atomically follows Bob
  const followBatch = aliceDb.batch();
  followBatch.set(aliceDb.collection("users").doc(BOB_UID).collection("followers").doc(ALICE_UID), {
    uid: ALICE_UID,
    followedAt: pastDate(1000),
  });
  followBatch.set(aliceDb.collection("users").doc(ALICE_UID).collection("following").doc(BOB_UID), {
    uid: BOB_UID,
    followedAt: pastDate(1000),
  });
  followBatch.update(aliceDb.collection("users").doc(BOB_UID), { followersCount: 1 });
  followBatch.update(aliceDb.collection("users").doc(ALICE_UID), { followingCount: 1 });
  await assertSucceeds(followBatch.commit());

  // Alice cannot spoof Bob's bio or tamper followersCount arbitrarily
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ followersCount: 999 }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ bio: "spoofed" }));
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("following").doc(CHARLIE_UID).set({
      uid: CHARLIE_UID,
      followedAt: pastDate(500),
    })
  );

  // Alice atomically unfollows Bob
  const unfollowBatch = aliceDb.batch();
  unfollowBatch.delete(aliceDb.collection("users").doc(BOB_UID).collection("followers").doc(ALICE_UID));
  unfollowBatch.delete(aliceDb.collection("users").doc(ALICE_UID).collection("following").doc(BOB_UID));
  unfollowBatch.update(aliceDb.collection("users").doc(BOB_UID), { followersCount: 0 });
  unfollowBatch.update(aliceDb.collection("users").doc(ALICE_UID), { followingCount: 0 });
  await assertSucceeds(unfollowBatch.commit());

  // Cannot follow self
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).collection("followers").doc(BOB_UID).set({
      uid: BOB_UID,
      followedAt: pastDate(200),
    })
  );
});





test("Legacy profile fields and email aliases grant no access to credentials or logs", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID, {email:"aditya@chatapp.local"}).firestore();
  const user = db.collection("users").doc(ALICE_UID);
  await assertFails(user.set({role:"super_admin"}));
  await assertFails(user.collection("private").doc("credentials").set({passwordPlainText:"fixture"}));
  await assertFails(db.collection("appLogs").get());
  await assertFails(db.collection("appLogs").doc("x").set({uid:ALICE_UID,logId:"x",details:{passwordPlainText:"fixture"}}));
});

test("Group members cannot change admins, spoof senders, or bypass send restrictions", async () => {
  const group = db => db.collection("chats").doc("group");
  const owner = group(testEnv.authenticatedContext(ALICE_UID).firestore());
  const member = group(testEnv.authenticatedContext(BOB_UID).firestore());
  await assertSucceeds(owner.set({isGroup:true,participantIds:[ALICE_UID, BOB_UID],adminIds:[ALICE_UID]}));
  await assertFails(member.update({adminIds:[BOB_UID]}));
  await assertFails(member.collection("messages").doc("x").set({senderId:ALICE_UID}));
  await assertSucceeds(owner.update({onlyAdminsCanSend:true}));
  await assertFails(member.collection("messages").doc("y").set({senderId:BOB_UID}));
});

test("Only the super admin publishes approved releases and members can read them", async () => {
  const uid = "jbycNE0K3rT07ZJvW8fksmkRyUz2";
  const path = "app_config/release_gate";
  const admin = testEnv.authenticatedContext(uid).firestore().doc(path);
  const member = testEnv.authenticatedContext(ALICE_UID).firestore().doc(path);
  const release = { approvedVersionCode: 89, approvedVersionName: "1.88",
    apkUrl: "https://github.com/team/Morgan/releases/download/v1.88-89/Morgan-v1.88.apk",
    downloadPageUrl: "https://team.github.io/Morgan/", releaseNotes: "UI fixes",
    approvedBy: uid, approvedAt: Date.now(), isMandatory: false };
  await assertFails(member.set(release));
  await assertFails(admin.set({...release, approvedBy: ALICE_UID}));
  await assertSucceeds(admin.set(release));
  await assertSucceeds(member.get());
  await assertFails(member.update({ isMandatory: true }));
  await assertFails(testEnv.unauthenticatedContext().firestore().doc(path).get());
});

test("Location history entries are private to owner/inspector, validated, and immutable", async () => {
  const superAdminUid = "jbycNE0K3rT07ZJvW8fksmkRyUz2";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(superAdminUid).firestore();
  const locPath = `users/${ALICE_UID}/locations/loc_1`;
  const validEntry = {
    latitude: 19.076,
    longitude: 72.8777,
    city: "Mumbai",
    source: "foreground",
    recordedAtMs: Date.now() - 1000,
    recordedAt: pastDate(1000),
  };

  // Alice can write her own valid entry
  await assertSucceeds(aliceDb.doc(locPath).set(validEntry));
  // Owner and super admin can read it; Bob cannot
  await assertSucceeds(aliceDb.doc(locPath).get());
  await assertSucceeds(adminDb.doc(locPath).get());
  await assertFails(bobDb.doc(locPath).get());
  // Bob cannot write into Alice's locations
  await assertFails(bobDb.doc(`users/${ALICE_UID}/locations/loc_bob`).set(validEntry));
  // Reject invalid coordinates, secrets, and extra fields
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/locations/loc_bad_lat`).set({ ...validEntry, latitude: 120 }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/locations/loc_secret`).set({ ...validEntry, password: "nope" }));
  // Entries are immutable to regular users
  await assertFails(aliceDb.doc(locPath).update({ city: "Tampered" }));
  await assertFails(aliceDb.doc(locPath).delete());
});

