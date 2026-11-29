terraform {
  required_version = ">= 1.6"

  required_providers {
    cloudflare = {
      source  = "cloudflare/cloudflare"
      version = "~> 5.0"
    }
  }
}

# Token com permissão "Workers R2 Storage: Edit" (e "Zone: DNS Edit" se usar domínio público).
provider "cloudflare" {
  api_token = var.cloudflare_api_token
}
