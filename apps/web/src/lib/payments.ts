/** Formas de pagamento da NF-e (tPag) usadas no perfil e na nota. */
export const PAYMENT_METHODS = [
  { code: "15", label: "Boleto" },
  { code: "17", label: "PIX" },
  { code: "01", label: "Dinheiro" },
  { code: "03", label: "Cartão de crédito" },
  { code: "04", label: "Cartão de débito" },
  { code: "90", label: "Sem pagamento" },
] as const;

export const paymentMethodLabel = (code: string | undefined) => PAYMENT_METHODS.find((method) => method.code === code)?.label ?? code;
