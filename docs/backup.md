# Backup do banco

O que se perde sem backup: notas, lançamentos, fechamentos, XML autorizados e certificados. O XML da NF-e precisa ser guardado por pelo menos cinco anos, então o backup **não substitui** o banco nem o contrário.

O CloudNativePG copia o banco inteiro uma vez por dia e cada mudança logo depois de gravada. Com isso dá para voltar a qualquer minuto dentro do prazo de retenção (90 dias, em `postgres.backup.retention`).

> **Situação:** os manifestos passam na validação de esquema. O backup e a restauração ainda **não foram exercitados num cluster**. Faça o ensaio do fim desta página antes de guardar dado de cliente.

## Ligar

Precisa de CloudNativePG 1.30 ou mais novo e do cert-manager ([requisitos do plugin](https://cloudnative-pg.io/plugin-barman-cloud/docs/installation/)).

```bash
helm repo add cnpg https://cloudnative-pg.github.io/charts
helm upgrade --install plugin-barman-cloud -n cnpg-system cnpg/plugin-barman-cloud
```

Crie um bucket só para o backup, com uma chave que só enxergue esse bucket. Se a chave do sistema vazar, ela não alcança as cópias.

```bash
kubectl -n razao create secret generic razao-backup \
  --from-literal=access-key-id=... --from-literal=secret-access-key=...

helm upgrade razao deploy/helm/razao --reuse-values \
  --set postgres.backup.enabled=true \
  --set postgres.backup.destination=s3://razao-backup/
```

A documentação do plugin cita S3, MinIO e outros, mas não o R2. O R2 fala o mesmo protocolo, e o chart já desliga a verificação que ele não aceita. Confirme no ensaio.

## Conferir

```bash
kubectl -n razao get backup                       # o último precisa estar "completed"
kubectl -n razao get cluster razao-pg \
  -o jsonpath='{.status.conditions[?(@.type=="ContinuousArchiving")]}'
```

Vale um alerta para as duas coisas: backup com mais de 26 horas e `ContinuousArchiving` diferente de `True`.

## A chave que cifra os certificados fica fora do backup

Certificados e senhas estão cifrados no banco com a chave do Secret `razao-secrets-key`. Ela **não vai** para o bucket, de propósito. Guarde uma cópia num cofre de senhas: sem ela, o banco volta, mas cada empresa tem que enviar o certificado de novo.

Os logos ficam no bucket de imagens, que tem o próprio histórico de versões no R2.

## Voltar um backup

A restauração cria um cluster **novo** a partir do bucket. O antigo fica parado até você conferir.

1. Pare a API, para ninguém gravar no banco velho: `kubectl -n razao scale deploy razao --replicas=0` (com o HPA ligado, apague o HPA antes).
2. Crie o cluster novo. Para voltar ao último instante, tire o `recoveryTarget`.

```yaml
apiVersion: postgresql.cnpg.io/v1
kind: Cluster
metadata:
  name: razao-pg-restored
  namespace: razao
spec:
  instances: 3
  imageName: ghcr.io/cloudnative-pg/postgresql:17
  storage: { size: 5Gi }
  bootstrap:
    recovery:
      source: origin
      database: razao
      owner: razao_owner
      recoveryTarget:
        targetTime: "2027-03-10 14:00:00-03"
  externalClusters:
    - name: origin
      plugin:
        name: barman-cloud.cloudnative-pg.io
        parameters:
          barmanObjectName: razao-pg-backup
          serverName: razao-pg
  managed:
    roles:
      - name: razao_app
        ensure: present
        login: true
        superuser: false
        bypassrls: false
        passwordSecret: { name: razao-db-app }
```

3. Confira antes de apontar a API para ele:

```sql
SELECT max(issued_at), count(*) FROM tax_document;
SELECT max(at) FROM audit_log;
-- Débitos e créditos iguais em todo lançamento: tem de voltar zero linhas.
SELECT entry_id FROM journal_entry_line GROUP BY entry_id
HAVING sum(CASE side WHEN 'D' THEN amount ELSE -amount END) <> 0;
```

4. Aponte a API para o cluster novo: `--set database.host=razao-pg-restored-rw --set database.ownerSecret=razao-pg-restored-app`.
5. **Antes de emitir**, compare o último número de NF-e de cada empresa com o da SEFAZ. Nota autorizada depois do ponto restaurado existe lá e não existe aqui. Importe o XML dela e acerte o próximo número em Emissão.

## Ensaio

Uma vez por trimestre, restaure num namespace de teste e rode a conferência do passo 3. Anote quanto tempo levou: é o tempo que o escritório fica parado se precisar de verdade.

## Fontes

- [Instalação do plugin Barman Cloud](https://cloudnative-pg.io/plugin-barman-cloud/docs/installation/)
- [Backup e restauração com o plugin](https://cloudnative-pg.io/plugin-barman-cloud/docs/usage/)
- [Armazenamentos aceitos](https://cloudnative-pg.io/plugin-barman-cloud/docs/object_stores/)
