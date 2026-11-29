# Bucket das imagens das empresas (logos). Privado por padrão: a API entrega URLs assinadas
# de 10 minutos. Com dominio_publico, as imagens saem direto pela CDN da Cloudflare.
resource "cloudflare_r2_bucket" "imagens" {
  account_id = var.account_id
  name       = var.bucket
  location   = var.location
}

resource "cloudflare_r2_custom_domain" "imagens" {
  count = var.dominio_publico == null ? 0 : 1

  account_id  = var.account_id
  bucket_name = cloudflare_r2_bucket.imagens.name
  domain      = var.dominio_publico
  zone_id     = var.zone_id
  enabled     = true
  min_tls     = "1.2"
}
