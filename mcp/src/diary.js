import { readFileSync } from "node:fs";
import { parseBackup } from "./backup.js";
import { readToken } from "./session.js";
import { fetchSyncDiary } from "./sync.js";

export function loadBackup(path) {
  if (!path) {
    throw new Error(
      "Falta COFFEE_DIAL_BACKUP. Indicá la ruta de una exportación JSON hecha desde Cuenta.",
    );
  }
  let text;
  try {
    text = readFileSync(path, "utf8");
  } catch {
    throw new Error(`No pude leer la exportación en ${path}.`);
  }
  return parseBackup(text);
}

export async function loadDiary() {
  if (process.env.COFFEE_DIAL_BACKUP) return loadBackup(process.env.COFFEE_DIAL_BACKUP);
  const token = readToken();
  if (!token) {
    throw new Error("No hay sesión. En mcp, ejecutá npm run login e iniciá sesión con Google.");
  }
  return fetchSyncDiary(token);
}
