import { chmodSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { dirname, join } from "node:path";

export function sessionPath() {
  return process.env.COFFEE_DIAL_SESSION || join(homedir(), ".coffee-dial", "session");
}

export function readToken() {
  try {
    const saved = JSON.parse(readFileSync(sessionPath(), "utf8"));
    return typeof saved.syncToken === "string" ? saved.syncToken : null;
  } catch {
    return null;
  }
}

export function writeSession({ syncToken, email }) {
  const path = sessionPath();
  mkdirSync(dirname(path), { recursive: true });
  writeFileSync(path, `${JSON.stringify({ email, syncToken })}\n`, { mode: 0o600 });
  chmodSync(path, 0o600);
}
