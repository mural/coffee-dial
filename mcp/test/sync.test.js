import assert from "node:assert/strict";
import { mkdtempSync, readFileSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { listCoffees, parseSyncDocument } from "../src/backup.js";
import { createLoginAttempt, exchangeTicket, startUrl } from "../src/login.js";
import { fetchSyncDiary } from "../src/sync.js";

const backup = {
  format: "coffee-dial-backup",
  schemaVersion: 20,
  exportedAt: "2026-12-09T18:30:00Z",
  beans: [{ id: "huila", name: "Huila", roaster: "Sur", origin: "Huila", photo: { id: "p", jpeg: "SECRET" } }],
  shots: [
    {
      id: "shot-1",
      beanId: "huila",
      createdAt: Date.parse("2026-12-08T12:00:00Z"),
      dose: 18,
      output: 36,
      seconds: 28,
      grind: "1.8",
      notes: "",
      rating: 4,
    },
  ],
  recipes: [],
};

test("a sync document keeps the revision and drops photos", () => {
  const diary = parseSyncDocument(JSON.stringify({ protocol: 2, revision: 12, backup }));
  const listed = listCoffees(diary);
  assert.equal(listed.source, "coffee-dial-sync");
  assert.equal(listed.revision, 12);
  assert.equal(listed.coffees[0].name, "Huila");
  assert.equal(JSON.stringify(listed).includes("SECRET"), false);
});

test("an expired session is reported without the response body", async () => {
  await assert.rejects(
    fetchSyncDiary("cd." + "a".repeat(43), async () => ({
      ok: false,
      status: 401,
      text: async () => "{\"email\":\"secret@example.com\"}",
    })),
    /sesión venció/,
  );
});

test("login keeps only the requested account and stores the token outside the response", async () => {
  const directory = mkdtempSync(join(tmpdir(), "coffee-dial-session-"));
  process.env.COFFEE_DIAL_SESSION = join(directory, "session");
  const attempt = createLoginAttempt();
  assert.equal(attempt.verifier.length, 43);
  assert.equal(attempt.challenge.length, 43);
  const url = new URL(startUrl(attempt, "http://127.0.0.1:9/"));
  assert.equal(url.searchParams.get("platform"), "web");
  assert.equal(url.searchParams.get("return_to"), "http://127.0.0.1:9/");

  let loggedOut = false;
  await assert.rejects(
    exchangeTicket(attempt, { attempt: "a".repeat(43), code: "b".repeat(43) }, async (target, options) => {
      if (target.endsWith("/exchange")) {
        return {
          ok: true,
          json: async () => ({ email: "other@example.com", syncToken: "cd." + "c".repeat(43) }),
        };
      }
      loggedOut = options.method === "POST";
      return { ok: true };
    }),
    /mural86@gmail.com/,
  );
  assert.equal(loggedOut, true);

  await exchangeTicket(attempt, { attempt: "a".repeat(43), code: "b".repeat(43) }, async () => ({
    ok: true,
    json: async () => ({ email: "mural86@gmail.com", syncToken: "cd." + "d".repeat(43) }),
  }));
  const saved = JSON.parse(readFileSync(process.env.COFFEE_DIAL_SESSION, "utf8"));
  assert.equal(saved.email, "mural86@gmail.com");
  assert.equal(saved.syncToken.startsWith("cd."), true);
  assert.equal(statSync(process.env.COFFEE_DIAL_SESSION).mode & 0o777, 0o600);
  delete process.env.COFFEE_DIAL_SESSION;
});
