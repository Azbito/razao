import { expect, it } from "vitest";
import { contentSecurityPolicy } from "./security-headers";

it("em produção não libera eval, imagem sem https nem moldura", () => {
  const policy = contentSecurityPolicy({ development: false, signInOrigin: "https://login.exemplo.com.br" });
  expect(policy).not.toContain("unsafe-eval");
  expect(policy).not.toContain("http: ");
  expect(policy).toContain("img-src 'self' data: https:;");
  expect(policy).toContain("form-action 'self' https://login.exemplo.com.br;");
  expect(policy).toContain("frame-ancestors 'none'");
});
