import assert from "node:assert/strict";
import { mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import test from "node:test";
import { createServer } from "../src/server.js";

test("the server exposes the three read-only tools and reads the export path", async () => {
  const directory = mkdtempSync(join(tmpdir(), "coffee-dial-mcp-"));
  const path = join(directory, "backup.json");
  writeFileSync(
    path,
    JSON.stringify({
      format: "coffee-dial-backup",
      schemaVersion: 20,
      exportedAt: "2026-12-09T15:00:00Z",
      beans: [{ id: "huila", name: "Huila", roaster: "Sur", origin: "Huila" }],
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
    }),
  );
  process.env.COFFEE_DIAL_BACKUP = path;
  const server = createServer();
  const tools = server._registeredTools;
  assert.deepEqual(Object.keys(tools).sort(), ["get_brew_history", "get_recipe", "list_coffees"]);
  for (const tool of Object.values(tools)) {
    assert.equal(tool.annotations.readOnlyHint, true);
  }
  const result = await tools.get_brew_history.handler({ coffee: "Huila", limit: 5 });
  const body = JSON.parse(result.content[0].text);
  assert.equal(body.shots[0].id, "shot-1");
  assert.equal(body.exportedAt, "2026-12-09T15:00:00Z");
});
