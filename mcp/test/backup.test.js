import assert from "node:assert/strict";
import test from "node:test";
import { brewHistory, findRecipes, listCoffees, parseBackup } from "../src/backup.js";

const exported = {
  format: "coffee-dial-backup",
  schemaVersion: 20,
  exportedAt: "2026-12-09T15:00:00Z",
  beans: [
    {
      id: "huila",
      name: "Huila Lavado",
      roaster: "Sur",
      origin: "Huila",
      process: "Lavado",
      roastDate: 1764547200000,
      photo: { id: "photo-1", jpeg: "SECRET-JPEG" },
    },
    {
      id: "sidra",
      name: "Sidra",
      roaster: "Norte",
      archived: true,
    },
  ],
  shots: [
    shot("old", "huila", Date.parse("2026-12-01T12:00:00Z"), 2, ["Desayuno"]),
    shot("mid", "huila", Date.parse("2026-12-05T12:00:00Z"), 4, ["Andrea"]),
    shot("new", "huila", Date.parse("2026-12-08T12:00:00Z"), 5, ["Andrea", "Desayuno"]),
    shot("other", "sidra", Date.parse("2026-12-09T12:00:00Z"), 3, []),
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
      temperature: 93,
      style: "Espresso",
    },
  ],
};

function shot(id, beanId, createdAt, rating, tags) {
  return {
    id,
    beanId,
    createdAt,
    dose: 18,
    output: 36,
    seconds: 28,
    grind: "1.8",
    temperature: 93,
    notes: "Dulce",
    rating,
    tags,
    taste: { impression: "BALANCED", body: 3, acidity: 4, bitterness: 2 },
  };
}

function diary() {
  return parseBackup(JSON.stringify(exported));
}

test("lists active coffees without photos and counts their shots", () => {
  const result = listCoffees(diary());
  assert.equal(result.exportedAt, "2026-12-09T15:00:00Z");
  assert.equal(result.coffees.length, 1);
  assert.equal(result.coffees[0].name, "Huila Lavado");
  assert.equal(result.coffees[0].shotCount, 3);
  assert.equal(result.coffees[0].lastShotAt, "2026-12-08T12:00:00.000Z");
  assert.equal(JSON.stringify(result).includes("SECRET-JPEG"), false);
});

test("includes an archived coffee only when asked", () => {
  const result = listCoffees(diary(), { includeArchived: true });
  assert.deepEqual(
    result.coffees.map((coffee) => coffee.id),
    ["sidra", "huila"],
  );
});

test("returns the newest Huila shots and labels every match", () => {
  const result = brewHistory(diary(), { coffee: "huila", limit: 2 });
  assert.deepEqual(
    result.shots.map((item) => item.id),
    ["new", "mid"],
  );
  assert.equal(result.matchedCoffees.length, 1);
  assert.equal(result.shots[0].ratio, 2);
  assert.deepEqual(result.shots[0].tags, ["Andrea", "Desayuno"]);
  assert.equal(result.shots[0].coffee.origin, "Huila");
});

test("filters history by UTC day and ignores an unrelated coffee", () => {
  const result = brewHistory(diary(), { coffee: "Huila", since: "2026-12-05", until: "2026-12-05" });
  assert.deepEqual(
    result.shots.map((item) => item.id),
    ["mid"],
  );
});

test("matches a recipe by coffee name and omits shot evaluation", () => {
  const result = findRecipes(diary(), { query: "huila" });
  assert.equal(result.recipes.length, 1);
  assert.equal(result.recipes[0].name, "Huila de mañana");
  assert.equal(result.recipes[0].ratio, 2.22);
  assert.equal("rating" in result.recipes[0], false);
  assert.equal("seconds" in result.recipes[0], false);
});

test("converts a pre-v14 taste score onto the 1–5 scale", () => {
  const old = parseBackup(
    JSON.stringify({
      format: "coffee-dial-backup",
      schemaVersion: 8,
      exportedAt: "2026-10-02T12:00:00Z",
      beans: [{ id: "bean-1", name: "Café", roaster: "Test" }],
      shots: [
        {
          ...shot("shot-1", "bean-1", 1790942400000, 4, []),
          taste: { body: 8, acidity: 0, bitterness: null },
        },
      ],
    }),
  );
  const taste = brewHistory(old, { coffee: "Café", limit: 1 }).shots[0].taste;
  assert.deepEqual(taste, { impression: null, body: 4, acidity: 1, bitterness: null });
});

test("rejects a file that is not an export or uses a newer schema", () => {
  assert.throws(() => parseBackup("{}"), /coffee-dial-backup/);
  assert.throws(
    () =>
      parseBackup(
        JSON.stringify({
          format: "coffee-dial-backup",
          schemaVersion: 21,
          exportedAt: "2026-12-09T15:00:00Z",
          beans: [],
          shots: [],
        }),
      ),
    /1 a 20/,
  );
});
