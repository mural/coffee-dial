import { createHash, randomBytes } from "node:crypto";
import { createServer } from "node:http";
import { spawn } from "node:child_process";
import { pathToFileURL } from "node:url";
import { writeSession } from "./session.js";
import { logout } from "./sync.js";

const ORIGIN = "https://auth-coffee.muralooo.win";
const ACCOUNT = (process.env.COFFEE_DIAL_EMAIL || "mural86@gmail.com").trim().toLowerCase();

export function createLoginAttempt() {
  const verifier = randomBytes(32).toString("base64url");
  const state = randomBytes(32).toString("base64url");
  const challenge = createHash("sha256").update(verifier).digest("base64url");
  return { verifier, state, challenge };
}

export function startUrl(attempt, returnTo) {
  const url = new URL(`${ORIGIN}/google/start`);
  url.searchParams.set("challenge", attempt.challenge);
  url.searchParams.set("state", attempt.state);
  url.searchParams.set("platform", "web");
  url.searchParams.set("return_to", returnTo);
  return url.toString();
}

export async function exchangeTicket(attempt, callback, fetchImpl = fetch) {
  const response = await fetchImpl(`${ORIGIN}/exchange`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({
      attempt: callback.attempt,
      ticket: callback.code,
      verifier: attempt.verifier,
      appState: attempt.state,
    }),
  });
  if (!response.ok) throw new Error("Google no confirmó el ingreso.");
  const user = await response.json();
  const email = String(user.email || "").trim().toLowerCase();
  if (email !== ACCOUNT) {
    await logout(user.syncToken, fetchImpl);
    throw new Error(`Entró ${email || "otra cuenta"}. Esta sesión tiene que ser ${ACCOUNT}.`);
  }
  if (typeof user.syncToken !== "string" || !user.syncToken.startsWith("cd.")) {
    throw new Error("El ingreso no devolvió una sesión de Coffee Dial.");
  }
  writeSession({ syncToken: user.syncToken, email });
  return email;
}

function listenForCallback(attempt) {
  const page = `<!doctype html>
<meta charset="utf-8">
<title>Coffee Dial</title>
<p>Completando el ingreso…</p>
<script>
if (location.hash.length > 1) {
  fetch("/callback", { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: location.hash.slice(1) })
    .then(() => { document.body.textContent = "Listo. Podés cerrar esta pestaña."; })
    .catch(() => { document.body.textContent = "No se pudo completar el ingreso."; });
}
</script>`;
  return new Promise((resolve, reject) => {
    let settle;
    const callback = new Promise((success, failure) => {
      settle = { success, failure };
    });
    const server = createServer((request, response) => {
      const url = new URL(request.url || "/", "http://127.0.0.1");
      if (request.method === "GET" && url.pathname === "/") {
        response.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
        response.end(page);
        return;
      }
      if (request.method !== "POST" || url.pathname !== "/callback") {
        response.writeHead(404);
        response.end();
        return;
      }
      const chunks = [];
      request.on("data", (chunk) => chunks.push(chunk));
      request.on("end", () => {
        const params = new URLSearchParams(Buffer.concat(chunks).toString("utf8"));
        response.writeHead(204);
        response.end();
        finish(() => {
          if (params.get("state") !== attempt.state) {
            settle.failure(new Error("El ingreso volvió con otro estado."));
            return;
          }
          if (params.get("error")) {
            settle.failure(new Error("El ingreso se canceló."));
            return;
          }
          settle.success({ attempt: params.get("attempt"), code: params.get("code") });
        });
      });
    });
    const timer = setTimeout(() => {
      finish(() => settle.failure(new Error("Pasaron tres minutos sin completar el ingreso.")));
    }, 180_000);
    const finish = (done) => {
      clearTimeout(timer);
      server.close();
      done();
    };
    server.listen(0, "127.0.0.1", () => {
      const { port } = server.address();
      resolve({ url: startUrl(attempt, `http://127.0.0.1:${port}/`), callback });
    });
    server.on("error", (error) => {
      clearTimeout(timer);
      reject(error);
    });
  });
}

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMain) {
  const attempt = createLoginAttempt();
  const pending = await listenForCallback(attempt);
  process.stdout.write(`Abrí esta página e ingresá con ${ACCOUNT}:\n${pending.url}\n`);
  if (process.env.COFFEE_DIAL_OPEN !== "0" && process.platform === "darwin") {
    spawn("open", [pending.url], { stdio: "ignore", detached: true }).unref();
  }
  const email = await exchangeTicket(attempt, await pending.callback);
  process.stdout.write(`Sesión guardada para ${email}.\n`);
}
