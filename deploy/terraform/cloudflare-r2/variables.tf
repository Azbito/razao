variable "cloudflare_api_token" {
  description = "Token da API da Cloudflare (use TF_VAR_cloudflare_api_token, nunca commite)"
  type        = string
  sensitive   = true
}

variable "account_id" {
  description = "ID da conta Cloudflare (painel → R2 → Account ID)"
  type        = string
}

variable "bucket" {
  description = "Nome do bucket das imagens"
  type        = string
  default     = "razao-imagens"
}

variable "location" {
  description = "Dica de localização do R2 (wnam, enam, weur, eeur, apac, oc). Nulo = automático."
  type        = string
  default     = null
}

variable "dominio_publico" {
  description = "Domínio para servir as imagens pela CDN (ex.: imagens.exemplo.com.br). Nulo = bucket privado, API devolve URL assinada."
  type        = string
  default     = null
}

variable "zone_id" {
  description = "Zona DNS do domínio público (obrigatória se dominio_publico for informado)"
  type        = string
  default     = null
}
