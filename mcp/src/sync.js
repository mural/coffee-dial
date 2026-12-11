import { parseSyncDocument } from "./backup.js";

const ORIGIN = "https://auth-coffee.muralooo.win";

export async function fetchSyncDiary(token, fetchImpl = fetch) {
  if (typeof token !== "string" || !token.startsWith("cd.")) {
    throw new Error("La sesión local no es válida. Volvé a iniciar sesión.");
  }
  const response = await fetchImpl(`${ORIGIN}/api/sync`, {
    method: "GET",
    headers: { Authorization: `Bearer ${token}`, Accept: "application/json" },
  });
  if (response.status === 401) {
    throw new Error("La sesión venció. Volvé a iniciar sesión.");
  }
  if (!response.ok) {
    throw new Error(`Sync respondió ${response.status}.`);
  }
  return parseSyncDocument(await response.text());
}

export async function logout(token, fetchImpl = fetch) {
  if (typeof token !== "string" || !token.startsWith("cd.")) return;
  await fetchImpl(`${ORIGIN}/api/logout`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}` },
  });
}
