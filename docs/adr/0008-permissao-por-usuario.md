# ADR 0008: Permissão por usuário, com funções do escritório e RLS

**Status:** aceito

## Contexto
O [ADR 0002](0002-multi-tenant-com-rls.md) separa um escritório do outro. Dentro do escritório, todo
usuário via todas as empresas, e só havia dois papéis fixos no Keycloak. Um escritório tem mais
funções que isso (atendente, auxiliar, contador) e nem todo mundo deve ver todos os clientes.

## Decisão
- O escritório define as **funções** (`office_role`): para cada área (cadastro, certificado, documentos,
  notas, contabilidade, apuração, histórico), sem acesso, consulta ou alteração. Cinco vêm de fábrica
  e podem ser mudadas.
- Cada pessoa (`office_member`) recebe **uma função** e as **empresas** que atende. Sem função não vê nada.
  Quem entra pela primeira vez se registra sozinho, sem função, e aparece para o administrador.
- A liberação é por **raiz do CNPJ**, não por estabelecimento: matriz e filiais apuram juntas, e quem
  visse só uma delas fecharia o mês com metade das notas.
- Administra quem tem uma função marcada como administradora ou o papel `ADMIN` no Keycloak, que é como
  o primeiro administrador entra. Ninguém muda o próprio acesso.
- **No banco**, políticas `RESTRICTIVE` somadas à de escritório: a pessoa só enxerga as empresas
  liberadas e só grava nas tabelas das áreas em que tem alteração. **Na API**, `@RequiresArea` confere
  a leitura e a escrita por rota, e rota sem anotação é recusada.
- O que roda sem ninguém clicar (eventos, fila) marca `app.system` e não passa pelas permissões de
  usuário. Conexão sem usuário e sem essa marca não vê nada.

## Consequências
- A leitura por área existe só na API: no banco, quem vê a empresa lê as tabelas dela. Várias áreas leem
  dados umas das outras (emitir lê certificado, apurar lê documentos).
- Algumas tabelas aceitam escrita de mais de uma área, porque uma operação grava em várias: emitir uma
  nota cria o documento fiscal.
- Tabela nova com dado de empresa precisa entrar nas políticas, e rota nova precisa de anotação.
- Cada pedido faz uma consulta a mais, e as políticas chamam funções `STABLE` uma vez por consulta.
- Os papéis `ACCOUNTANT` e `AUDITOR` do Keycloak deixaram de valer. Ao atualizar, o administrador precisa
  liberar todo mundo.
