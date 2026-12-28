/** Só caminhos deste site: "//outro.com" e "https://…" levariam a pessoa para fora depois do login. */
export const safePath = (value: unknown) => (typeof value === "string" && /^\/(?![/\\])/.test(value) ? value : "/");
