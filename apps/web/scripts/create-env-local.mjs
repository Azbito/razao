// Cria apps/web/.env.local a partir do .env.example na primeira execução, com um AUTH_SECRET
// aleatório. Roda antes do `pnpm dev` (predev). Nunca sobrescreve um .env.local existente.
import { randomBytes } from "node:crypto";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL("..", import.meta.url));
const target = `${root}.env.local`;

if (!existsSync(target)) {
  const example = readFileSync(`${root}.env.example`, "utf8");
  const secret = randomBytes(32).toString("base64");
  writeFileSync(target, example.replace(/^AUTH_SECRET=.*$/m, `AUTH_SECRET=${secret}`));
  console.log("Criado apps/web/.env.local com um AUTH_SECRET novo.");
}
