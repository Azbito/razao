/**
 * Razonete: o "T" da conta contábil (débito à esquerda, crédito à direita), símbolo do livro-razão.
 */
export function BrandMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 40 40" className={className} aria-hidden="true">
      <circle cx="20" cy="20" r="20" fill="var(--color-accent)" />
      <path d="M10.5 14h19" stroke="var(--color-on-accent)" strokeWidth="2.6" strokeLinecap="round" />
      <path d="M20 14v14" stroke="var(--color-on-accent)" strokeWidth="2.6" strokeLinecap="round" />
      <path d="M13 19.5h4M23 23.5h4" stroke="var(--color-on-accent)" strokeWidth="2" strokeLinecap="round" opacity="0.55" />
    </svg>
  );
}
