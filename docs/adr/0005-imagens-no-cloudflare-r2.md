# ADR 0005: Imagens das empresas no Cloudflare R2

**Status:** aceito

## Contexto
Cada empresa-cliente pode ter um logo, usado em relatórios e na interface do escritório.
Guardar imagem no PostgreSQL incha backup e réplicas. Precisamos de armazenamento de objetos
barato, com CDN e sem custo de saída de dados.

## Decisão
- **Cloudflare R2**: API compatível com S3, sem taxa de egress e CDN da Cloudflare na frente.
  O cliente é o AWS SDK v2 (S3), com checksum só quando obrigatório, como a Cloudflare recomenda.
- **Local e testes com MinIO** (mesma API S3). Um código só, mudando o endpoint por configuração.
- **Bucket privado.** A API devolve URL assinada de 10 minutos. Se o bucket ganhar domínio
  público no R2, a API passa a devolver a URL da CDN, sem mudar código.
- **Chave por escritório:** `escritorios/{escritorio}/empresas/{empresa}/logo-{uuid}.{ext}`.
  A chave nunca é reaproveitada, então o objeto pode ter cache longo (`immutable`).
- **Validação pelo conteúdo:** PNG, JPEG ou WebP detectados pela assinatura dos bytes; até 2 MB.
  SVG é recusado (pode carregar script).
- **Upload fora da transação do banco** e compensação: se gravar a chave no banco falhar, o
  objeto novo é apagado; o antigo só é apagado depois do commit.
- O bucket de produção é criado por Terraform (`deploy/terraform/cloudflare-r2`).

## Consequências
- O banco guarda só a chave (`empresa.logo_chave`).
- Pode sobrar objeto órfão se o delete falhar depois do commit. Uma regra de ciclo de vida
  no bucket resolve; não afeta o usuário.
- Upload direto do navegador para o R2 (URL assinada de PUT) é o próximo passo se os arquivos
  crescerem. Para logos de até 2 MB, passar pela API simplifica a validação.
