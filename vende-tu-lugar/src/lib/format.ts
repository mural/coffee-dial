export function money(amount: number): string {
  return new Intl.NumberFormat("es-AR", {
    style: "currency",
    currency: "ARS",
    maximumFractionDigits: 0,
  }).format(amount);
}

export function sizeLabel(size: string): string {
  if (size === "compact") return "Auto chico";
  if (size === "suv") return "Camioneta";
  return "Auto mediano";
}

export function statusLabel(status: string): string {
  if (status === "open") return "Libre para reservar";
  if (status === "reserved") return "Reservado, falta pagar";
  if (status === "paid") return "Pagado, esperando llegada";
  if (status === "arrived") return "Llegaron, falta entregar";
  if (status === "completed") return "Lugar entregado";
  if (status === "cancelled") return "Aviso cerrado";
  return status;
}
