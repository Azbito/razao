import { formatDate, formatDateTime } from "./format";

/** A trilha é gravada com os nomes das tabelas e colunas. Aqui eles viram os nomes que a tela usa. */

export const RECORDS: Record<string, string> = {
  authority_credential: "credencial da Receita",
  authority_request: "pedido à Receita",
  company: "cadastro da empresa",
  company_certificate: "certificado digital",
  invoice: "NF-e",
  invoice_event: "evento da NF-e",
  invoice_profile: "perfil de emissão",
  invoice_settings: "dados de emissão",
  journal_entry: "lançamento",
  service_invoice: "NFS-e",
  service_profile: "serviço",
  service_settings: "dados de emissão da NFS-e",
  tax_document: "documento fiscal",
  tax_period_closing: "fechamento do mês",
};

export const OPERATIONS: Record<string, string> = { INSERT: "Criou", UPDATE: "Mudou", DELETE: "Removeu" };

const FIELDS: Record<string, string> = {
  access_key: "Chave de acesso",
  activity_code: "Atividade do Simples",
  additional_information: "Informações complementares",
  address_number: "Número",
  amount: "Valor",
  authorized_at: "Autorizada em",
  buyer_presence: "Presença do comprador",
  cancel_code: "Tipo do cancelamento",
  cancel_reason: "Motivo do cancelamento",
  cancel_requested_by: "Cancelamento pedido por",
  cancelled_at: "Cancelado em",
  cbs: "CBS",
  city: "Município",
  city_code: "Município (código)",
  city_service_code: "Código do município",
  client_id: "client_id",
  closed_at: "Fechado em",
  closed_by: "Fechado por",
  cofins_rate: "COFINS (%)",
  cofins_situation: "CST do COFINS",
  competence: "Data do serviço",
  complement: "Complemento",
  credit_period: "Mês do crédito",
  credit_source: "Origem do crédito",
  credit_status: "Crédito",
  credited_cbs: "Crédito de CBS",
  credited_ibs: "Crédito de IBS",
  customer_name: "Cliente",
  declaration_number: "Número da declaração",
  default_profile_id: "Perfil da empresa",
  default_unit: "Unidade padrão",
  description: "Descrição",
  district: "Bairro",
  document_total: "Total da nota",
  environment: "Ambiente",
  final_consumer: "Consumidor final",
  freight_mode: "Frete",
  goods_origin: "Origem da mercadoria",
  ibs: "IBS",
  ibs_cbs_situation: "CST de IBS e CBS",
  icms_base_reduction: "Redução da base do ICMS",
  icms_benefit_code: "Código do benefício",
  icms_in_state_rate: "ICMS no estado (%)",
  icms_interstate_rate: "ICMS para outro estado (%)",
  icms_situation: "CST ou CSOSN do ICMS",
  in_state_operation_code: "CFOP no estado",
  interstate_operation_code: "CFOP para outro estado",
  iss: "ISS",
  iss_rate: "ISS (%)",
  issued_at: "Emitida em",
  issuer: "Autoridade certificadora",
  legal_name: "Razão social",
  logo_key: "Logo",
  memo: "Histórico",
  micro_entrepreneur: "MEI",
  municipal_registration: "Inscrição municipal",
  name: "Nome",
  net_amount: "O cliente paga",
  next_number: "Próximo número",
  number: "Número",
  office_default: "Padrão do escritório",
  operation_indicator: "Onde a operação acontece",
  operation_description: "Natureza da operação",
  payment_method: "Forma de pagamento",
  period: "Mês",
  pis_rate: "PIS (%)",
  pis_situation: "CST do PIS",
  postal_code: "CEP",
  posted_on: "Data do lançamento",
  protocol: "Protocolo",
  purpose: "Finalidade",
  recipient_name: "Destinatário",
  recovers_icms: "Recupera ICMS",
  recovers_pis_cofins: "Recupera PIS e COFINS",
  regime: "Regime",
  registered_at: "Registrado em",
  reopen_reason: "Motivo da reabertura",
  reopened_at: "Reaberto em",
  reopened_by: "Reaberto por",
  saved_at: "Guardada em",
  saved_by: "Guardada por",
  sends_iss_rate: "Envia a alíquota do ISS",
  sequence: "Sequência",
  series: "Série",
  service_code: "NBS",
  service_list_code: "Serviço da lista nacional",
  simplified_credit_rate: "Crédito de ICMS ao cliente (%)",
  source: "Origem",
  state: "UF",
  state_registration: "Inscrição estadual",
  status: "Situação",
  status_code: "Código da resposta",
  status_reason: "Resposta",
  street: "Logradouro",
  subject: "Titular",
  tax_classification: "cClassTrib",
  tax_situation: "CST",
  text: "Texto",
  total_amount: "Total",
  uploaded_at: "Enviado em",
  uploaded_by: "Enviado por",
  valid_from: "Vale desde",
  valid_to: "Vale até",
  withheld: "Retido pelo cliente",
};

const VALUES: Record<string, string> = {
  ACTIVE: "ativo",
  AUTHORIZED: "autorizada",
  CANCELLED: "cancelada",
  CANCELLING: "cancelamento aguardando",
  CLOSED: "fechado",
  CONFIRMED: "confirmado",
  MANUAL: "contador",
  NONE: "sem crédito",
  PENDING: "aguardando",
  PRODUCTION: "produção",
  REGISTERED: "registrado",
  REGULAR: "regular",
  REJECTED: "recusado",
  REOPENED: "reaberto",
  SIMPLIFIED: "Simples Nacional",
  TAX_AUTHORITY: "Receita",
  TEST: "homologação",
};

/** O que o Razão faz sozinho (lançar, consultar a SEFAZ) entra na trilha sem pessoa. */
export const auditUser = (name: string) => (name === "system" ? "Razão, automático" : name);

/** Ligações internas entre tabelas: dizem algo ao programa, não a quem lê. */
const internal = (column: string) => column.endsWith("_id") && column !== "default_profile_id";

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;

const isEmpty = (value: unknown) => value === null || value === undefined || value === "";

function display(value: unknown): string {
  if (isEmpty(value)) return "vazio";
  if (typeof value === "boolean") return value ? "sim" : "não";
  if (typeof value !== "string") return JSON.stringify(value);
  if (UUID.test(value)) return `código ${value.slice(0, 8)}`;
  if (/^\d{4}-\d{2}-\d{2}T/.test(value)) return formatDateTime(value);
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return formatDate(value);
  return VALUES[value] ?? value;
}

/** Sem `before`, o campo estava vazio. */
export type Change = { field: string; before?: string; after: string };

/** {"coluna": [antes, depois]} → o que mudou, com nomes de tela. */
export function readChanges(changes: unknown): Change[] {
  if (typeof changes !== "object" || changes === null) return [];
  return Object.entries(changes).flatMap(([column, value]: [string, unknown]) =>
    internal(column) || !Array.isArray(value) ? [] : [{ field: FIELDS[column] ?? column, before: isEmpty(value[0]) ? undefined : display(value[0]), after: display(value[1]) }],
  );
}

export function recordHref(companyId: string, record: string, recordId: string): string | null {
  switch (record) {
    case "company":
      return `/empresas/${companyId}/cadastro`;
    case "authority_credential":
    case "authority_request":
      return `/empresas/${companyId}/receita`;
    case "company_certificate":
    case "invoice_settings":
    case "service_settings":
      return `/empresas/${companyId}/emissao`;
    case "invoice":
      return `/empresas/${companyId}/notas/${recordId}`;
    case "service_invoice":
      return `/empresas/${companyId}/notas/servicos/${recordId}`;
    case "tax_document":
      return `/empresas/${companyId}/documentos/${recordId}`;
    default:
      return null;
  }
}
