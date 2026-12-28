# Bucket das imagens das empresas (logos). Privado por padrão: a API entrega URLs assinadas
# de 10 minutos. Com public_domain, as imagens saem direto pela CDN da Cloudflare.
resource "cloudflare_r2_bucket" "images" {
  account_id = var.account_id
  name       = var.bucket
  location   = var.location
}

resource "cloudflare_r2_custom_domain" "images" {
  count = var.public_domain == null ? 0 : 1

  account_id  = var.account_id
  bucket_name = cloudflare_r2_bucket.images.name
  domain      = var.public_domain
  zone_id     = var.zone_id
  enabled     = true
  min_tls     = "1.2"
}

# Nomes antigos dos recursos: quem já aplicou não perde o bucket na troca.
moved {
  from = cloudflare_r2_bucket.imagens
  to   = cloudflare_r2_bucket.images
}

moved {
  from = cloudflare_r2_custom_domain.imagens
  to   = cloudflare_r2_custom_domain.images
}
