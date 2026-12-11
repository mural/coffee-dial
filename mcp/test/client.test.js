import assert from "node:assert/strict";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { Client } from "@modelcontextprotocol/sdk/client/index.js";
import { StdioClientTransport } from "@modelcontextprotocol/sdk/client/stdio.js";

const server = new URL("../src/index.js", import.meta.url);

async function withClient(env, run) {
  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [server.pathname],
    env: { PATH: process.env.PATH, HOME: process.env.HOME, ...env },
    stderr: "pipe",
  });
  const client = new Client({ name: "coffee-dial-test", version: "0.0.0" });
  await client.connect(transport);
  try {
    return await run(client);
  } finally {
    await client.close();
  }
}

function jsonResult(result) {
  assert.equal(result.isError, undefined);
  return JSON.parse(result.content[0].text);
}

test("a client lists the three tools and reads a backup through them", async () => {
  const directory = mkdtempSync(join(tmpdir(), "coffee-dial-client-"));
  const backup = join(directory, "backup.json");
  writeFileSync(
    backup,
    JSON.stringify({
      format: "coffee-dial-backup",
      schemaVersion: 20,
      exportedAt: "2026-12-09T15:00:00Z",
      beans: [{ id: "huila", name: "Huila Lavado", roaster: "Sur", origin: "Huila" }],
      shots: [
        {
          id: "shot-1",
          beanId: "huila",
          createdAt: Date.parse("2026-12-08T12:00:00Z"),
          dose: 18,
          output: 36,
          seconds: 28,
          grind: "1.8",
          notes: "Dulce",
          rating: 5,
          tags: ["Desayuno"],
        },
      ],
      recipes: [
        {
          id: "recipe-1",
          name: "Huila de mañana",
          beanName: "Huila Lavado",
          roaster: "Sur",
          dose: 18,
          output: 40,
          grind: "1.8",
        },
      ],
    }),
  );

  await withClient({ COFFEE_DIAL_BACKUP: backup }, async (client) => {
    const listed = await client.listTools();
    assert.deepEqual(
      listed.tools.map((tool) => tool.name).sort(),
      ["get_brew_history", "get_recipe", "list_coffees"],
    );
    for (const tool of listed.tools) assert.equal(tool.annotations.readOnlyHint, true);

    const coffees = jsonResult(await client.callTool({ name: "list_coffees", arguments: {} }));
    assert.equal(coffees.coffees[0].name, "Huila Lavado");
    assert.equal(coffees.coffees[0].shotCount, 1);

    const history = jsonResult(
      await client.callTool({
        name: "get_brew_history",
        arguments: { coffee: "Huila", limit: 5 },
      }),
    );
    assert.equal(history.shots[0].id, "shot-1");
    assert.deepEqual(history.shots[0].tags, ["Desayuno"]);

    const recipes = jsonResult(await client.callTool({ name: "get_recipe", arguments: { query: "mañana" } }));
    assert.equal(recipes.recipes[0].name, "Huila de mañana");
    assert.equal("notes" in recipes.recipes[0], false);
  });
});
