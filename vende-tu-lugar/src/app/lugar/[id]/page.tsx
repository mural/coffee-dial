"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { Shell } from "@/components/Shell";
import { money, sizeLabel, statusLabel } from "@/lib/format";

type Spot = {
  id: string;
  sellerName: string;
  neighborhood: string;
  street: string;
  numberHint: string | null;
  size: string;
  leaveInMinutes: number;
  priceArs: number;
  notes: string;
  status: string;
  sample: boolean;
  buyerName: string | null;
  handoverCode: string | null;
  role: "seller" | "buyer" | "visitor";
  paymentStatus: string | null;
};

export default function SpotPage() {
  const params = useParams<{ id: string }>();
  const [spot, setSpot] = useState<Spot | null>(null);
  const [error, setError] = useState("");
  const [pending, setPending] = useState("");

  async function load() {
    const response = await fetch(`/api/spots/${params.id}`);
    const data = await response.json();
    if (!response.ok) {
      setError(data.error || "No se pudo abrir el lugar.");
      return;
    }
    setSpot(data.spot);
  }

  useEffect(() => {
    load().catch(() => setError("No se pudo abrir el lugar."));
    // The id is the only input for the first load.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [params.id]);

  async function act(action: string) {
    setPending(action);
    setError("");
    const response = await fetch(`/api/spots/${params.id}/action`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ action }),
    });
    const data = await response.json();
    setPending("");
    if (!response.ok) {
      setError(data.error || "No se pudo actualizar el trato.");
      return;
    }
    setSpot(data.spot);
  }

  return (
    <Shell>
      {error && !spot ? <p className="error">{error}</p> : null}
      {!spot && !error ? <p>Abriendo el lugar…</p> : null}
      {spot ? (
        <section className="panel">
          {spot.sample ? <span className="sample">Dato de muestra</span> : null}
          <h1>
            {spot.street}
            {spot.numberHint ? `, ${spot.numberHint}` : ""}
          </h1>
          <p className="meta">
            {spot.neighborhood} · {spot.sellerName} · {sizeLabel(spot.size)} · se va en {spot.leaveInMinutes} min
          </p>
          <p className="price">{money(spot.priceArs)}</p>
          <p>{statusLabel(spot.status)}</p>
          {spot.role === "seller" ? <p className="ok">Publicaste este lugar.</p> : null}
          {spot.role === "buyer" ? <p className="ok">Reservaste este lugar.</p> : null}
          {spot.notes ? <p className="note">{spot.notes}</p> : null}
          {spot.role === "visitor" && spot.status === "open" ? (
            <p className="note">La altura exacta aparece cuando reservás.</p>
          ) : null}
          {spot.handoverCode && spot.role !== "visitor" ? (
            <div>
              <p className="note">Código para reconocerse en la calle</p>
              <p className="code">{spot.handoverCode}</p>
            </div>
          ) : null}
          {spot.buyerName ? <p>Reserva de {spot.buyerName}.</p> : null}
          {spot.paymentStatus === "held" ? <p className="ok">Pago de prueba retenido hasta la entrega.</p> : null}
          {spot.paymentStatus === "released" ? <p className="ok">Pago de prueba liberado a quien esperó.</p> : null}
          {spot.paymentStatus === "refunded" ? <p>El pago de prueba volvió a quien reservó.</p> : null}
          {spot.status === "paid" || spot.status === "arrived" ? (
            <p className="note">
              {spot.role === "seller"
                ? "Quedate en el lugar. Cuando lleguen, confirmá la entrega."
                : "Andá al lugar. Cuando estés, avisá la llegada."}
            </p>
          ) : null}
          {error ? <p className="error">{error}</p> : null}
          <div className="actions">
            {spot.role === "visitor" && spot.status === "open" ? (
              <button className="btn meter" type="button" disabled={pending !== ""} onClick={() => act("reserve")}>
                {pending === "reserve" ? "Reservando…" : "Reservar este lugar"}
              </button>
            ) : null}
            {spot.role === "buyer" && spot.status === "reserved" ? (
              <button className="btn meter" type="button" disabled={pending !== ""} onClick={() => act("pay")}>
                {pending === "pay" ? "Pagando…" : `Pagar ${money(spot.priceArs)} de prueba`}
              </button>
            ) : null}
            {spot.role === "buyer" && spot.status === "paid" ? (
              <button className="btn" type="button" disabled={pending !== ""} onClick={() => act("arrive")}>
                {pending === "arrive" ? "Avisando…" : "Ya llegué"}
              </button>
            ) : null}
            {spot.role === "seller" && spot.status === "arrived" ? (
              <button className="btn meter" type="button" disabled={pending !== ""} onClick={() => act("complete")}>
                {pending === "complete" ? "Cerrando…" : "Entregué el lugar"}
              </button>
            ) : null}
            {spot.sample && spot.role === "buyer" && (spot.status === "paid" || spot.status === "arrived") ? (
              <button className="btn" type="button" disabled={pending !== ""} onClick={() => act("complete")}>
                {pending === "complete" ? "Cerrando…" : "La persona de muestra entrega el lugar"}
              </button>
            ) : null}
            {(spot.role === "seller" || spot.role === "buyer") &&
            (spot.status === "open" || spot.status === "reserved" || spot.status === "paid") ? (
              <button className="btn secondary" type="button" disabled={pending !== ""} onClick={() => act("cancel")}>
                {pending === "cancel" ? "Cancelando…" : spot.role === "seller" && spot.status === "open" ? "Cerrar aviso" : "Cancelar trato"}
              </button>
            ) : null}
            <Link className="btn secondary" href="/mis">
              Mis tratos
            </Link>
          </div>
        </section>
      ) : null}
    </Shell>
  );
}
