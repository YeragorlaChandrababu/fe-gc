import { readFileSync } from "node:fs";
import { after, before, beforeEach, describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
  doc,
  getDoc,
  runTransaction,
  setDoc,
  updateDoc,
  deleteDoc,
  getDocs,
  collection,
  serverTimestamp,
} from "firebase/firestore";

const projectId = "demo-gully-cricket";
let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId,
    firestore: {
      rules: readFileSync(new URL("./firestore.rules", import.meta.url), "utf8"),
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

const userDb = (uid) => testEnv.authenticatedContext(uid).firestore();
const anonymousDb = () => testEnv.unauthenticatedContext().firestore();

describe("account-scoped match backups", () => {
  const backup = {
    schemaVersion: 1,
    match: { id: "match-1" },
    checksum: "sha256:valid-checksum",
  };

  it("allows an account to create and read its own backup", async () => {
    const db = userDb("owner-a");
    const reference = doc(db, "users/owner-a/matches/match-1");
    await assertSucceeds(setDoc(reference, backup));
    await assertSucceeds(getDoc(reference));
  });

  it("rejects unauthenticated and cross-account access", async () => {
    const ownerDb = userDb("owner-a");
    await assertSucceeds(
      setDoc(doc(ownerDb, "users/owner-a/matches/match-1"), backup),
    );
    await assertFails(
      getDoc(doc(userDb("owner-b"), "users/owner-a/matches/match-1")),
    );
    await assertFails(
      getDoc(doc(anonymousDb(), "users/owner-a/matches/match-1")),
    );
  });

  it("rejects malformed backups and mismatched document IDs", async () => {
    const db = userDb("owner-a");
    await assertFails(
      setDoc(doc(db, "users/owner-a/matches/match-1"), {
        ...backup,
        schemaVersion: 2,
      }),
    );
    await assertFails(
      setDoc(doc(db, "users/owner-a/matches/match-1"), {
        ...backup,
        match: { id: "different-id" },
      }),
    );
    await assertFails(
      setDoc(doc(db, "users/owner-a/matches/match-1"), {
        ...backup,
        checksum: "",
      }),
    );
  });
});

describe("public match ownership", () => {
  it("allows public reads but prevents another account changing the match", async () => {
    const ownerDb = userDb("owner-a");
    const match = {
      id: "match-1",
      ownerId: "owner-a",
      isPublic: true,
    };
    await assertSucceeds(setDoc(doc(ownerDb, "publicMatches/match-1"), match));
    await assertSucceeds(
      getDoc(doc(anonymousDb(), "publicMatches/match-1")),
    );
    await assertFails(
      updateDoc(doc(userDb("owner-b"), "publicMatches/match-1"), {
        title: "Hijacked",
      }),
    );
  });

  it("rejects forged ownership and non-public creates", async () => {
    const db = userDb("owner-a");
    await assertFails(
      setDoc(doc(db, "publicMatches/match-1"), {
        id: "match-1",
        ownerId: "owner-b",
        isPublic: true,
      }),
    );
    await assertFails(
      setDoc(doc(db, "publicMatches/match-2"), {
        id: "match-2",
        ownerId: "owner-a",
        isPublic: false,
      }),
    );
  });
});

describe("public tournament ownership", () => {
  it("allows public reads and restricts tournament updates to the owner", async () => {
    const ownerDb = userDb("organizer-a");
    const tournament = {
      ownerId: "organizer-a",
      isPublic: true,
      name: "Weekend League",
      standings: [],
    };
    await assertSucceeds(
      setDoc(doc(ownerDb, "publicTournaments/tournament-1"), tournament),
    );
    await assertSucceeds(
      getDoc(doc(anonymousDb(), "publicTournaments/tournament-1")),
    );
    await assertFails(
      updateDoc(doc(userDb("organizer-b"), "publicTournaments/tournament-1"), {
        name: "Hijacked League",
      }),
    );
  });

  it("rejects forged tournament ownership", async () => {
    await assertFails(
      setDoc(doc(userDb("organizer-a"), "publicTournaments/tournament-1"), {
        ownerId: "organizer-b",
        isPublic: true,
        name: "Forged League",
        standings: [],
      }),
    );
  });
});

describe("match sharing access control", () => {
  const matchId = "match-1";
  const sharedCopy = {
    id: matchId,
    ownerId: "owner-a",
    isPublic: false,
    title: "Friendly match",
  };

  it("grants access atomically and limits reads to the recipient", async () => {
    const ownerDb = userDb("owner-a");
    const recipientDb = userDb("recipient-b");
    const sharesRef = doc(ownerDb, `matchShares/${matchId}`);
    const sharedRef = doc(
      ownerDb,
      `sharedMatches/recipient-b/matches/${matchId}`,
    );

    await assertSucceeds(
      runTransaction(ownerDb, async (transaction) => {
        transaction.set(sharesRef, {
          ownerId: "owner-a",
          recipientIds: ["recipient-b"],
        });
        transaction.set(sharedRef, sharedCopy);
      }),
    );

    await assertSucceeds(
      getDoc(doc(recipientDb, `sharedMatches/recipient-b/matches/${matchId}`)),
    );
    await assertFails(
      getDoc(doc(userDb("outsider-c"), `sharedMatches/recipient-b/matches/${matchId}`)),
    );
  });

  it("denies recipient reads when a stale shared copy outlives its grant", async () => {
    const ownerDb = userDb("owner-a");
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const adminDb = context.firestore();
      await setDoc(doc(adminDb, `matchShares/${matchId}`), {
        ownerId: "owner-a",
        recipientIds: [],
      });
      await setDoc(
        doc(adminDb, `sharedMatches/recipient-b/matches/${matchId}`),
        sharedCopy,
      );
    });

    await assertFails(
      getDoc(doc(userDb("recipient-b"), `sharedMatches/recipient-b/matches/${matchId}`)),
    );
  });

  it("requires the matching ACL when writing a recipient copy", async () => {
    const ownerDb = userDb("owner-a");
    await assertFails(
      setDoc(
        doc(ownerDb, `sharedMatches/recipient-b/matches/${matchId}`),
        sharedCopy,
      ),
    );
  });

  it("revokes access and deletes the recipient copy in one transaction", async () => {
    const ownerDb = userDb("owner-a");
    const sharesRef = doc(ownerDb, `matchShares/${matchId}`);
    const sharedRef = doc(
      ownerDb,
      `sharedMatches/recipient-b/matches/${matchId}`,
    );

    await testEnv.withSecurityRulesDisabled(async (context) => {
      const adminDb = context.firestore();
      await setDoc(doc(adminDb, `matchShares/${matchId}`), {
        ownerId: "owner-a",
        recipientIds: ["recipient-b"],
      });
      await setDoc(
        doc(adminDb, `sharedMatches/recipient-b/matches/${matchId}`),
        sharedCopy,
      );
    });

    await assertSucceeds(
      runTransaction(ownerDb, async (transaction) => {
        transaction.update(sharesRef, { recipientIds: [] });
        transaction.delete(sharedRef);
      }),
    );
    await assertFails(
      getDoc(doc(userDb("recipient-b"), `sharedMatches/recipient-b/matches/${matchId}`)),
    );
  });

  it("enforces the maximum recipient count", async () => {
    const recipients = Array.from({ length: 501 }, (_, index) => `recipient-${index}`);
    await assertFails(
      setDoc(doc(userDb("owner-a"), `matchShares/${matchId}`), {
        ownerId: "owner-a",
        recipientIds: recipients,
      }),
    );
  });

  it("lets the owner clean up an orphaned shared copy after its ACL is removed", async () => {
    await testEnv.withSecurityRulesDisabled(async (context) => {
      const adminDb = context.firestore();
      await setDoc(
        doc(adminDb, `sharedMatches/recipient-b/matches/${matchId}`),
        sharedCopy,
      );
    });

    await assertSucceeds(
      deleteDoc(
        doc(userDb("owner-a"), `sharedMatches/recipient-b/matches/${matchId}`),
      ),
    );
  });

  it("prevents owners from adding themselves to their recipient list", async () => {
    await assertFails(
      setDoc(doc(userDb("owner-a"), `matchShares/${matchId}`), {
        ownerId: "owner-a",
        recipientIds: ["owner-a"],
      }),
    );
  });
});


describe("user profile privacy and ownership", () => {
  const makeProfile = (uid) => ({
    uid,
    displayName: "Alex Morgan",
    email: "alex@example.com",
    updatedAt: serverTimestamp(),
  });

  it("allows a user to create and read their own profile", async () => {
    const db = userDb("player-a");
    const reference = doc(db, "userProfiles/player-a");
    await assertSucceeds(setDoc(reference, makeProfile("player-a")));
    await assertSucceeds(getDoc(reference));
  });

  it("prevents another user and anonymous visitors from reading a private profile", async () => {
    await assertSucceeds(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), makeProfile("player-a")),
    );
    await assertFails(getDoc(doc(userDb("player-b"), "userProfiles/player-a")));
    await assertFails(getDoc(doc(anonymousDb(), "userProfiles/player-a")));
  });

  it("prevents forged profile ownership and invalid display names", async () => {
    await assertFails(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), makeProfile("player-b")),
    );
    await assertFails(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), {
        ...makeProfile("player-a"),
        displayName: "",
      }),
    );
    await assertFails(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), {
        ...makeProfile("player-a"),
        unexpectedAdmin: true,
      }),
    );
  });

  it("does not allow profile collection enumeration", async () => {
    await assertSucceeds(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), makeProfile("player-a")),
    );
    await assertFails(getDocs(collection(userDb("player-b"), "userProfiles")));
  });
});
