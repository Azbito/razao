import Link from "next/link";
import type { ComponentProps, ReactNode } from "react";

export const cx = (...classes: (string | false | null | undefined)[]) => classes.filter(Boolean).join(" ");

const buttonVariants = {
  primary: "bg-accent text-on-accent enabled:hover:bg-accent-strong [a&]:hover:bg-accent-strong",
  secondary: "border border-line-strong text-ink enabled:hover:bg-raised [a&]:hover:bg-raised",
  danger: "border border-danger/50 text-danger enabled:hover:bg-danger-soft",
  ghost: "text-muted enabled:hover:bg-raised enabled:hover:text-ink [a&]:hover:bg-raised [a&]:hover:text-ink",
};

type ButtonVariant = keyof typeof buttonVariants;

const buttonShape =
  "inline-flex items-center justify-center gap-2 rounded-full px-4 py-2 text-sm font-semibold whitespace-nowrap transition-colors duration-200 disabled:cursor-not-allowed disabled:opacity-50";

export function Button({ variant = "primary", className, ...props }: ComponentProps<"button"> & { variant?: ButtonVariant }) {
  return <button className={cx(buttonShape, buttonVariants[variant], className)} {...props} />;
}

export function LinkButton({ variant = "primary", className, ...props }: ComponentProps<typeof Link> & { variant?: ButtonVariant }) {
  return <Link className={cx(buttonShape, buttonVariants[variant], className)} {...props} />;
}

/** Download de arquivo: navegação comum, porque o Link do Next tentaria abrir a resposta como tela. */
export function DownloadLink({ className, ...props }: ComponentProps<"a">) {
  return <a className={cx("text-sm font-medium text-link underline-offset-4 hover:underline", className)} {...props} />;
}

export function BackLink({ className, children, ...props }: ComponentProps<typeof Link>) {
  return (
    <Link className={cx("inline-block text-xs text-muted hover:text-ink", className)} {...props}>
      ← {children}
    </Link>
  );
}

export function Field({
  label,
  error,
  hint,
  className,
  children,
  htmlFor,
}: {
  /** Quando o controle não é o primeiro elemento clicável dentro do rótulo. */
  htmlFor?: string;
  label: string;
  error?: string;
  hint?: ReactNode;
  className?: string;
  children: ReactNode;
}) {
  return (
    <label htmlFor={htmlFor} className={cx("group/field flex min-w-0 flex-col gap-1 text-sm", className)} data-invalid={error ? true : undefined}>
      <span className="font-medium text-ink">{label}</span>
      {children}
      {error ? <span className="text-xs text-danger">{error}</span> : hint ? <span className="text-xs text-muted">{hint}</span> : null}
    </label>
  );
}

export const inputStyle =
  "w-full min-w-0 rounded-field border border-line-strong bg-field px-3 py-2 text-sm text-ink placeholder:text-faint focus:border-focus focus:outline-none focus:ring-2 focus:ring-focus/25 disabled:cursor-not-allowed disabled:opacity-60 group-data-invalid/field:border-danger";

export function Input({ className, ...props }: ComponentProps<"input">) {
  return <input className={cx(inputStyle, className)} {...props} />;
}

export function FileInput({ className, ...props }: Omit<ComponentProps<"input">, "type">) {
  return (
    <input
      type="file"
      className={cx(
        inputStyle,
        "py-1.5 file:mr-3 file:cursor-pointer file:rounded-full file:border-0 file:bg-raised file:px-3 file:py-1 file:text-xs file:font-semibold file:text-ink hover:file:bg-raised-strong",
        className,
      )}
      {...props}
    />
  );
}

export function TextArea({ className, ...props }: ComponentProps<"textarea">) {
  return <textarea className={cx(inputStyle, "min-h-20", className)} {...props} />;
}

export function Checkbox({ label, hint, className, ...props }: Omit<ComponentProps<"input">, "type"> & { label: ReactNode; hint?: ReactNode }) {
  return (
    <label className={cx("flex items-start gap-2 text-sm", className)}>
      <input type="checkbox" className="mt-0.5 size-4 shrink-0 accent-link" {...props} />
      <span>
        {label}
        {hint && <span className="block text-xs text-muted">{hint}</span>}
      </span>
    </label>
  );
}

export function Card({ title, actions, children, className }: { title?: ReactNode; actions?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={cx("rounded-card border border-line bg-surface", className)}>
      {(title || actions) && (
        <header className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 border-b border-line px-5 py-3">
          <h2 className="text-sm font-semibold text-ink">{title}</h2>
          {actions}
        </header>
      )}
      <div className="p-5">{children}</div>
    </section>
  );
}

const tableStyle =
  "w-full text-left text-sm [&_td]:px-4 [&_td]:py-2.5 [&_th]:px-4 [&_th]:py-2.5 [&_th]:text-xs [&_th]:font-medium [&_th]:text-muted [&_thead]:bg-well [&_tbody_tr]:border-t [&_tbody_tr]:border-line";

/** `flush`: dentro de um cartão, sem a moldura própria. */
export function Table({ children, flush }: { children: ReactNode; flush?: boolean }) {
  return (
    // tabIndex: no celular a tabela rola para o lado, e quem usa teclado também precisa rolar.
    // relative: segura os títulos escondidos aqui dentro; sem isso eles alargam a página inteira.
    <div
      tabIndex={0}
      className={cx(
        "relative overflow-x-auto",
        flush ? "-mx-5 border-y border-line first:-mt-5 first:border-t-0" : "rounded-card border border-line bg-surface",
      )}
    >
      <table className={tableStyle}>{children}</table>
    </div>
  );
}

/** Coluna sem título à vista (ações, seleção): o leitor de tela ainda anuncia. */
export function HiddenHeader({ children }: { children: ReactNode }) {
  return (
    <th scope="col">
      <span className="sr-only">{children}</span>
    </th>
  );
}

const badgeTones = {
  positive: "bg-positive-soft text-positive",
  warning: "bg-warning-soft text-warning",
  neutral: "bg-raised text-muted",
  info: "bg-info-soft text-info",
  danger: "bg-danger-soft text-danger",
};

export type BadgeTone = keyof typeof badgeTones;

export function Badge({ tone = "neutral", children }: { tone?: BadgeTone; children: ReactNode }) {
  return <span className={cx("inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium whitespace-nowrap", badgeTones[tone])}>{children}</span>;
}

const alertTones = {
  danger: "bg-danger-soft text-danger",
  positive: "bg-positive-soft text-positive",
  warning: "bg-warning-soft text-warning",
  info: "bg-info-soft text-info",
};

export function Alert({ tone = "danger", title, children }: { tone?: keyof typeof alertTones; title?: ReactNode; children?: ReactNode }) {
  return (
    <div role={tone === "danger" ? "alert" : "status"} className={cx("rounded-notice px-4 py-3 text-sm", alertTones[tone])}>
      {title && <p className="font-medium">{title}</p>}
      {children && <div className={title ? "mt-1 max-w-[75ch]" : "max-w-[75ch]"}>{children}</div>}
    </div>
  );
}

export function EmptyState({ children, action }: { children: ReactNode; action?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-4 rounded-card border border-dashed border-line-strong px-6 py-10 text-center text-sm text-muted">
      <p className="max-w-[60ch]">{children}</p>
      {action}
    </div>
  );
}

export function PageTitle({ children, subtitle, actions }: { children: ReactNode; subtitle?: ReactNode; actions?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl tracking-[-0.025em] text-ink">{children}</h1>
        {subtitle && <p className="mt-1 max-w-[75ch] text-sm text-muted">{subtitle}</p>}
      </div>
      {actions && <div className="flex gap-2">{actions}</div>}
    </div>
  );
}

/** Título de uma tela que já está dentro da empresa: o h1 é o nome dela. */
export function SectionTitle({ children, subtitle }: { children: ReactNode; subtitle?: ReactNode }) {
  return (
    <div>
      <h2 className="text-base font-semibold">{children}</h2>
      {subtitle && <p className="mt-1 max-w-[75ch] text-sm text-muted">{subtitle}</p>}
    </div>
  );
}

export function Loading({ rows = 3 }: { rows?: number }) {
  return (
    <div className="space-y-3" role="status" aria-label="Carregando">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="h-10 animate-pulse rounded-field bg-raised motion-reduce:animate-none" />
      ))}
    </div>
  );
}

/** Rótulo e valor em colunas, para o topo das telas de detalhe. */
export function Facts({ children }: { children: ReactNode }) {
  return <dl className="grid gap-x-8 gap-y-4 text-sm sm:grid-cols-2 lg:grid-cols-4">{children}</dl>;
}

export function Fact({ label, wide, children }: { label: string; wide?: boolean; children: ReactNode }) {
  return (
    <div className={wide ? "sm:col-span-2" : undefined}>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className="tabular mt-0.5 break-words text-ink">{children}</dd>
    </div>
  );
}

/** Rótulo à esquerda e valor à direita. `strong` é o resultado da conta. */
export function AmountRow({ label, strong, tone, children }: { label: ReactNode; strong?: boolean; tone?: "positive"; children: ReactNode }) {
  return (
    <div
      className={cx(
        "flex items-baseline justify-between gap-4",
        strong && "border-t border-line pt-2 font-semibold",
        tone === "positive" && "text-positive",
      )}
    >
      <dt className={strong || tone ? undefined : "text-muted"}>{label}</dt>
      <dd className="tabular text-right">{children}</dd>
    </div>
  );
}
