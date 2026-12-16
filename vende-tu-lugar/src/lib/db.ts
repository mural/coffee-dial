import { cloudflareEnv, type D1DatabaseLike } from "./cloud";

type PGliteLike = {
  exec: (query: string) => Promise<unknown>;
  query: <T>(text: string, params?: unknown[]) => Promise<{ rows: T[] }>;
  transaction: <T>(fn: (tx: PGliteLike) => Promise<T>) => Promise<T>;
  close: () => Promise<void>;
};

const databaseUrl = process.env.DATABASE_URL?.trim() ?? "";
const published = (process.env.CURSOR_APP_ID?.trim() ?? "") !== "";
const cache = globalThis as unknown as {
  dbPool?: { query: (text: string, params: unknown[]) => Promise<{ rows: unknown[] }> };
  dbLocal?: Promise<PGliteLike>;
  dbD1?: Promise<D1DatabaseLike>;
};

export async function sql<T = Record<string, unknown>>(
  text: string,
  params: unknown[] = [],
): Promise<T[]> {
  const d1 = await d1Database();
  if (d1) {
    const query = text.replace(/\$(\d+)/g, "?").replaceAll("now()", "datetime('now')").replaceAll("::text", "");
    const statement = params.length > 0 ? d1.prepare(query).bind(...params) : d1.prepare(query);
    const result = await statement.all<T>();
    return result.results ?? [];
  }
  if (databaseUrl !== "") {
    if (!cache.dbPool) {
      const pg = await import("pg");
      cache.dbPool = new pg.default.Pool({ connectionString: databaseUrl, max: 5 });
    }
    return (await cache.dbPool.query(text, params)).rows as T[];
  }
  const building =
    process.env.npm_lifecycle_event === "build" || process.env.NEXT_PHASE === "phase-production-build";
  if (published && !building) {
    throw new Error("DATABASE_URL is not set: declare the database in cursor-app.json and publish again");
  }
  cache.dbLocal ??= startLocal().catch((error: unknown) => {
    cache.dbLocal = undefined;
    throw error;
  });
  return (await (await cache.dbLocal).query<T>(text, params)).rows;
}

async function d1Database(): Promise<D1DatabaseLike | null> {
  const env = await cloudflareEnv();
  if (!env?.DB) return null;
  cache.dbD1 ??= startD1(env.DB).catch((error: unknown) => {
    cache.dbD1 = undefined;
    throw error;
  });
  return cache.dbD1;
}

async function startD1(db: D1DatabaseLike): Promise<D1DatabaseLike> {
  for (const statement of sqlStatements(D1_SCHEMA)) {
    await db.prepare(statement).run();
  }
  const existing = await db.prepare("select count(*) as n from spots").all<{ n: number }>();
  if ((existing.results?.[0]?.n ?? 0) === 0) {
    for (const statement of sqlStatements(D1_SEED)) {
      await db.prepare(statement).run();
    }
  }
  return db;
}

function sqlStatements(sqlText: string): string[] {
  return sqlText
    .split(";")
    .map((statement) => statement.trim())
    .filter((statement) => statement.length > 0);
}

const D1_SCHEMA = `
create table if not exists spots (
  id text primary key,
  stage text not null,
  seller_sub text not null,
  seller_name text not null,
  neighborhood text not null,
  street text not null,
  number_hint text not null default '',
  size text not null,
  leave_in_minutes integer not null,
  price_ars integer not null,
  notes text not null default '',
  status text not null,
  buyer_sub text,
  buyer_name text,
  handover_code text,
  sample integer not null default 0,
  created_at text not null default (datetime('now')),
  reserved_at text,
  paid_at text,
  arrived_at text,
  completed_at text
);
create table if not exists payments (
  id text primary key,
  stage text not null,
  spot_id text not null,
  buyer_sub text not null,
  amount_ars integer not null,
  status text not null,
  method text not null default 'demo',
  created_at text not null default (datetime('now')),
  updated_at text not null default (datetime('now'))
);
`;

const D1_SEED = `
insert into spots (
  id, stage, seller_sub, seller_name, neighborhood, street, number_hint, size,
  leave_in_minutes, price_ars, notes, status, sample
) values
  ('sample-palermo-prod', 'production', 'sample:lucia', 'Lucía', 'Palermo', 'Honduras', 'al 4800', 'compact', 12, 3500, 'Me voy en un rato. El auto es chico y deja el cordón libre.', 'open', 1),
  ('sample-recoleta-prod', 'production', 'sample:martin', 'Martín', 'Recoleta', 'Junín', 'al 1200', 'sedan', 20, 4200, 'Estoy frente a la plaza. Espero hasta que llegues.', 'open', 1),
  ('sample-crespo-prod', 'production', 'sample:sofia', 'Sofía', 'Villa Crespo', 'Thames', 'al 700', 'suv', 8, 5000, 'Lugar amplio, apto camioneta. Aviso cuando salgo.', 'open', 1),
  ('sample-palermo-preview', 'preview', 'sample:lucia', 'Lucía', 'Palermo', 'Honduras', 'al 4800', 'compact', 12, 3500, 'Me voy en un rato. El auto es chico y deja el cordón libre.', 'open', 1),
  ('sample-recoleta-preview', 'preview', 'sample:martin', 'Martín', 'Recoleta', 'Junín', 'al 1200', 'sedan', 20, 4200, 'Estoy frente a la plaza. Espero hasta que llegues.', 'open', 1),
  ('sample-crespo-preview', 'preview', 'sample:sofia', 'Sofía', 'Villa Crespo', 'Thames', 'al 700', 'suv', 8, 5000, 'Lugar amplio, apto camioneta. Aviso cuando salgo.', 'open', 1);
`;

async function startLocal(): Promise<PGliteLike> {
  const { readdir, readFile } = await import("node:fs/promises");
  const { PGlite } = await import("@electric-sql/pglite");
  const db = new PGlite(process.env.NODE_ENV === "production" ? undefined : ".pglite") as unknown as PGliteLike;
  try {
    await db.exec("create table if not exists schema_migrations (name text primary key)");
    const done = new Set(
      (await db.query<{ name: string }>("select name from schema_migrations")).rows.map((r) => r.name),
    );
    const files = (await readdir("migrations").catch(() => [])).filter((f) => f.endsWith(".sql")).sort();
    for (const file of files.filter((f) => !done.has(f))) {
      const migration = await readFile(`migrations/${file}`, "utf8");
      await db.transaction(async (tx) => {
        await tx.exec(migration);
        await tx.query("insert into schema_migrations (name) values ($1)", [file]);
      });
    }
    return db;
  } catch (error) {
    await db.close().catch(() => undefined);
    throw error;
  }
}
