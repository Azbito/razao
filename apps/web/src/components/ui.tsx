import Link from "next/link";
import type { ComponentProps, ReactNode } from "react";

const cx = (...c: (string | false | null | undefined)[]) => c.filter(Boolean).join(" ");

const variantes = {
  primario: "bg-emerald-700 text-white hover:bg-emerald-800 disabled:bg-emerald-700/50",
  secundario: "border border-stone-300 bg-white text-stone-800 hover:bg-stone-50 disabled:opacity-50",
  perigo: "border border-red-200 bg-white text-red-700 hover:bg-red-50 disabled:opacity-50",
  fantasma: "text-stone-600 hover:bg-stone-100 hover:text-stone-900",
};

type Variante = keyof typeof variantes;

export function Botao({ variante = "primario", className, ...props }: ComponentProps<"button"> & { variante?: Variante }) {
  return (
    <button
      className={cx(
        "inline-flex items-center justify-center gap-2 rounded-md px-3.5 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-700 disabled:cursor-not-allowed",
        variantes[variante],
        className,
      )}
      {...props}
    />
  );
}

export function LinkBotao({ variante = "primario", className, ...props }: ComponentProps<typeof Link> & { variante?: Variante }) {
  return (
    <Link
      className={cx("inline-flex items-center justify-center gap-2 rounded-md px-3.5 py-2 text-sm font-medium transition-colors", variantes[variante], className)}
      {...props}
    />
  );
}

export function Campo({
  rotulo,
  erro,
  ajuda,
  className,
  children,
}: {
  rotulo: string;
  erro?: string;
  ajuda?: string;
  className?: string;
  children: ReactNode;
}) {
  return (
    <label className={cx("flex flex-col gap-1 text-sm", className)}>
      <span className="font-medium text-stone-700">{rotulo}</span>
      {children}
      {erro ? <span className="text-xs text-red-700">{erro}</span> : ajuda ? <span className="text-xs text-stone-500">{ajuda}</span> : null}
    </label>
  );
}

const estiloEntrada =
  "rounded-md border border-stone-300 bg-white px-3 py-2 text-sm text-stone-900 shadow-xs placeholder:text-stone-400 focus:border-emerald-700 focus:outline-none focus:ring-2 focus:ring-emerald-700/15 aria-invalid:border-red-400";

export function Entrada({ className, ...props }: ComponentProps<"input">) {
  return <input className={cx(estiloEntrada, className)} {...props} />;
}

export function Selecao({ className, ...props }: ComponentProps<"select">) {
  return <select className={cx(estiloEntrada, "pr-8", className)} {...props} />;
}

export function AreaTexto({ className, ...props }: ComponentProps<"textarea">) {
  return <textarea className={cx(estiloEntrada, "min-h-20", className)} {...props} />;
}

export function Cartao({ titulo, acoes, children, className }: { titulo?: ReactNode; acoes?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={cx("rounded-lg border border-stone-200 bg-white", className)}>
      {(titulo || acoes) && (
        <header className="flex items-center justify-between gap-4 border-b border-stone-200 px-5 py-3">
          <h2 className="text-sm font-semibold text-stone-900">{titulo}</h2>
          {acoes}
        </header>
      )}
      <div className="p-5">{children}</div>
    </section>
  );
}

export function Tabela({ children }: { children: ReactNode }) {
  return (
    <div className="overflow-x-auto rounded-lg border border-stone-200 bg-white">
      <table className="w-full text-left text-sm [&_td]:px-4 [&_td]:py-2.5 [&_th]:px-4 [&_th]:py-2.5 [&_th]:text-xs [&_th]:font-medium [&_th]:uppercase [&_th]:tracking-wide [&_th]:text-stone-500 [&_thead]:bg-stone-50 [&_tbody_tr]:border-t [&_tbody_tr]:border-stone-100">
        {children}
      </table>
    </div>
  );
}

const tons = {
  verde: "bg-emerald-50 text-emerald-800 ring-emerald-600/20",
  ambar: "bg-amber-50 text-amber-800 ring-amber-600/20",
  cinza: "bg-stone-100 text-stone-700 ring-stone-500/20",
  azul: "bg-sky-50 text-sky-800 ring-sky-600/20",
  vermelho: "bg-red-50 text-red-800 ring-red-600/20",
};

export function Selo({ tom = "cinza", children }: { tom?: keyof typeof tons; children: ReactNode }) {
  return <span className={cx("inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium ring-1 ring-inset", tons[tom])}>{children}</span>;
}

export function Alerta({ tom = "erro", titulo, children }: { tom?: "erro" | "sucesso" | "info"; titulo?: ReactNode; children?: ReactNode }) {
  const estilo = { erro: "border-red-200 bg-red-50 text-red-900", sucesso: "border-emerald-200 bg-emerald-50 text-emerald-900", info: "border-sky-200 bg-sky-50 text-sky-900" }[tom];
  return (
    <div role={tom === "erro" ? "alert" : "status"} className={cx("rounded-md border px-4 py-3 text-sm", estilo)}>
      {titulo && <p className="font-medium">{titulo}</p>}
      {children && <div className={titulo ? "mt-1" : undefined}>{children}</div>}
    </div>
  );
}

export function Vazio({ children }: { children: ReactNode }) {
  return <p className="rounded-lg border border-dashed border-stone-300 px-6 py-10 text-center text-sm text-stone-500">{children}</p>;
}

export function Titulo({ children, subtitulo, acoes }: { children: ReactNode; subtitulo?: ReactNode; acoes?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-xl font-semibold tracking-tight text-stone-900">{children}</h1>
        {subtitulo && <p className="mt-1 text-sm text-stone-500">{subtitulo}</p>}
      </div>
      {acoes && <div className="flex gap-2">{acoes}</div>}
    </div>
  );
}

export function Carregando({ linhas = 3 }: { linhas?: number }) {
  return (
    <div className="space-y-3" aria-busy="true" aria-label="Carregando">
      {Array.from({ length: linhas }, (_, i) => (
        <div key={i} className="h-10 animate-pulse rounded-md bg-stone-200/70" />
      ))}
    </div>
  );
}

export { cx };
