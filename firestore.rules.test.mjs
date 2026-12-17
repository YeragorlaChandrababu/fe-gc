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
  query,
  where,
  serverTimestamp,
  writeBatch,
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

  it("allows authenticated users to read only the public profile projection", async () => {
    const ownerDb = userDb("player-a");
    await assertSucceeds(setDoc(doc(ownerDb, "publicProfiles/player-a"), {
      uid: "player-a", displayName: "Alex Morgan",
      photoUrl: "https://example.com/avatar.png", updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(getDoc(doc(userDb("player-b"), "publicProfiles/player-a")));
    await assertFails(getDocs(collection(userDb("player-b"), "publicProfiles")));
    await assertFails(setDoc(doc(userDb("player-b"), "publicProfiles/player-a"), {
      uid: "player-a", displayName: "Changed", updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(ownerDb, "publicProfiles/player-a"), {
      uid: "player-a", displayName: "Alex Morgan", email: "private@example.com",
      updatedAt: serverTimestamp(),
    }));
  });

  it("does not allow profile collection enumeration", async () => {
    await assertSucceeds(
      setDoc(doc(userDb("player-a"), "userProfiles/player-a"), makeProfile("player-a")),
    );
    await assertFails(getDocs(collection(userDb("player-b"), "userProfiles")));
  });
});


describe("team membership and scoped roles", () => {
  const team = (ownerId) => ({
    id: "team-1",
    ownerId,
    name: "Harriers",
    location: "Bengaluru",
    colorHex: "#2E7D32",
    logoUrl: null,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    syncVersion: 0,
  });

  it("creates a team and its owner membership atomically", async () => {
    const db = userDb("owner-a");
    const teamRef = doc(db, "teams/team-1");
    await assertSucceeds(runTransaction(db, async (tx) => {
      tx.set(teamRef, team("owner-a"));
      tx.set(doc(db, "teams/team-1/members/owner-a"), {
        userId: "owner-a", role: "OWNER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
    }));
    await assertSucceeds(getDoc(teamRef));
    await assertSucceeds(getDoc(doc(db, "teams/team-1/members/owner-a")));
  });

  it("accepts only the next cloud sync version and rejects stale writers", async () => {
    const db = userDb("owner-a");
    const ref = doc(db, "teams/team-1");
    await assertSucceeds(setDoc(ref, team("owner-a")));
    await assertSucceeds(updateDoc(ref, {
      syncVersion: 1, lastSyncOperationId: "operation-1", updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(ref, {
      syncVersion: 3, lastSyncOperationId: "stale-operation", updatedAt: serverTimestamp(),
    }));
  });

  it("allows a team owner to invite a player but not assign owner role", async () => {
    const db = userDb("owner-a");
    await assertSucceeds(setDoc(doc(db, "teams/team-1"), team("owner-a")));
    await assertSucceeds(setDoc(doc(db, "teams/team-1/members/owner-a"), {
      userId: "owner-a", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(setDoc(doc(db, "teams/team-1/members/player-b"), {
      userId: "player-b", role: "PLAYER", status: "INVITED",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(db, "teams/team-1/members/player-c"), {
      userId: "player-c", role: "OWNER", status: "INVITED",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it("restricts manager promotion to team owners", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), team("owner-a"));
      await setDoc(doc(db, "teams/team-1/members/owner-a"), {
        userId: "owner-a", role: "OWNER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
      await setDoc(doc(db, "teams/team-1/members/manager-b"), {
        userId: "manager-b", role: "MANAGER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
      await setDoc(doc(db, "teams/team-1/members/player-c"), {
        userId: "player-c", role: "PLAYER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
    });
    await assertFails(updateDoc(doc(userDb("manager-b"), "teams/team-1/members/player-c"), {
      role: "MANAGER", updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(doc(userDb("manager-b"), "teams/team-1/members/player-c"), {
      role: "CAPTAIN", updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(doc(userDb("owner-a"), "teams/team-1/members/player-c"), {
      role: "MANAGER", updatedAt: serverTimestamp(),
    }));
  });

  it("lets an invited player accept without changing their role", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), team("owner-a"));
      await setDoc(doc(db, "teams/team-1/members/player-b"), {
        userId: "player-b", role: "PLAYER", status: "INVITED",
      });
    });
    await assertSucceeds(updateDoc(doc(userDb("player-b"), "teams/team-1/members/player-b"), {
      status: "ACTIVE", updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(doc(userDb("player-b"), "teams/team-1/members/player-b"), {
      role: "MANAGER", status: "ACTIVE", updatedAt: serverTimestamp(),
    }));
  });

  it("prevents even the team owner from deleting the owner membership", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), team("owner-a"));
      await setDoc(doc(db, "teams/team-1/members/owner-a"), {
        userId: "owner-a", role: "OWNER", status: "ACTIVE",
      });
    });
    await assertFails(deleteDoc(doc(userDb("owner-a"), "teams/team-1/members/owner-a")));
  });

  it("prevents managers from removing another manager", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), team("owner-a"));
      await setDoc(doc(db, "teams/team-1/members/owner-a"), {
        userId: "owner-a", role: "OWNER", status: "ACTIVE",
      });
      await setDoc(doc(db, "teams/team-1/members/manager-b"), {
        userId: "manager-b", role: "MANAGER", status: "ACTIVE",
      });
    });
    await assertFails(deleteDoc(doc(userDb("manager-b"), "teams/team-1/members/manager-b")));
  });

  it("prevents a non-member from reading a private team", async () => {
    await assertSucceeds(setDoc(doc(userDb("owner-a"), "teams/team-1"), team("owner-a")));
    await assertFails(getDoc(doc(userDb("outsider"), "teams/team-1")));
  });
});

describe("tournament membership and scoped roles", () => {
  const tournament = (ownerId) => ({
    id: "cup-1", ownerId, name: "City Cup", isPublic: false,
    status: "REGISTRATION", logoUrl: null,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(), syncVersion: 0,
  });

  it("creates a tournament with its owner membership", async () => {
    const db = userDb("organizer-a");
    const ref = doc(db, "tournaments/cup-1");
    await assertSucceeds(runTransaction(db, async (tx) => {
      tx.set(ref, tournament("organizer-a"));
      tx.set(doc(db, "tournaments/cup-1/members/organizer-a"), {
        userId: "organizer-a", role: "OWNER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
    }));
    await assertSucceeds(getDoc(ref));
  });

  it("accepts only the next tournament sync version", async () => {
    const db = userDb("organizer-a");
    const ref = doc(db, "tournaments/cup-1");
    await assertSucceeds(setDoc(ref, tournament("organizer-a")));
    await assertSucceeds(updateDoc(ref, {
      syncVersion: 1, lastSyncOperationId: "operation-1", updatedAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(ref, {
      syncVersion: 4, lastSyncOperationId: "stale-operation", updatedAt: serverTimestamp(),
    }));
  });

  it("allows only tournament managers to invite scoped roles", async () => {
    const db = userDb("organizer-a");
    await assertSucceeds(setDoc(doc(db, "tournaments/cup-1"), tournament("organizer-a")));
    await assertSucceeds(setDoc(doc(db, "tournaments/cup-1/members/organizer-a"), {
      userId: "organizer-a", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(setDoc(doc(db, "tournaments/cup-1/members/scorer-b"), {
      userId: "scorer-b", role: "SCORER", status: "INVITED",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(db, "tournaments/cup-1/members/owner-c"), {
      userId: "owner-c", role: "OWNER", status: "INVITED",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it("preserves the original creation timestamp when an invited member accepts", async () => {
    const createdAt = new Date("2026-01-01T00:00:00.000Z");
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/cup-1"), tournament("organizer-a"));
      await setDoc(doc(db, "tournaments/cup-1/members/organizer-a"), {
        userId: "organizer-a", role: "OWNER", status: "ACTIVE",
        createdAt, updatedAt: createdAt,
      });
      await setDoc(doc(db, "tournaments/cup-1/members/player-b"), {
        userId: "player-b", role: "PLAYER", status: "INVITED",
        createdAt, updatedAt: createdAt,
      });
    });
    const memberRef = doc(userDb("player-b"), "tournaments/cup-1/members/player-b");
    await assertFails(updateDoc(memberRef, {
      status: "ACTIVE", createdAt: new Date("2026-02-01T00:00:00.000Z"),
      updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(memberRef, {
      status: "ACTIVE", updatedAt: serverTimestamp(),
    }));
  });

  it("restricts organizer promotion to tournament owners", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/cup-1"), tournament("owner-a"));
      await setDoc(doc(db, "tournaments/cup-1/members/owner-a"), {
        userId: "owner-a", role: "OWNER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
      await setDoc(doc(db, "tournaments/cup-1/members/organizer-b"), {
        userId: "organizer-b", role: "ORGANIZER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
      await setDoc(doc(db, "tournaments/cup-1/members/player-c"), {
        userId: "player-c", role: "PLAYER", status: "ACTIVE",
        createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
    });
    await assertFails(updateDoc(doc(userDb("organizer-b"), "tournaments/cup-1/members/player-c"), {
      role: "ORGANIZER", updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(doc(userDb("organizer-b"), "tournaments/cup-1/members/player-c"), {
      role: "SCORER", updatedAt: serverTimestamp(),
    }));
    await assertSucceeds(updateDoc(doc(userDb("owner-a"), "tournaments/cup-1/members/player-c"), {
      role: "ORGANIZER", updatedAt: serverTimestamp(),
    }));
  });

  it("allows public tournament reads but protects private tournaments", async () => {
    await assertSucceeds(setDoc(doc(userDb("owner-a"), "tournaments/cup-1"), {
      ...tournament("owner-a"), isPublic: true,
    }));
    await assertSucceeds(getDoc(doc(anonymousDb(), "tournaments/cup-1")));
  });
});


describe("organization membership privilege boundaries", () => {
  it("prevents a user from creating an owner membership without creating the organization", async () => {
    await assertFails(setDoc(doc(userDb("attacker"), "teams/team-x/members/attacker"), {
      userId: "attacker", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(userDb("attacker"), "tournaments/cup-x/members/attacker"), {
      userId: "attacker", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it("prevents a member from adding privileged fields to their membership", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), {
        id: "team-1", ownerId: "owner-a", name: "Harriers",
        location: "", colorHex: "#2E7D32",
      });
      await setDoc(doc(db, "teams/team-1/members/player-b"), {
        userId: "player-b", role: "PLAYER", status: "INVITED",
      });
    });
    await assertFails(updateDoc(doc(userDb("player-b"), "teams/team-1/members/player-b"), {
      status: "ACTIVE", isAdmin: true, updatedAt: serverTimestamp(),
    }));
  });
});


describe("team player profiles", () => {
  const team = {
    id: "team-1", ownerId: "owner-a", name: "Harriers",
    location: "", colorHex: "#2E7D32",
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };
  const player = {
    id: "player-1", teamId: "team-1", name: "Sam",
    nickname: "Sammy", jerseyNumber: 7, battingStyle: "Right hand",
    bowlingStyle: "Right arm medium", role: "ALL_ROUNDER",
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };

  it("allows active team managers to create player profiles", async () => {
    const db = userDb("owner-a");
    await assertSucceeds(setDoc(doc(db, "teams/team-1"), team));
    await assertSucceeds(setDoc(doc(db, "teams/team-1/players/player-1"), player));
  });

  it("allows active team members to read player profiles but blocks outsiders", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/team-1"), team);
      await setDoc(doc(db, "teams/team-1/members/player-b"), {
        userId: "player-b", role: "PLAYER", status: "ACTIVE",
      });
      await setDoc(doc(db, "teams/team-1/players/player-1"), player);
    });
    await assertSucceeds(getDoc(doc(userDb("player-b"), "teams/team-1/players/player-1")));
    await assertFails(getDoc(doc(userDb("outsider"), "teams/team-1/players/player-1")));
  });

  it("rejects invalid player roles and privileged fields", async () => {
    const db = userDb("owner-a");
    await assertSucceeds(setDoc(doc(db, "teams/team-1"), team));
    await assertFails(setDoc(doc(db, "teams/team-1/players/player-1"), {
      ...player, role: "ADMIN",
    }));
    await assertFails(setDoc(doc(db, "teams/team-1/players/player-2"), {
      ...player, id: "player-2", isCaptainOwner: true,
    }));
  });
});

describe("tournament team registration workflow", () => {
  const tournament = {
    id: "cup-1", ownerId: "organizer-a", name: "City Cup",
    isPublic: true, status: "REGISTRATION",
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };
  const team = {
    id: "team-1", ownerId: "team-owner", name: "Harriers",
    location: "", colorHex: "#2E7D32",
  };
  const registration = {
    teamId: "team-1", teamName: "Harriers", submittedBy: "team-owner",
    status: "PENDING", createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };

  it("allows a team owner to apply to an open public tournament", async () => {
    const db = userDb("team-owner");
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const admin = ctx.firestore();
      await setDoc(doc(admin, "tournaments/cup-1"), tournament);
      await setDoc(doc(admin, "teams/team-1"), team);
      await setDoc(doc(admin, "teams/team-1/members/team-owner"), {
        userId: "team-owner", role: "OWNER", status: "ACTIVE",
      });
    });
    await assertSucceeds(setDoc(
      doc(db, "tournaments/cup-1/registrations/team-1"), registration,
    ));
  });

  it("allows tournament organizers to record immutable registration review history", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const admin = ctx.firestore();
      await setDoc(doc(admin, "tournaments/cup-1"), tournament);
      await setDoc(doc(admin, "tournaments/cup-1/members/organizer-a"), {
        userId: "organizer-a", role: "OWNER", status: "ACTIVE",
      });
      await setDoc(doc(admin, "tournaments/cup-1/registrations/team-1"), {
        ...registration, createdAt: new Date(), updatedAt: new Date(),
      });
    });
    const db = userDb("organizer-a");
    await assertSucceeds(updateDoc(
      doc(db, "tournaments/cup-1/registrations/team-1"),
      { status: "APPROVED", updatedAt: serverTimestamp() },
    ));
    const event = doc(db, "tournaments/cup-1/auditLogs/review-1");
    await assertSucceeds(setDoc(event, {
      action: "REGISTRATION_APPROVED", actorId: "organizer-a",
      targetUserId: "team-owner", previousRole: "", newRole: "",
      previousStatus: "PENDING", newStatus: "APPROVED",
      createdAt: serverTimestamp(),
    }));
    await assertFails(updateDoc(event, { action: "REGISTRATION_REJECTED" }));
  });

  it("prevents a non-member or private tournament from accepting applications", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const admin = ctx.firestore();
      await setDoc(doc(admin, "tournaments/cup-1"), { ...tournament, isPublic: false });
      await setDoc(doc(admin, "teams/team-1"), team);
    });
    await assertFails(setDoc(
      doc(userDb("team-owner"), "tournaments/cup-1/registrations/team-1"),
      registration,
    ));
  });
});

describe("atomic local team publishing", () => {
  it("creates the cloud team, owner membership and roster in one authorized batch", async () => {
    const db = userDb("publisher-a");
    const batch = writeBatch(db);
    batch.set(doc(db, "teams/local-team-1"), {
      id: "local-team-1", ownerId: "publisher-a", name: "Local XI",
      location: "Bengaluru", colorHex: "#2E7D32",
      captainId: "player-1", viceCaptainId: null,
      logoUrl: null, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    batch.set(doc(db, "teams/local-team-1/members/publisher-a"), {
      userId: "publisher-a", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    batch.set(doc(db, "teams/local-team-1/players/player-1"), {
      id: "player-1", teamId: "local-team-1", name: "Alex",
      nickname: "", jerseyNumber: 7, battingStyle: "Right hand",
      bowlingStyle: "Right arm medium", role: "ALL_ROUNDER",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    await assertSucceeds(batch.commit());
    await assertSucceeds(getDoc(doc(db, "teams/local-team-1/players/player-1")));
    await assertFails(setDoc(doc(db, "teams/local-team-1"), {
      id: "local-team-1", ownerId: "publisher-a", name: "Replacement XI",
      location: "Bengaluru", colorHex: "#2E7D32",
      captainId: null, viceCaptainId: null,
      logoUrl: null, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it("does not allow a publisher to overwrite a team owned by another account", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "teams/local-team-2"), {
        id: "local-team-2", ownerId: "owner-a", name: "Protected XI",
        location: "", colorHex: "#2E7D32",
        createdAt: new Date(), updatedAt: new Date(),
      });
    });
    await assertFails(setDoc(doc(userDb("publisher-b"), "teams/local-team-2"), {
      id: "local-team-2", ownerId: "publisher-b", name: "Overwrite",
      location: "", colorHex: "#2E7D32",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });
});

describe("atomic local tournament publishing", () => {
  it("creates a public tournament, owner membership and pending team registrations atomically", async () => {
    const db = userDb("organizer-a");
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const admin = ctx.firestore();
      for (const teamId of ["team-a", "team-b"]) {
        await setDoc(doc(admin, "teams/" + teamId), {
          id: teamId, ownerId: "organizer-a", name: teamId.toUpperCase(),
          location: "", colorHex: "#2E7D32",
          createdAt: new Date(), updatedAt: new Date(),
        });
      }
    });
    const batch = writeBatch(db);
    batch.set(doc(db, "tournaments/local-cup"), {
      id: "local-cup", ownerId: "organizer-a", name: "Local Cup",
      isPublic: true, status: "REGISTRATION", logoUrl: null,
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    batch.set(doc(db, "tournaments/local-cup/members/organizer-a"), {
      userId: "organizer-a", role: "OWNER", status: "ACTIVE",
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
    for (const teamId of ["team-a", "team-b"]) {
      batch.set(doc(db, "tournaments/local-cup/registrations/" + teamId), {
        teamId, teamName: teamId.toUpperCase(), submittedBy: "organizer-a",
        status: "PENDING", createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
      });
    }
    await assertSucceeds(batch.commit());
  });
});


describe("user invitation inbox", () => {
  it("allows a team manager to atomically create a private invitation inbox item", async () => {
    const db = userDb("manager-a");
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "teams/team-inbox"), { id: "team-inbox", ownerId: "manager-a", name: "Inbox XI", location: "", colorHex: "#2E7D32", createdAt: new Date(), updatedAt: new Date() });
    });
    const batch = writeBatch(db);
    batch.set(doc(db, "teams/team-inbox/members/player-a"), { userId: "player-a", role: "PLAYER", status: "INVITED", createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
    batch.set(doc(db, "userInvitations/player-a/items/TEAM_team-inbox"), { id: "TEAM_team-inbox", organizationId: "team-inbox", organizationType: "TEAM", organizationName: "Inbox XI", role: "PLAYER", status: "INVITED", createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
    await assertSucceeds(batch.commit());
    await assertSucceeds(getDoc(doc(userDb("player-a"), "userInvitations/player-a/items/TEAM_team-inbox")));
    await assertFails(getDoc(doc(userDb("other-user"), "userInvitations/player-a/items/TEAM_team-inbox")));
  });
  it("lets the invitee activate an inbox item without changing its role", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "userInvitations/player-a/items/TEAM_team-inbox"), { id: "TEAM_team-inbox", organizationId: "team-inbox", organizationType: "TEAM", organizationName: "Inbox XI", role: "PLAYER", status: "INVITED", createdAt: new Date(), updatedAt: new Date() });
    });
    await assertSucceeds(updateDoc(doc(userDb("player-a"), "userInvitations/player-a/items/TEAM_team-inbox"), { status: "ACTIVE", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(userDb("player-a"), "userInvitations/player-a/items/TEAM_team-inbox"), { status: "ACTIVE", role: "MANAGER", updatedAt: serverTimestamp() }));
  });
  it("rejects inbox writes from unrelated users", async () => {
    await assertFails(setDoc(doc(userDb("attacker"), "userInvitations/victim/items/TEAM_x"), { id: "TEAM_x", organizationId: "x", organizationType: "TEAM", organizationName: "Fake", role: "MANAGER", status: "INVITED", createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  });
});

describe("tournament match link access", () => {
  beforeEach(async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/link-cup"), {
        id: "link-cup", ownerId: "owner-a", name: "Link Cup",
        isPublic: true, status: "REGISTRATION",
      });
      await setDoc(doc(db, "tournaments/link-cup/members/organizer-a"), {
        userId: "organizer-a", role: "ORGANIZER", status: "ACTIVE",
      });
      await setDoc(doc(db, "tournaments/link-cup/members/player-a"), {
        userId: "player-a", role: "PLAYER", status: "ACTIVE",
      });
    });
  });

  it("allows active members to resolve a linked match but prevents them from creating or changing links", async () => {
    const link = {
      matchId: "linked-match", tournamentId: "link-cup",
      ownerId: "organizer-a", createdAt: serverTimestamp(),
    };
    const reference = doc(userDb("organizer-a"), "tournamentMatchLinks/linked-match");
    await assertSucceeds(setDoc(reference, link));
    await assertSucceeds(getDoc(doc(userDb("player-a"), "tournamentMatchLinks/linked-match")));
    await assertFails(getDoc(doc(userDb("outsider"), "tournamentMatchLinks/linked-match")));
    await assertFails(setDoc(doc(userDb("player-a"), "tournamentMatchLinks/another-match"), {
      ...link, matchId: "another-match",
    }));
    await assertFails(updateDoc(reference, { tournamentId: "another-cup" }));
  });
});

describe("tournament match summary access", () => {
  beforeEach(async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/score-cup"), {
        id: "score-cup", ownerId: "owner-a", name: "Score Cup",
        isPublic: true, status: "REGISTRATION",
      });
      await setDoc(doc(db, "tournaments/score-cup/members/organizer-a"), {
        userId: "organizer-a", role: "ORGANIZER", status: "ACTIVE",
      });
      await setDoc(doc(db, "tournaments/score-cup/members/player-a"), {
        userId: "player-a", role: "PLAYER", status: "ACTIVE",
      });
    });
  });

  it("lets active tournament members read live summaries but only match owners update them", async () => {
    const summary = {
      id: "score-match", tournamentId: "score-cup", ownerId: "organizer-a",
      isPublic: false, homeTeam: "Rangers", awayTeam: "Warriors", venue: "Main Ground",
      inningsScores: ["42/2 (4.0)"], status: "IN_PROGRESS", result: null,
      updatedAt: serverTimestamp(),
    };
    const reference = doc(userDb("organizer-a"), "tournaments/score-cup/matchSummaries/score-match");
    await assertSucceeds(setDoc(reference, summary));
    await assertSucceeds(getDoc(doc(userDb("player-a"), "tournaments/score-cup/matchSummaries/score-match")));
    await assertFails(getDoc(doc(userDb("outsider"), "tournaments/score-cup/matchSummaries/score-match")));
    await assertSucceeds(updateDoc(reference, { inningsScores: ["58/3 (6.0)"], updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(userDb("player-a"), "tournaments/score-cup/matchSummaries/score-match"), {
      status: "COMPLETED", updatedAt: serverTimestamp(),
    }));
  });
});

describe("tournament fixture schedule access", () => {
  const fixture = {
    id: "round-1-match-1", tournamentId: "fixture-cup",
    round: 1, matchNumber: 1,
    homeTeamId: "team-a", homeTeamName: "Rangers",
    awayTeamId: "team-b", awayTeamName: "Warriors",
    status: "SCHEDULED", scheduledAtMillis: null,
    venue: "Central Ground", overs: 10, matchId: null,
  };

  beforeEach(async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/fixture-cup"), {
        id: "fixture-cup", ownerId: "owner-a", name: "Fixture Cup",
        isPublic: true, status: "REGISTRATION",
      });
      await setDoc(doc(db, "tournaments/fixture-cup/members/organizer-a"), {
        userId: "organizer-a", role: "ORGANIZER", status: "ACTIVE",
      });
      await setDoc(doc(db, "tournaments/fixture-cup/members/player-a"), {
        userId: "player-a", role: "PLAYER", status: "ACTIVE",
      });
    });
  });

  it("allows active members to read schedules but only organizers and owners to create them", async () => {
    await assertSucceeds(getDocs(collection(userDb("player-a"), "tournaments/fixture-cup/fixtures")));
    await assertSucceeds(setDoc(doc(userDb("organizer-a"), "tournaments/fixture-cup/fixtures/round-1-match-1"), fixture));
    await assertFails(setDoc(doc(userDb("player-a"), "tournaments/fixture-cup/fixtures/round-1-match-2"), {
      ...fixture, id: "round-1-match-2",
    }));
    await assertFails(getDocs(collection(userDb("outsider"), "tournaments/fixture-cup/fixtures")));
  });

  it("allows fixture regeneration until match linkage, then locks the pairing", async () => {
    const organizerDb = userDb("organizer-a");
    const reference = doc(organizerDb, "tournaments/fixture-cup/fixtures/round-1-match-1");
    await assertSucceeds(setDoc(reference, fixture));
    await assertSucceeds(updateDoc(reference, { venue: "School Ground", scheduledAtMillis: 1790000000000 }));
    await assertSucceeds(updateDoc(reference, { awayTeamId: "team-c", awayTeamName: "Falcons" }));
    await assertSucceeds(updateDoc(reference, { matchId: "match-123" }));
    await assertFails(updateDoc(reference, { awayTeamId: "team-d", awayTeamName: "Tigers" }));
  });

  it("prevents deleting a fixture once it is linked to a match", async () => {
    const organizerDb = userDb("organizer-a");
    const reference = doc(organizerDb, "tournaments/fixture-cup/fixtures/round-1-match-1");
    await assertSucceeds(setDoc(reference, fixture));
    await assertSucceeds(updateDoc(reference, { matchId: "match-123" }));
    await assertFails(deleteDoc(reference));
  });
});

describe("shared tournament read access", () => {
  it("allows active members to read registration lists without granting write access", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/shared-cup"), {
        id: "shared-cup", ownerId: "organizer-a", name: "Shared Cup",
        isPublic: false, status: "REGISTRATION",
      });
      await setDoc(doc(db, "tournaments/shared-cup/members/player-b"), {
        userId: "player-b", role: "SPECTATOR", status: "ACTIVE",
      });
      await setDoc(doc(db, "tournaments/shared-cup/registrations/team-1"), {
        teamId: "team-1", teamName: "Harriers", submittedBy: "team-owner",
        status: "APPROVED",
      });
    });
    const memberDb = userDb("player-b");
    await assertSucceeds(getDocs(collection(memberDb, "tournaments/shared-cup/registrations")));
    await assertFails(setDoc(doc(memberDb, "tournaments/shared-cup/registrations/team-2"), {
      teamId: "team-2", teamName: "Rangers", submittedBy: "player-b",
      status: "PENDING", createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });
});

describe("organization member lifecycle controls", () => {
  it("allows an active team manager to suspend a member and blocks the suspended member from reading the roster", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/lifecycle-team"), {
        id: "lifecycle-team", ownerId: "owner-a", name: "Lifecycle XI",
        location: "", colorHex: "#2E7D32",
      });
      await setDoc(doc(db, "teams/lifecycle-team/members/manager-a"), {
        userId: "manager-a", role: "MANAGER", status: "ACTIVE",
      });
      await setDoc(doc(db, "teams/lifecycle-team/members/player-b"), {
        userId: "player-b", role: "PLAYER", status: "ACTIVE",
      });
      await setDoc(doc(db, "teams/lifecycle-team/players/player-1"), {
        id: "player-1", teamId: "lifecycle-team", name: "Sam",
        nickname: "", battingStyle: "", bowlingStyle: "", role: "BATTER",
      });
      await setDoc(doc(db, "userInvitations/player-b/items/TEAM_lifecycle-team"), {
        id: "TEAM_lifecycle-team", organizationId: "lifecycle-team",
        organizationType: "TEAM", organizationName: "Lifecycle XI",
        role: "PLAYER", status: "ACTIVE", createdAt: new Date(), updatedAt: new Date(),
      });
    });
    const batch = writeBatch(userDb("manager-a"));
    batch.update(doc(userDb("manager-a"), "teams/lifecycle-team/members/player-b"), {
      status: "SUSPENDED", updatedAt: serverTimestamp(),
    });
    batch.update(doc(userDb("manager-a"), "userInvitations/player-b/items/TEAM_lifecycle-team"), {
      status: "SUSPENDED", updatedAt: serverTimestamp(),
    });
    await assertSucceeds(batch.commit());
    await assertFails(getDoc(doc(userDb("player-b"), "teams/lifecycle-team/players/player-1")));
  });

  it("allows an organizer to revoke a non-owner membership and its inbox entry", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "tournaments/lifecycle-cup"), {
        id: "lifecycle-cup", ownerId: "organizer-a", name: "Lifecycle Cup",
        isPublic: false, status: "REGISTRATION",
      });
      await setDoc(doc(db, "tournaments/lifecycle-cup/members/player-b"), {
        userId: "player-b", role: "SPECTATOR", status: "ACTIVE",
      });
      await setDoc(doc(db, "userInvitations/player-b/items/TOURNAMENT_lifecycle-cup"), {
        id: "TOURNAMENT_lifecycle-cup", organizationId: "lifecycle-cup",
        organizationType: "TOURNAMENT", organizationName: "Lifecycle Cup",
        role: "SPECTATOR", status: "ACTIVE", createdAt: new Date(), updatedAt: new Date(),
      });
    });
    const batch = writeBatch(userDb("organizer-a"));
    batch.delete(doc(userDb("organizer-a"), "tournaments/lifecycle-cup/members/player-b"));
    batch.delete(doc(userDb("organizer-a"), "userInvitations/player-b/items/TOURNAMENT_lifecycle-cup"));
    await assertSucceeds(batch.commit());
  });

  it("does not allow a captain or player to manage team membership", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, "teams/roles-team"), {
        id: "roles-team", ownerId: "owner-a", name: "Roles XI",
        location: "", colorHex: "#2E7D32",
      });
      await setDoc(doc(db, "teams/roles-team/members/captain-a"), {
        userId: "captain-a", role: "CAPTAIN", status: "ACTIVE",
      });
      await setDoc(doc(db, "teams/roles-team/members/player-a"), {
        userId: "player-a", role: "PLAYER", status: "ACTIVE",
      });
    });
    await assertFails(deleteDoc(doc(userDb("captain-a"), "teams/roles-team/members/player-a")));
    await assertFails(deleteDoc(doc(userDb("player-a"), "teams/roles-team/members/captain-a")));
  });
});

describe("private organization backup", () => {
  it("restores private leagues by owner query without exposing them to others", async () => {
    const owner = userDb("owner-a");
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "tournaments/private-league"), {
        id: "private-league", name: "Private League", ownerId: "owner-a", isPublic: false
      });
    });
    const owned = await assertSucceeds(getDocs(query(collection(owner, "tournaments"), where("ownerId", "==", "owner-a"))));
    assert.equal(owned.size, 1);
    await assertFails(getDoc(doc(userDb("owner-b"), "tournaments/private-league")));
    await assertFails(getDocs(query(collection(userDb("owner-b"), "tournaments"), where("ownerId", "==", "owner-a"))));
    await assertFails(getDoc(doc(anonymousDb(), "tournaments/private-league")));
  });
});

describe("shared score discovery", () => {
  it("lists only the recipient index and protects scores after revocation", async () => {
    const owner = userDb("owner-a");
    const recipient = userDb("recipient-b");
    const grant = doc(owner, "matchShares/indexed-match");
    const index = doc(owner, "sharedMatches/recipient-b/index/indexed-match");
    const score = doc(owner, "sharedMatches/recipient-b/matches/indexed-match");
    const batch = writeBatch(owner);
    batch.set(grant, { ownerId: "owner-a", recipientIds: ["recipient-b"] });
    batch.set(index, { matchId: "indexed-match", ownerId: "owner-a" });
    batch.set(score, { id: "indexed-match", ownerId: "owner-a", isPublic: false });
    await assertSucceeds(batch.commit());
    const listing = await assertSucceeds(getDocs(collection(recipient, "sharedMatches/recipient-b/index")));
    assert.equal(listing.size, 1);
    await assertFails(getDocs(collection(userDb("outsider-c"), "sharedMatches/recipient-b/index")));
    await assertFails(getDocs(collection(recipient, "sharedMatches/recipient-b/matches")));
    await assertSucceeds(getDoc(doc(recipient, score.path)));
    await assertSucceeds(updateDoc(grant, { recipientIds: [] }));
    await assertFails(getDoc(doc(recipient, score.path)));
    await assertFails(setDoc(doc(owner, "sharedMatches/recipient-b/index/indexed-match"), { matchId: "indexed-match", ownerId: "owner-a" }));
    await assertSucceeds(deleteDoc(index));
  });
  it("rejects index entries without a matching owner and grant", async () => {
    await assertFails(setDoc(doc(userDb("owner-a"), "sharedMatches/recipient-b/index/forged"), {
      matchId: "forged", ownerId: "owner-a"
    }));
  });
});
