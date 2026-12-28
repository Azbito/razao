import type { BadgeTone } from "@/components/ui";
import type { Schemas } from "@/lib/api/client";

type Label = { label: string; tone: BadgeTone };

export const REGIME: Record<Schemas["CompanyInfo"]["regime"], Label> = {
  REGULAR: { label: "Regular", tone: "positive" },
  SIMPLIFIED: { label: "Simples Nacional", tone: "warning" },
};

export const INVOICE_STATUS: Record<Schemas["InvoiceView"]["status"], Label> = {
  PENDING: { label: "Aguardando a SEFAZ", tone: "warning" },
  AUTHORIZED: { label: "Autorizada", tone: "positive" },
  REJECTED: { label: "Rejeitada", tone: "danger" },
  CANCELLING: { label: "Cancelamento aguardando", tone: "warning" },
  CANCELLED: { label: "Cancelada", tone: "neutral" },
};

/** A NFS-e tem as mesmas situações; quem responde é o sistema nacional, e não a SEFAZ. */
export const SERVICE_INVOICE_STATUS: Record<Schemas["ServiceInvoiceView"]["status"], Label> = {
  ...INVOICE_STATUS,
  PENDING: { label: "Aguardando resposta", tone: "warning" },
};

/** Completa "ISS devido no …". */
export const ISS_DUE_AT: Record<Schemas["ServiceCatalogServiceView"]["taxedAt"], string> = {
  PROVIDER: "município da empresa",
  PLACE: "município onde é feito",
  CUSTOMER: "município do cliente",
};

export const CANCELLATION_CAUSE: Record<Schemas["ServiceInvoiceCancellation"]["cause"], string> = {
  NOT_PROVIDED: "O serviço não foi prestado",
  ISSUING_ERROR: "Erro na emissão",
  OTHER: "Outro motivo",
};

export const EVENT_KIND: Record<Schemas["InvoiceEventView"]["kind"], string> = {
  CANCELLATION: "Cancelamento",
  CORRECTION: "Carta de correção",
};

export const EVENT_STATUS: Record<Schemas["InvoiceEventView"]["status"], Label> = {
  PENDING: { label: "Aguardando a SEFAZ", tone: "warning" },
  REGISTERED: { label: "Registrado", tone: "positive" },
  REJECTED: { label: "Recusado", tone: "danger" },
};

export const OPERATION: Record<Schemas["TaxDocumentView"]["type"], Label> = {
  SALE: { label: "Venda", tone: "positive" },
  PURCHASE: { label: "Compra", tone: "info" },
};

export const DOCUMENT_SOURCE: Record<Schemas["TaxDocumentView"]["source"], string> = {
  MANUAL: "Digitado",
  IMPORTED: "Importado do XML",
  ISSUED: "Emitido no Razão",
};

export const CREDIT_STATUS: Record<Schemas["TaxDocumentView"]["credit"]["status"], Label> = {
  NONE: { label: "Sem crédito", tone: "neutral" },
  PENDING: { label: "Crédito por confirmar", tone: "warning" },
  CONFIRMED: { label: "Crédito confirmado", tone: "positive" },
};

export const AUTHORITY_REQUEST: Record<Schemas["AuthorityRequestView"]["kind"], string> = {
  CREDITS: "Extrato de compras",
  DEBITS: "Extrato de vendas",
  PAYMENT_SLIP: "DARF da CBS",
};

export const AUTHORITY_REQUEST_STATUS: Record<Schemas["AuthorityRequestView"]["status"], Label> = {
  REQUESTED: { label: "Na fila", tone: "warning" },
  WAITING: { label: "Aguardando a Receita", tone: "warning" },
  DONE: { label: "Recebido", tone: "positive" },
  FAILED: { label: "Sem resultado", tone: "danger" },
};

type Comparison = Label & { advice: Record<Schemas["TaxDocumentView"]["type"], string> };

/** Resultado da conferência com a Receita e o que fazer com as notas de cada grupo. */
export const COMPARISON: Record<Schemas["StatementCheckComparedDocument"]["outcome"], Comparison> = {
  MATCHED: {
    label: "Bate",
    tone: "positive",
    advice: { PURCHASE: "A Receita e o Razão têm a mesma CBS nestas notas.", SALE: "A Receita e o Razão têm a mesma CBS nestas notas." },
  },
  DIFFERENT: {
    label: "Valor diferente",
    tone: "warning",
    advice: {
      PURCHASE: "O valor da Receita não é o da nota registrada. Compare com o XML do fornecedor: se o registro foi digitado, pode estar errado.",
      SALE: "O valor da Receita não é o da nota registrada. Compare com o XML autorizado antes de fechar o mês.",
    },
  },
  MISSING_HERE: {
    label: "Só na Receita",
    tone: "danger",
    advice: {
      PURCHASE: "Notas contra o CNPJ da empresa que ninguém registrou. Peça o XML ao fornecedor e importe: há crédito parado aqui.",
      SALE: "Vendas que a Receita conhece e o Razão não. Importe o XML: o débito delas falta na apuração.",
    },
  },
  MISSING_THERE: {
    label: "Só no Razão",
    tone: "warning",
    advice: {
      PURCHASE: "A Receita não tem estas notas. Confira se a chave está certa e se o fornecedor não cancelou.",
      SALE: "A Receita não tem estas vendas. Confira se a nota foi autorizada e se a chave está certa.",
    },
  },
};

export const ENTRY_ORIGIN: Record<Schemas["JournalEntryView"]["origin"], Label> = {
  MANUAL: { label: "Manual", tone: "neutral" },
  TAX_DOCUMENT: { label: "Documento fiscal", tone: "info" },
  TAX_PERIOD: { label: "Fechamento do mês", tone: "info" },
  TAX_CREDIT: { label: "Crédito confirmado", tone: "info" },
  SIMPLIFIED_TAX: { label: "Simples Nacional", tone: "info" },
  REVERSAL: { label: "Estorno", tone: "danger" },
};

const DOCUMENT_MODELS: Record<string, string> = { "55": "NF-e", "65": "NFC-e", "91": "NFS-e" };

export const documentModel = (model: string) => DOCUMENT_MODELS[model] ?? `Modelo ${model}`;

/** Código de atividade do Simples (cAtivSN), com o nome curto da tabela da Receita. */
export const SIMPLIFIED_ACTIVITIES = [
  { code: "01", label: "Revenda ou indústria (Anexo I)" },
  { code: "02", label: "Bens sem ICMS (Anexo I)" },
  { code: "03", label: "Indústria incentivada na Zona Franca (Anexo II)" },
  { code: "04", label: "Zona Franca, bens sem ICMS (Anexo II)" },
  { code: "05", label: "Transporte intermunicipal e interestadual (Anexo III)" },
  { code: "06", label: "Comunicação (Anexo III)" },
  { code: "07", label: "Serviços do Anexo III" },
  { code: "08", label: "Serviços contábeis com ISS fixo (Anexo III)" },
  { code: "09", label: "Serviços sujeitos ao Fator R (Anexo III ou V)" },
  { code: "10", label: "Transporte municipal de passageiros (Anexo III)" },
  { code: "11", label: "Locação e serviços sem ISS (Anexo III)" },
  { code: "12", label: "Construção civil (Anexo III)" },
  { code: "13", label: "Construção civil (Anexo IV)" },
  { code: "14", label: "Serviços do Anexo IV" },
] as const;

export const NOT_TAXED_ACTIVITY = { code: "90", label: "Não tributável" } as const;

/** A NF-e só aceita atividade de mercadoria; as de serviço vão na nota de serviço. */
export const GOODS_ACTIVITIES = [...SIMPLIFIED_ACTIVITIES.slice(0, 4), NOT_TAXED_ACTIVITY];

/** Na NFS-e, só as de serviço. */
export const SERVICE_ACTIVITIES = SIMPLIFIED_ACTIVITIES.slice(4);

export const activityLabel = (code: string) =>
  [...SIMPLIFIED_ACTIVITIES, NOT_TAXED_ACTIVITY].find((activity) => activity.code === code)?.label ?? `Atividade ${code}`;
