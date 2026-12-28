import type { Schemas } from "@/lib/api/client";

export type Permissions = Schemas["Me"]["permissions"];

export const AREA = {
  COMPANIES: "COMPANIES",
  CREDENTIALS: "CREDENTIALS",
  DOCUMENTS: "DOCUMENTS",
  INVOICING: "INVOICING",
  ACCOUNTING: "ACCOUNTING",
  TAXES: "TAXES",
  HISTORY: "HISTORY",
} as const;
export type Area = (typeof AREA)[keyof typeof AREA];

export const AREAS: readonly { area: Area; label: string; hint: string }[] = [
  { area: AREA.COMPANIES, label: "Cadastro das empresas", hint: "Dados, regime e logo" },
  { area: AREA.CREDENTIALS, label: "Certificado e credencial", hint: "Certificado A1 e acesso à Receita" },
  { area: AREA.DOCUMENTS, label: "Documentos e créditos", hint: "Compras e vendas registradas" },
  { area: AREA.INVOICING, label: "Notas fiscais", hint: "NF-e, NFS-e, perfis e serviços" },
  { area: AREA.ACCOUNTING, label: "Contabilidade", hint: "Lançamentos e balancete" },
  { area: AREA.TAXES, label: "Apuração", hint: "CBS, IBS, Simples e conferência com a Receita" },
  { area: AREA.HISTORY, label: "Histórico", hint: "Quem mudou o quê" },
];

export type Access = { administrator: boolean; permissions: Permissions };

export const reads = ({ administrator, permissions }: Access, area: Area) => administrator || permissions[area] !== undefined;

export const writes = ({ administrator, permissions }: Access, area: Area) => administrator || permissions[area] === "WRITE";
