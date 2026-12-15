import { randomInt, randomUUID } from "node:crypto";
import { sql } from "./db";
import type { Viewer } from "./viewer";

export const NEIGHBORHOODS = [
  "Palermo",
  "Recoleta",
  "Villa Crespo",
  "San Telmo",
  "Belgrano",
  "Caballito",
  "Almagro",
  "Colegiales",
  "Núñez",
  "Microcentro",
  "Otro",
] as const;

export const SIZES = ["compact", "sedan", "suv"] as const;
export type SpotSize = (typeof SIZES)[number];

export type SpotRow = {
  id: string;
  stage: string;
  seller_sub: string;
  seller_name: string;
  neighborhood: string;
  street: string;
  number_hint: string;
  size: SpotSize;
  leave_in_minutes: number;
  price_ars: number;
  notes: string;
  status: string;
  buyer_sub: string | null;
  buyer_name: string | null;
  handover_code: string | null;
  sample: boolean;
  created_at: string;
  reserved_at: string | null;
  paid_at: string | null;
  arrived_at: string | null;
  completed_at: string | null;
};

export type SpotView = {
  id: string;
  sellerName: string;
  neighborhood: string;
  street: string;
  numberHint: string | null;
  size: SpotSize;
  leaveInMinutes: number;
  priceArs: number;
  notes: string;
  status: string;
  sample: boolean;
  buyerName: string | null;
  handoverCode: string | null;
  role: "seller" | "buyer" | "visitor";
  paymentStatus: string | null;
  createdAt: string;
};

function clean(value: unknown, max: number): string {
  if (typeof value !== "string") return "";
  return value.replace(/\s+/g, " ").trim().slice(0, max);
}

export function parsePublish(body: unknown): { ok: true; data: PublishInput } | { ok: false; error: string } {
  if (!body || typeof body !== "object") return { ok: false, error: "Faltan los datos del lugar." };
  const input = body as Record<string, unknown>;
  const neighborhood = clean(input.neighborhood, 40);
  const street = clean(input.street, 80);
  const numberHint = clean(input.numberHint, 24);
  const notes = clean(input.notes, 240);
  const size = clean(input.size, 16);
  const leaveInMinutes = Number(input.leaveInMinutes);
  const priceArs = Number(input.priceArs);
  if (!NEIGHBORHOODS.includes(neighborhood as (typeof NEIGHBORHOODS)[number])) {
    return { ok: false, error: "Elegí un barrio de la lista." };
  }
  if (street.length < 2) return { ok: false, error: "Escribí la calle donde estás." };
  if (!SIZES.includes(size as SpotSize)) return { ok: false, error: "Elegí el tamaño del auto." };
  if (!Number.isInteger(leaveInMinutes) || leaveInMinutes < 5 || leaveInMinutes > 90) {
    return { ok: false, error: "El tiempo de espera va de 5 a 90 minutos." };
  }
  if (!Number.isInteger(priceArs) || priceArs < 500 || priceArs > 50000) {
    return { ok: false, error: "El precio va de $500 a $50.000." };
  }
  return {
    ok: true,
    data: { neighborhood, street, numberHint, notes, size: size as SpotSize, leaveInMinutes, priceArs },
  };
}

export type PublishInput = {
  neighborhood: string;
  street: string;
  numberHint: string;
  notes: string;
  size: SpotSize;
  leaveInMinutes: number;
  priceArs: number;
};

function roleFor(row: SpotRow, viewer: Viewer): SpotView["role"] {
  if (row.seller_sub === viewer.sub) return "seller";
  if (row.buyer_sub === viewer.sub) return "buyer";
  return "visitor";
}

export function toView(row: SpotRow, viewer: Viewer, paymentStatus: string | null): SpotView {
  const role = roleFor(row, viewer);
  const reveal = role !== "visitor" || row.status !== "open";
  return {
    id: row.id,
    sellerName: row.seller_name,
    neighborhood: row.neighborhood,
    street: reveal || role === "visitor" ? row.street : row.street,
    numberHint: role === "visitor" && row.status === "open" ? null : row.number_hint || null,
    size: row.size,
    leaveInMinutes: row.leave_in_minutes,
    priceArs: row.price_ars,
    notes: row.notes,
    status: row.status,
    sample: row.sample,
    buyerName: role === "visitor" ? null : row.buyer_name,
    handoverCode: role === "visitor" ? null : row.handover_code,
    role,
    paymentStatus,
    createdAt: row.created_at,
  };
}

async function paymentFor(spotId: string, stage: string): Promise<string | null> {
  const rows = await sql<{ status: string }>(
    "select status from payments where spot_id = $1 and stage = $2 order by created_at desc limit 1",
    [spotId, stage],
  );
  return rows[0]?.status ?? null;
}

export async function listOpen(viewer: Viewer): Promise<SpotView[]> {
  const rows = await sql<SpotRow>(
    `select * from spots
     where stage = $1 and status = 'open'
     order by leave_in_minutes asc, created_at desc
     limit 40`,
    [viewer.stage],
  );
  return rows.map((row) => toView(row, viewer, null));
}

export async function listMine(viewer: Viewer): Promise<SpotView[]> {
  const rows = await sql<SpotRow>(
    `select * from spots
     where stage = $1 and (seller_sub = $2 or buyer_sub = $2)
     order by created_at desc
     limit 40`,
    [viewer.stage, viewer.sub],
  );
  const views: SpotView[] = [];
  for (const row of rows) {
    views.push(toView(row, viewer, await paymentFor(row.id, viewer.stage)));
  }
  return views;
}

export async function getSpot(id: string, viewer: Viewer): Promise<SpotView | null> {
  const rows = await sql<SpotRow>("select * from spots where id = $1 and stage = $2", [id, viewer.stage]);
  const row = rows[0];
  if (!row) return null;
  return toView(row, viewer, await paymentFor(row.id, viewer.stage));
}

async function load(id: string, stage: string): Promise<SpotRow | null> {
  const rows = await sql<SpotRow>("select * from spots where id = $1 and stage = $2", [id, stage]);
  return rows[0] ?? null;
}

export async function publishSpot(viewer: Viewer, input: PublishInput): Promise<SpotView | string> {
  const open = await sql<{ n: string }>(
    `select count(*)::text as n from spots
     where stage = $1 and seller_sub = $2 and status in ('open', 'reserved', 'paid', 'arrived')`,
    [viewer.stage, viewer.sub],
  );
  if (Number(open[0]?.n ?? 0) >= 1) {
    return "Ya tenés un lugar publicado. Cerralo o esperá a que se entregue.";
  }
  const id = randomUUID();
  await sql(
    `insert into spots (
      id, stage, seller_sub, seller_name, neighborhood, street, number_hint, size,
      leave_in_minutes, price_ars, notes, status, sample
    ) values ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,'open', false)`,
    [
      id,
      viewer.stage,
      viewer.sub,
      viewer.name,
      input.neighborhood,
      input.street,
      input.numberHint,
      input.size,
      input.leaveInMinutes,
      input.priceArs,
      input.notes,
    ],
  );
  const created = await getSpot(id, viewer);
  return created ?? "No se pudo publicar el lugar.";
}

export async function reserveSpot(id: string, viewer: Viewer): Promise<SpotView | string> {
  const row = await load(id, viewer.stage);
  if (!row) return "Ese lugar ya no está.";
  if (row.seller_sub === viewer.sub) return "No podés reservar tu propio lugar.";
  if (row.status !== "open") return "Alguien ya tomó este lugar.";
  const code = String(randomInt(1000, 10000));
  const updated = await sql<SpotRow>(
    `update spots
     set status = 'reserved', buyer_sub = $3, buyer_name = $4, handover_code = $5, reserved_at = now()
     where id = $1 and stage = $2 and status = 'open'
     returning *`,
    [id, viewer.stage, viewer.sub, viewer.name, code],
  );
  if (!updated[0]) return "Alguien ya tomó este lugar.";
  return toView(updated[0], viewer, null);
}

export async function paySpot(id: string, viewer: Viewer): Promise<SpotView | string> {
  const row = await load(id, viewer.stage);
  if (!row) return "Ese lugar ya no está.";
  if (row.buyer_sub !== viewer.sub) return "Solo quien reservó puede pagar.";
  if (row.status !== "reserved") return "Este lugar no está esperando el pago.";
  const paymentId = randomUUID();
  await sql(
    `insert into payments (id, stage, spot_id, buyer_sub, amount_ars, status, method)
     values ($1,$2,$3,$4,$5,'held','demo')`,
    [paymentId, viewer.stage, id, viewer.sub, row.price_ars],
  );
  const updated = await sql<SpotRow>(
    `update spots set status = 'paid', paid_at = now()
     where id = $1 and stage = $2 and status = 'reserved' and buyer_sub = $3
     returning *`,
    [id, viewer.stage, viewer.sub],
  );
  if (!updated[0]) return "No se pudo registrar el pago.";
  return toView(updated[0], viewer, "held");
}

export async function arriveSpot(id: string, viewer: Viewer): Promise<SpotView | string> {
  const row = await load(id, viewer.stage);
  if (!row) return "Ese lugar ya no está.";
  if (row.buyer_sub !== viewer.sub) return "Solo quien reservó puede avisar que llegó.";
  if (row.status !== "paid") return "Primero hay que pagar la espera.";
  const updated = await sql<SpotRow>(
    `update spots set status = 'arrived', arrived_at = now()
     where id = $1 and stage = $2 and status = 'paid' and buyer_sub = $3
     returning *`,
    [id, viewer.stage, viewer.sub],
  );
  if (!updated[0]) return "No se pudo avisar la llegada.";
  return toView(updated[0], viewer, "held");
}

export async function completeSpot(id: string, viewer: Viewer): Promise<SpotView | string> {
  const row = await load(id, viewer.stage);
  if (!row) return "Ese lugar ya no está.";
  const seller = row.seller_sub === viewer.sub;
  const sampleBuyer = row.sample && row.buyer_sub === viewer.sub;
  if (!seller && !sampleBuyer) return "Solo quien está en el lugar confirma la entrega.";
  if (row.status !== "arrived" && !(row.sample && row.status === "paid" && sampleBuyer)) {
    return "La entrega se confirma cuando quien reservó ya llegó.";
  }
  const updated = await sql<SpotRow>(
    `update spots set status = 'completed', completed_at = now()
     where id = $1 and stage = $2 and status in ('arrived', 'paid')
     returning *`,
    [id, viewer.stage],
  );
  if (!updated[0]) return "No se pudo cerrar la entrega.";
  await sql(
    `update payments set status = 'released', updated_at = now()
     where spot_id = $1 and stage = $2 and status = 'held'`,
    [id, viewer.stage],
  );
  return toView(updated[0], viewer, "released");
}

export async function cancelSpot(id: string, viewer: Viewer): Promise<SpotView | string> {
  const row = await load(id, viewer.stage);
  if (!row) return "Ese lugar ya no está.";
  const seller = row.seller_sub === viewer.sub;
  const buyer = row.buyer_sub === viewer.sub;
  if (!seller && !buyer) return "Solo las dos partes pueden cancelar.";
  if (row.status === "completed" || row.status === "cancelled") return "Este trato ya está cerrado.";
  if (row.status === "arrived") return "Cuando ya llegaron, la entrega se confirma o se habla en el lugar.";
  const updated = await sql<SpotRow>(
    `update spots
     set status = case when status = 'open' then 'cancelled' else 'open' end,
         buyer_sub = case when status = 'open' then buyer_sub else null end,
         buyer_name = case when status = 'open' then buyer_name else null end,
         handover_code = case when status = 'open' then handover_code else null end,
         reserved_at = case when status = 'open' then reserved_at else null end,
         paid_at = case when status = 'open' then paid_at else null end
     where id = $1 and stage = $2 and status in ('open', 'reserved', 'paid')
     returning *`,
    [id, viewer.stage],
  );
  if (!updated[0]) return "No se pudo cancelar.";
  if (row.status === "paid" || row.status === "reserved") {
    await sql(
      `update payments set status = 'refunded', updated_at = now()
       where spot_id = $1 and stage = $2 and status = 'held'`,
      [id, viewer.stage],
    );
  }
  const payment = updated[0].status === "open" ? null : await paymentFor(id, viewer.stage);
  return toView(updated[0], viewer, payment);
}
