import { describe, expect, it } from "vitest";
import { reads, writes } from "./permissions";

describe("permissões", () => {
  const clerk = { administrator: false, permissions: { INVOICING: "WRITE", DOCUMENTS: "READ" } as const };

  it("escrever inclui ler, ler não inclui escrever", () => {
    expect(reads(clerk, "INVOICING")).toBe(true);
    expect(reads(clerk, "DOCUMENTS")).toBe(true);
    expect(writes(clerk, "DOCUMENTS")).toBe(false);
  });

  it("área sem registro é sem acesso", () => {
    expect(reads(clerk, "TAXES")).toBe(false);
    expect(writes(clerk, "TAXES")).toBe(false);
  });

  it("administrador pode tudo", () => {
    expect(writes({ administrator: true, permissions: {} }, "CREDENTIALS")).toBe(true);
  });
});
