output "s3_endpoint" {
  description = "Valor de storage.endpoint no Helm (RAZAO_STORAGE_ENDPOINT)"
  value       = "https://${var.account_id}.r2.cloudflarestorage.com"
}

output "bucket" {
  value = cloudflare_r2_bucket.images.name
}

output "public_base_url" {
  description = "Valor de storage.publicBaseUrl no Helm, se houver domínio público"
  value       = var.public_domain == null ? "" : "https://${var.public_domain}"
}
