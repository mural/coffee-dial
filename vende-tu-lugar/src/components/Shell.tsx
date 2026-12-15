import Link from "next/link";

export function Shell({ children }: { children: React.ReactNode }) {
  return (
    <div className="shell">
      <header className="top">
        <Link className="brand" href="/">
          <span className="mark">P</span>
          <span>
            <strong>Vende tu lugar</strong>
            <span>El cordón, cuando te vas</span>
          </span>
        </Link>
        <nav className="nav">
          <Link href="/">Buscar</Link>
          <Link href="/publicar">Publicar</Link>
          <Link href="/mis">Mis tratos</Link>
        </nav>
      </header>
      {children}
      <footer className="legal">
        La calle sigue siendo pública. El trato cubre el tiempo de espera y la entrega del lugar cuando quien está estacionado se va.
        Los cobros de esta versión son de prueba, retenidos hasta confirmar la entrega.
      </footer>
    </div>
  );
}
