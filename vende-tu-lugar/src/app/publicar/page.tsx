"use client";

import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";
import { Shell } from "@/components/Shell";

const BARRIOS = [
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
];

export default function PublishPage() {
  const router = useRouter();
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPending(true);
    setError("");
    const form = new FormData(event.currentTarget);
    const response = await fetch("/api/spots", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        neighborhood: form.get("neighborhood"),
        street: form.get("street"),
        numberHint: form.get("numberHint"),
        size: form.get("size"),
        leaveInMinutes: Number(form.get("leaveInMinutes")),
        priceArs: Number(form.get("priceArs")),
        notes: form.get("notes"),
      }),
    });
    const data = await response.json();
    setPending(false);
    if (!response.ok) {
      setError(data.error || "No se pudo publicar.");
      return;
    }
    router.push(`/lugar/${data.spot.id}`);
  }

  return (
    <Shell>
      <section className="panel">
        <h1>Publicar el lugar</h1>
        <p className="note">Avisá dónde estás, cuánto podés esperar y cuánto cobrás por quedarte hasta que lleguen.</p>
        <form onSubmit={onSubmit}>
          <label htmlFor="neighborhood">Barrio</label>
          <select id="neighborhood" name="neighborhood" defaultValue="Palermo">
            {BARRIOS.map((barrio) => (
              <option key={barrio}>{barrio}</option>
            ))}
          </select>
          <label htmlFor="street">Calle</label>
          <input id="street" name="street" required minLength={2} maxLength={80} placeholder="Honduras" />
          <label htmlFor="numberHint">Altura o referencia</label>
          <input id="numberHint" name="numberHint" maxLength={24} placeholder="al 4800, frente al kiosco" />
          <label htmlFor="size">Tamaño que deja tu auto</label>
          <select id="size" name="size" defaultValue="sedan">
            <option value="compact">Auto chico</option>
            <option value="sedan">Auto mediano</option>
            <option value="suv">Camioneta</option>
          </select>
          <label htmlFor="leaveInMinutes">Minutos que podés esperar</label>
          <input id="leaveInMinutes" name="leaveInMinutes" type="number" min={5} max={90} defaultValue={15} required />
          <label htmlFor="priceArs">Precio de la espera</label>
          <input id="priceArs" name="priceArs" type="number" min={500} max={50000} step={100} defaultValue={3500} required />
          <label htmlFor="notes">Nota para quien llega</label>
          <textarea id="notes" name="notes" maxLength={240} rows={3} placeholder="Estoy con balizas, el auto es gris." />
          {error ? <p className="error">{error}</p> : null}
          <div className="actions">
            <button className="btn meter" type="submit" disabled={pending}>
              {pending ? "Publicando…" : "Publicar lugar"}
            </button>
          </div>
        </form>
      </section>
    </Shell>
  );
}
