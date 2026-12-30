"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Shell } from "@/components/Shell";
import { money, statusLabel } from "@/lib/format";

type Spot = {
  id: string;
  street: string;
  neighborhood: string;
  priceArs: number;
  status: string;
  role: string;
  sample: boolean;
};

export default function MinePage() {
  const [name, setName] = useState("");
  const [spots, setSpots] = useState<Spot[] | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    fetch("/api/spots/mine")
      .then(async (response) => {
        const data = await response.json();
        if (!response.ok) throw new Error(data.error || "No se pudieron cargar tus tratos.");
        setName(data.viewer?.name ?? "");
        setSpots(data.spots);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : "No se pudieron cargar tus tratos."));
  }, []);

  return (
    <Shell>
      <section className="hero">
        <h1>Mis tratos</h1>
        <p>{name ? `Hola, ${name}. Acá están los lugares que publicaste y los que reservaste.` : "Tus lugares publicados y reservados."}</p>
      </section>
      {error ? <p className="error">{error}</p> : null}
      {spots && spots.length === 0 ? <p>Todavía no publicaste ni reservaste un lugar.</p> : null}
      {(spots ?? []).map((spot) => (
        <article className="card" key={spot.id}>
          {spot.sample ? <span className="sample">Dato de muestra</span> : null}
          <h2>
            {spot.street}, {spot.neighborhood}
          </h2>
          <p className="meta">
            {spot.role === "seller" ? "Publicaste este lugar" : "Reservaste este lugar"} · {statusLabel(spot.status)}
          </p>
          <div className="row">
            <span className="price">{money(spot.priceArs)}</span>
            <Link className="btn" href={`/lugar/${spot.id}`}>
              Abrir
            </Link>
          </div>
        </article>
      ))}
    </Shell>
  );
}
