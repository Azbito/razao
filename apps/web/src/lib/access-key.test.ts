import { describe, expect, it } from "vitest";
import { readAccessKey } from "./access-key";

describe("readAccessKey", () => {
  it("lê número e emitente da NF-e", () => {
    expect(readAccessKey("35270312345678000195550010000000421123456788")).toEqual({ number: "42", issuer: "12345678000195" });
  });

  it("aceita CNPJ com letras", () => {
    expect(readAccessKey("35270312ABC34501DE35550010000000421123456788")?.issuer).toBe("12ABC34501DE35");
  });

  it("lê a NFS-e nacional, de 50 posições", () => {
    expect(readAccessKey(`3554003${"1"}${"2"}${"12345678000195"}${"0000000000007"}${"2703"}${"123456789"}${"0"}`)).toEqual({ number: "7", issuer: "12345678000195" });
  });

  it("emitente pessoa física fica com 11 dígitos", () => {
    expect(readAccessKey("35270300012345678909550010000000421123456788")?.issuer).toBe("12345678909");
  });

  it("não inventa nada de uma chave que não conhece", () => {
    expect(readAccessKey("123")).toBeNull();
    expect(readAccessKey("")).toBeNull();
  });
});
