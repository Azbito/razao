# Cloudflare R2 (imagens das empresas)

```bash
export TF_VAR_cloudflare_api_token=...   # token com "Workers R2 Storage: Edit"
terraform init
terraform apply -var account_id=YOUR_ACCOUNT_ID
# opcional, para servir pela CDN:
#   -var public_domain=imagens.seudominio.com.br -var zone_id=YOUR_ZONE
```

As chaves S3 da aplicação (Access Key ID / Secret Access Key) são criadas no painel em
**R2 → Manage R2 API Tokens**, com permissão de leitura e escrita só neste bucket, e vão para o
Secret `razao-r2` do Kubernetes:

```bash
kubectl -n razao create secret generic razao-r2 \
  --from-literal=access-key-id=... --from-literal=secret-access-key=...
```

Depois, no Helm: `storage.endpoint` = output `s3_endpoint`, e `storage.publicBaseUrl` = output
`public_base_url` (se usar domínio).
