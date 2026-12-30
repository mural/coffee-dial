"use client";

import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { money, sizeLabel } from "@/lib/format";

type Spot = {
  id: string;
  sellerName: string;
  neighborhood: string;
  street: string;
  size: string;
  leaveInMinutes: number;
  priceArs: number;
  notes: string;
  sample: boolean;
};

export function SpotBoard() {
  const [spots, setSpots] = useState<Spot[] | null>(null);
  const [error, setError] = useState("");
  const [barrio, setBarrio] = useState("Todos");

  useEffect(() => {
    let alive = true;
    fetch("/api/spots")
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.error || "No se pudieron cargar los lugares.");
        if (alive) setSpots(data.spots);
      })
      .catch((err: unknown) => {
        if (alive) setError(err instanceof Error ? err.message : "No se pudieron cargar los lugares.");
      });
    return () => {
      alive = false;
    };
  }, []);

  const barrios = useMemo(() => {
    const names = new Set((spots ?? []).map((spot) => spot.neighborhood));
    return ["Todos", ...names];
  }, [spots]);

  const visible = (spots ?? []).filter((spot) => barrio === "Todos" || spot.neighborhood === barrio);

  return (
    <>
      <section className="hero">
        <h1>Estás en la calle. Alguien puede pagar por llegar a ese lugar.</h1>
        <p>Publicás cuando te vas. Quien busca estacionar reserva, paga la espera y se encuentran para el cambio.</p>
      </section>
      <div className="filters">
        {barrios.map((name) => (
          <button
            key={name}
            className="chip"
            type="button"
            aria-pressed={barrio === name}
            onClick={() => setBarrio(name)}
          >
            {name}
          </button>
        ))}
      </div>
      {error ? <p className="error">{error}</p> : null}
      {spots === null && !error ? <p>Buscando lugares en la calle…</p> : null}
      {spots && visible.length === 0 ? <p>Ahora no hay lugares publicados en este barrio.</p> : null}
      {visible.map((spot) => (
        <article className="card" key={spot.id}>
          {spot.sample ? <span className="sample">Dato de muestra</span> : null}
          <div className="row">
            <div>
              <h2>
                {spot.street}, {spot.neighborhood}
              </h2>
              <p className="meta">
                {spot.sellerName} se va en {spot.leaveInMinutes} min · {sizeLabel(spot.size)}
              </p>
            </div>
            <div className="price">{money(spot.priceArs)}</div>
          </div>
          {spot.notes ? <p className="note">{spot.notes}</p> : null}
          <div className="actions">
            <Link className="btn" href={`/lugar/${spot.id}`}>
              Ver y reservar
            </Link>
          </div>
        </article>
      ))}
    </>
  );
}
