/**
 * Política de conteúdo. O script do tema e os do Next vão embutidos na página, que é servida em
 * parte de cache: por isso 'unsafe-inline' em vez de nonce. O que ela barra é script, formulário e
 * moldura de outro site.
 */
export function contentSecurityPolicy({ development, signInOrigin }: { development: boolean; signInOrigin: string }) {
  return [
    "default-src 'self'",
    `script-src 'self' 'unsafe-inline'${development ? " 'unsafe-eval'" : ""}`,
    "style-src 'self' 'unsafe-inline'",
    // O logo vem de um endereço assinado do bucket; no ambiente local, sem https.
    `img-src 'self' data: https:${development || signInOrigin.startsWith("http:") ? " http:" : ""}`,
    "font-src 'self'",
    `connect-src 'self'${development ? " ws:" : ""}`,
    // Entrar e sair são formulários que terminam no Keycloak.
    `form-action 'self' ${signInOrigin}`.trim(),
    "frame-ancestors 'none'",
    "base-uri 'self'",
    "object-src 'none'",
  ].join("; ");
}
