output "endpoint_s3" {
  description = "Valor de storage.endpoint no Helm (RAZAO_STORAGE_ENDPOINT)"
  value       = "https://${var.account_id}.r2.cloudflarestorage.com"
}

output "bucket" {
  value = cloudflare_r2_bucket.imagens.name
}

output "url_publica_base" {
  description = "Valor de storage.publicBaseUrl no Helm, se houver domínio público"
  value       = var.dominio_publico == null ? "" : "https://${var.dominio_publico}"
}
