---
name: Razão
description: Contabilidade para escritórios, da nota fiscal à apuração de CBS e IBS.
colors:
  canvas-light: "oklch(0.95 0.005 120)"
  canvas-dark: "oklch(0.155 0.012 255)"
  frame-light: "oklch(0.972 0.004 120)"
  frame-dark: "oklch(0.185 0.013 255)"
  surface-light: "oklch(0.997 0.001 120)"
  surface-dark: "oklch(0.225 0.014 255)"
  raised-light: "oklch(0.945 0.006 120)"
  raised-dark: "oklch(0.27 0.015 255)"
  raised-strong-light: "oklch(0.915 0.008 120)"
  raised-strong-dark: "oklch(0.3 0.015 255)"
  well-light: "oklch(0.972 0.004 120)"
  well-dark: "oklch(0.155 0.012 255 / 0.6)"
  field-light: "oklch(0.997 0.001 120)"
  field-dark: "oklch(0.185 0.013 255)"
  line-light: "oklch(0.22 0.014 255 / 0.12)"
  line-dark: "oklch(1 0 0 / 0.09)"
  line-strong-light: "oklch(0.22 0.014 255 / 0.48)"
  line-strong-dark: "oklch(1 0 0 / 0.34)"
  ink-light: "oklch(0.22 0.014 255)"
  ink-dark: "oklch(0.96 0.005 255)"
  muted-light: "oklch(0.45 0.014 255)"
  muted-dark: "oklch(0.76 0.012 255)"
  faint-light: "oklch(0.52 0.014 255)"
  faint-dark: "oklch(0.66 0.014 255)"
  accent: "oklch(0.89 0.21 128)"
  accent-strong: "oklch(0.83 0.22 130)"
  on-accent: "oklch(0.155 0.012 255)"
  link-light: "oklch(0.44 0.13 135)"
  link-dark: "oklch(0.89 0.21 128)"
  focus-light: "oklch(0.22 0.014 255)"
  focus-dark: "oklch(0.89 0.21 128)"
  contrast-light: "oklch(0.225 0.014 255)"
  contrast-dark: "oklch(0.965 0.004 120)"
  contrast-chip-light: "oklch(0.3 0.015 255)"
  contrast-chip-dark: "oklch(0.92 0.006 120)"
  contrast-ink-light: "oklch(0.96 0.005 255)"
  contrast-ink-dark: "oklch(0.22 0.014 255)"
  contrast-muted-light: "oklch(0.76 0.012 255)"
  contrast-muted-dark: "oklch(0.45 0.014 255)"
  contrast-focus-light: "oklch(0.89 0.21 128)"
  contrast-focus-dark: "oklch(0.22 0.014 255)"
  contrast-danger-light: "oklch(0.88 0.07 25)"
  contrast-danger-dark: "oklch(0.38 0.14 25)"
  contrast-danger-soft-light: "oklch(0.32 0.08 25)"
  contrast-danger-soft-dark: "oklch(0.94 0.05 25)"
  positive-light: "oklch(0.42 0.1 160)"
  positive-dark: "oklch(0.85 0.12 160)"
  positive-soft-light: "oklch(0.92 0.065 160)"
  positive-soft-dark: "oklch(0.31 0.05 160)"
  warning-light: "oklch(0.45 0.1 70)"
  warning-dark: "oklch(0.86 0.12 80)"
  warning-soft-light: "oklch(0.92 0.08 85)"
  warning-soft-dark: "oklch(0.32 0.05 75)"
  danger-light: "oklch(0.48 0.17 27)"
  danger-dark: "oklch(0.8 0.12 25)"
  danger-soft-light: "oklch(0.92 0.045 25)"
  danger-soft-dark: "oklch(0.31 0.07 25)"
  info-light: "oklch(0.43 0.1 245)"
  info-dark: "oklch(0.84 0.08 240)"
  info-soft-light: "oklch(0.92 0.045 240)"
  info-soft-dark: "oklch(0.31 0.05 245)"
typography:
  display:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "3.25rem"
    fontWeight: 300
    lineHeight: 1.08
    letterSpacing: "-0.035em"
  numeral:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "2.75rem"
    fontWeight: 300
    lineHeight: 1
    letterSpacing: "-0.03em"
    fontFeature: "\"tnum\" 1, \"cv11\" 1"
  headline:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "1.75rem"
    fontWeight: 400
    lineHeight: 1.25
    letterSpacing: "-0.025em"
  title:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "1.125rem"
    fontWeight: 600
    lineHeight: 1.55
    letterSpacing: "-0.01em"
  body:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "1rem"
    fontWeight: 400
    lineHeight: 1.625
    fontFeature: "\"tnum\" 1, \"cv11\" 1"
  body-sm:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 400
    lineHeight: 1.43
    fontFeature: "\"tnum\" 1, \"cv11\" 1"
  label:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 500
    lineHeight: 1.33
  button:
    fontFamily: "Manrope Variable, ui-sans-serif, system-ui, sans-serif"
    fontSize: "0.95rem"
    fontWeight: 600
    lineHeight: 1.5
rounded:
  frame: "36px"
  panel: "28px"
  card: "20px"
  notice: "16px"
  field: "12px"
  pill: "9999px"
spacing:
  gutter: "8px"
  block: "14px"
  panel-sm: "20px"
  panel: "24px"
  panel-lg: "32px"
  column: "40px"
components:
  frame:
    backgroundColor: "{colors.frame-dark}"
    textColor: "{colors.ink-dark}"
    rounded: "{rounded.frame}"
  panel:
    backgroundColor: "{colors.surface-dark}"
    textColor: "{colors.ink-dark}"
    rounded: "{rounded.panel}"
    padding: "28px"
  contrast-panel:
    backgroundColor: "{colors.contrast-dark}"
    textColor: "{colors.contrast-ink-dark}"
    rounded: "{rounded.panel}"
    padding: "32px"
  card-light:
    backgroundColor: "{colors.surface-light}"
    textColor: "{colors.ink-light}"
    rounded: "{rounded.card}"
    padding: "20px"
  card-dark:
    backgroundColor: "{colors.surface-dark}"
    textColor: "{colors.ink-dark}"
    rounded: "{rounded.card}"
    padding: "20px"
  field-light:
    backgroundColor: "{colors.field-light}"
    textColor: "{colors.ink-light}"
    rounded: "{rounded.field}"
    padding: "8px 12px"
  field-dark:
    backgroundColor: "{colors.field-dark}"
    textColor: "{colors.ink-dark}"
    rounded: "{rounded.field}"
    padding: "8px 12px"
  primary-button:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.on-accent}"
    typography: "{typography.button}"
    rounded: "{rounded.pill}"
    padding: "8px 16px"
  primary-button-hover:
    backgroundColor: "{colors.accent-strong}"
    textColor: "{colors.on-accent}"
  active-stage:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.on-accent}"
    rounded: "{rounded.card}"
    padding: "14px"
---

# Design System: Razão

## Overview

**Creative North Star: "O Mecanismo à Vista"**

O Razão é uma mesa de trabalho em que o número é o protagonista, com **dois temas do mesmo desenho: claro e escuro**. Mudam as superfícies e o texto; não mudam a forma, a tipografia, o espaçamento nem o verde-lima, que marca o que se pode fazer e o que está ativo. No escuro, tinta azulada quase preta com painéis em grafite. No claro, névoa levemente esverdeada com painéis quase brancos. Em vez de prometer, a interface mostra de onde vem cada valor, com o detalhamento linha a linha logo abaixo.

A densidade é calma, de ferramenta de trabalho: poucas superfícies por tela, cada uma com um papel claro. Manrope em toda a interface, com algarismos tabulares, sustenta tanto a frase de título quanto a coluna de valores. O movimento é curto e de saída suave; nada troca de conteúdo sob um ponteiro que só está passando.

**Escopo atual.** O sistema vale para o app inteiro: o login (`src/app/login/`) e o painel (`src/app/(panel)/**`), nos dois temas.

**Key Characteristics:**
- Dois temas com a mesma estrutura; cada cor é um papel com um valor claro e um escuro.
- Camadas de tom (fundo, moldura, painel, elevado) em vez de sombras.
- Verde-lima como única cor de ação, de estado ativo e da marca, igual nos dois temas.
- Números grandes em peso leve (300) com R$ pequeno e algarismos tabulares.
- Cantos grandes e aninhados (36px na moldura, 28px nos painéis, 20px nos cartões, 12px nos campos) e pílulas nos botões.
- O estado ativo do fluxo da nota se ergue: sobe 10px e ganha um halo lima; o resto fica plano.

## Themes

O tema padrão é o do sistema operacional. O seletor **Sistema, Claro, Escuro** (`src/components/theme-picker.tsx`) fica na barra lateral e no cabeçalho do login; a escolha fica no navegador e vale para as outras abas abertas.

- **Onde estão as cores:** em `src/app/globals.css`, como `light-dark(claro, escuro)`. O `color-scheme` do `:root` decide qual vale, e os controles do navegador (barra de rolagem, caixa de seleção) acompanham.
- **Sem piscar:** um script no `<head>` aplica a escolha salva antes da primeira pintura (`src/lib/theme.ts`).
- **Cor nova:** crie um papel com os dois valores. Não use cor fixa nem a variante `dark:` do Tailwind numa tela.

**A Regra dos Dois Temas.** Toda tela nova é conferida nos dois temas antes de ir para o ar, com contraste de pelo menos 4,5:1 no texto e 3:1 na borda dos campos.

## Colors

Uma paleta quase monocromática, com um único acento lima saturado. Os nomes são papéis, não aparências: `surface` é branco num tema e grafite no outro.

### Ação
- **`accent`** (verde-lima, igual nos dois temas): preenchimento do botão primário, do estágio ativo e da marca, e a seleção de texto. O texto sobre ele é sempre `on-accent` (tinta). No hover, `accent-strong`.
- **`link`**: ação em forma de texto e a linha da aba ativa. Lima no escuro; verde escuro no claro, porque lima sobre branco não se lê.
- **`focus`**: anel de foco e cursor de digitação. Lima no escuro, tinta no claro.

### Superfícies
- **`canvas`**: o fundo da página.
- **`frame`**: a moldura do login e a barra lateral do painel, um passo à frente do fundo.
- **`surface`**: cartões, painéis e tabelas.
- **`raised`** e **`raised-strong`**: o que fica sobre um painel (item ativo da navegação, estágio, selo neutro) e o hover dele.
- **`well`**: o recuo dentro de um painel (cabeçalho e total de tabela, detalhamento, formulário de estorno).
- **`field`**: o fundo dos campos de formulário.
- **`line`** e **`line-strong`**: divisória translúcida; borda de campo e de botão secundário.
- **`contrast`** e derivados: o painel de entrada do login, sempre o oposto do tema da página.

### Texto
- **`ink`**, **`muted`**, **`faint`**: texto principal, apoio e texto de exemplo dentro do campo.

### Situações
- **`positive`**, **`warning`**, **`danger`**, **`info`**: cada uma com um fundo suave (`-soft`), para selos, avisos e valores. Nunca indicam ação.

### Named Rules
**A Regra da Lima Única.** Lima marca ação, estado ativo, a marca e as superfícies do navegador (seleção, cursor, foco). Se um elemento não é clicável, não está selecionado e não é a marca, ele não é lima.

**A Regra do Painel de Contraste.** O painel que inverte o tema aparece só no login e carrega a ação de entrar: claro no tema escuro, escuro no tema claro. O foco dentro dele usa `contrast-focus`.

## Typography

**Display Font:** Manrope Variable (com ui-sans-serif, system-ui, sans-serif)
**Body Font:** Manrope Variable (a mesma família)

**Character:** Uma única sans geométrica e humana, carregada localmente via `@fontsource-variable/manrope`. A hierarquia vem de tamanho e peso, com títulos grandes em peso leve e rótulos pequenos em peso médio. Os algarismos são tabulares (`tnum`) e a variante `cv11` está ligada no app inteiro.

### Hierarchy
- **Display** (300, 3.25rem no desktop e 2.25rem abaixo de 640px, entrelinha 1.08, tracking -0.035em): a frase do que o produto faz. Uma por tela, com `text-balance`, até cerca de 36rem de largura.
- **Numeral** (300, 2.75rem, entrelinha 1, tracking -0.03em, tabular): o valor em destaque. O prefixo R$ vai à parte, em 1.125rem peso 400, cor texto secundário, alinhado ao topo.
- **Headline** (400, 1.75rem, entrelinha 1.25, tracking -0.025em): título de painel, como "Entrar no escritório". No painel de trabalho, o título da página usa o mesmo desenho em 1.5rem.
- **Title** (600, 1.125rem, tracking -0.01em): o nome "Razão" ao lado da marca.
- **Body** (400, 1rem, entrelinha 1.625): parágrafo de apoio em texto secundário, até 52ch.
- **Body pequeno** (400, 0.875rem): linhas de detalhamento, valores de estágio (estes em 600) e textos de apoio de painel; em parágrafo a entrelinha relaxa para 1.625.
- **Label** (500 a 600, 0.75rem): rótulo acima de um número, nome de estágio, título de grupo pequeno. Sempre em caixa normal, sem tracking aberto.
- **Botão** (600, 0.95rem): texto do botão primário.

### Named Rules
**A Regra do R$ Pequeno.** Valor monetário em destaque é numeral leve grande com R$ pequeno e apagado à esquerda. O número fala; a moeda só identifica.

**A Regra da Coluna Tabular.** Todo valor em lista é alinhado à direita, em algarismos tabulares, com o rótulo em texto secundário à esquerda e a mesma linha de base.

## Layout

### Painel de trabalho

Barra lateral de 15rem em `frame` (marca, navegação, seletor de tema e usuário) e conteúdo em `canvas`, com largura máxima de 72rem. Abaixo de 768px a barra vira um bloco no topo. Cartões com 20px de recuo e 24px entre si; tabelas largas rolam dentro do próprio cartão, nunca a página.

### Login

A tela inteira fica dentro de uma moldura arredondada com 8px de respiro até a borda da janela (16px a partir de 640px), largura máxima de 88rem e altura mínima da viewport. O cabeçalho da moldura tem a marca à esquerda e uma linha de descrição à direita (oculta no mobile), com 20px de margem lateral (32px a partir de 640px).

No desktop (a partir de 1024px) o conteúdo é uma grade de duas colunas, `minmax(0, 1.45fr)` e `minmax(22rem, 1fr)`, com 40px entre elas e conteúdo centralizado na vertical: a narrativa e o painel do fluxo à esquerda, o painel de contraste com a ação à direita. Abaixo de 1024px vira uma coluna única com 24px entre blocos. A ação vem primeiro no DOM e, no mobile, primeiro na tela; no desktop ela é posicionada na coluna da direita por grade, sem reordenar o DOM.

Ritmo: 8px de respiro externo, 10px entre blocos irmãos (estágios), 14px dentro de um bloco, 20px a 28px dentro de um painel, 24px a 32px dentro do painel de contraste, 28px entre grupos dentro de um painel e 32px entre a narrativa e o painel abaixo dela. A grade de estágios é de 2 colunas no mobile e 4 a partir de 640px.

## Elevation & Depth

O sistema é plano e em camadas de tom. A profundidade vem da escada `canvas`, `frame`, `surface`, `raised`, de bordas em `line` e do recuo em `well` para o detalhamento. A única sombra existe para o estado ativo: o bloco selecionado sobe 10px e projeta um halo lima difuso. O hover de um bloco não selecionado sobe apenas 4px e clareia o fundo, sem sombra.

### Shadow Vocabulary
- **Halo lima** (`box-shadow: 0 14px 30px -12px oklch(0.89 0.21 128 / 0.55)`): somente no bloco de estágio ativo, junto com `translateY(-10px)`.

### Named Rules
**A Regra do Erguer.** Superfícies ficam planas em repouso. Só o que está ativo se ergue, e só ele ganha sombra.

## Shapes

Cantos grandes e aninhados, sempre decrescendo para dentro: moldura 36px, painéis 28px, cartões, blocos e recuos 20px, aviso 16px, campos 12px. Ações compactas (botões, item da navegação, pílulas de cópia) são pílulas ou círculos completos. Bordas são de 1px e translúcidas (`line` e `line-strong`), nunca opacas. Ícones são de linha (Lucide), traço 1.75 a 2, 16 a 20px.

A marca é o razonete: o "T" da conta contábil em `on-accent` dentro de um círculo lima, com dois traços menores a 55% de opacidade marcando débito e crédito.

## Components

### Buttons
- **Primário:** pílula em `accent` com texto `on-accent` 600; hover em `accent-strong` (200ms). Um por grupo de ações.
- **Secundário:** pílula com borda `line-strong`, sem fundo; hover em `raised`.
- **Perigo:** pílula com borda e texto em `danger`; hover em `danger-soft`.
- **Discreto:** só texto em `muted`; hover em `raised`.
- **Desabilitado e enviando:** 50% de opacidade, sem hover; ao enviar, o texto diz o que está acontecendo ("Registrando…").
- **Entrar (login):** 56px de altura, largura total, com a seta num círculo `on-accent` de 40px que desliza 2px no hover. Ocupado: "Abrindo o Keycloak…" e um indicador girando.

### Campos
- **Style:** fundo `field`, borda `line-strong`, raio de 12px, rótulo sempre visível acima (500). Ajuda e erro em 0.75rem abaixo do campo.
- **Foco:** borda em `focus` e anel de 2px a 25%. **Erro:** borda e texto em `danger`.

### Data e mês
- `src/components/date-field.tsx`, no lugar dos campos de data do navegador. Digita-se em pt-BR (as barras entram sozinhas) ou escolhe-se no calendário, que abre pelo ícone ou com Alt + seta para baixo.
- Calendário em `surface`, borda `line-strong`, raio de 16px. Dia ou mês escolhido em `accent`; hoje com borda `line-strong`.

### Tabelas
- Dentro de um cartão. Cabeçalho em `well`, Label em caixa normal; linhas separadas por `line`; hover em `well` só quando a linha leva a algum lugar.

### Selos e avisos
- **Selo:** pílula em 0.75rem, texto da situação sobre o fundo suave dela; o neutro usa `raised`.
- **Aviso:** 16px de raio, fundo suave e texto da mesma situação, sem borda. Erro com `role="alert"`, os demais com `role="status"`.

### Seletor de tema
- Três opções em pílula (Sistema, Claro, Escuro), botões de rádio de verdade: setas do teclado trocam a opção. A marcada fica em `raised-strong`.

### Troca de lista
- Duas ou três opções da mesma tela (NF-e e NFS-e): pílula em `well` com a opção aberta em `raised`, peso 600. São links, com `aria-current`.

### Visão da lista
- **Seletor Grade e Cards** (`src/components/view-picker.tsx`): o mesmo desenho da troca de lista, com ícone e texto, sempre na borda direita da linha de comandos. São botões com `aria-pressed`. A escolha vale para todas as listas e fica num cookie, então a tela já chega na visão certa. Sem itens, o seletor não aparece.
- **Uma definição, duas visões** (`src/components/record-list.tsx`): a tela declara as colunas uma vez. Campo novo entra nas duas.
- **Card de lista:** `surface`, borda `line`, 20px de recuo, 24px entre cards, no mínimo 18rem de largura. Título à esquerda e situação à direita; abaixo, quem é a outra parte; depois os valores em rótulo e valor; por último as ações. O título precisa se explicar sem cabeçalho de coluna ("NF-e 2, série 1", não "2 / 1").
- O card inteiro abre o registro, e no hover a borda vai a `line-strong`. Com caixa de seleção, só o título abre.
- Telas de comparar colunas (balancete, apuração, conferência com a Receita) ficam só em tabela.

### Chips (pílulas de cópia)
- **Style:** pílula com borda `contrast-ink` a 15%, fundo transparente sobre o painel de contraste, texto em 0.875rem; o valor em 500 e um prefixo opcional em `contrast-muted`. À direita, um círculo de 24px em `contrast-chip` com ícone de copiar de 12px.
- **State:** no hover a borda vai a 40% e o ícone escurece (200ms). Ao copiar, o ícone troca por um visto por 1,6s e um aviso `aria-live` anuncia o que foi copiado.

### Cards / Containers
- **Corner Style:** moldura 36px; painéis do login 28px; cartões do painel e blocos internos 20px.
- **Background:** `frame` e `surface` com borda `line`; painel de contraste sem borda; detalhamento em `well`.
- **Shadow Strategy:** nenhuma; ver Elevation & Depth.
- **Border:** 1px em `line`; divisórias internas de 1px.
- **Internal Padding:** cartão 20px; painel do login 20px (24px a partir de 640px); painel de contraste 24px (32px a partir de 640px); recuo 16px (20px).

### Aviso de erro do login
- **Style:** caixa de 16px de raio, 16px por 12px de recuo, `contrast-danger` sobre `contrast-danger-soft` em 0.875rem, ícone de alerta de linha de 16px à esquerda, `role="alert"`. Fica dentro do painel de contraste, acima do botão. A mensagem diz o que aconteceu e o que fazer.

### Navigation
- **Barra lateral do painel:** marca de 32px e o nome "Razão"; itens em pílula, o ativo em `raised` com peso 600.
- **Abas da empresa:** texto em `muted`; a ativa em `ink` com linha de 2px em `link`.
- **Cabeçalho do login:** marca de 36px e o nome "Razão" em Title à esquerda; à direita, a descrição curta (oculta abaixo de 768px) e o seletor de tema.

### Fluxo da nota (componente assinatura)
Um painel em `surface` que acompanha um exemplo real de ponta a ponta. No topo, um título de seção pequeno em texto secundário, o rótulo do valor em Label e o Numeral do estágio ativo. Abaixo, abas em grade (2 colunas no mobile, 4 a partir de 640px): blocos em `raised` de 96px de altura mínima, ícone de linha no topo, nome do estágio em Label e o valor em 0.875rem 600 embaixo. O bloco ativo vira lima com texto `on-accent` e se ergue (ver A Regra do Erguer). Abaixo das abas, o poço de detalhamento com um título em 0.875rem 500 e uma lista rótulo/valor (A Regra da Coluna Tabular) separada por traços.

O numeral e o detalhamento entram com a animação `settle` (320ms, curva de saída): partem de um estado já legível (opacidade 0.4, 3px abaixo, desfoque de 1.5px) e assentam. Transições de bloco duram 260ms e cores 200ms, todas com `cubic-bezier(0.16, 1, 0.3, 1)`. Com movimento reduzido, nada anima.

**A Regra Sem Hover.** O conteúdo de um painel troca por clique, setas, Home e End (abas WAI-ARIA), e no máximo uma vez sozinho no carregamento. Nunca no hover: o hover só sugere (sobe 4px e clareia), não troca o que está escrito.

## Do's and Don'ts

### Do:
- **Do** usar só os papéis de cor de `globals.css`, que já trazem os dois temas.
- **Do** conferir toda tela no claro e no escuro.
- **Do** usar lima apenas para ação, estado ativo, a marca e as superfícies do navegador (A Regra da Lima Única).
- **Do** criar profundidade subindo um degrau na escada `canvas`, `frame`, `surface`, `raised`, com borda em `line`, em vez de sombra.
- **Do** mostrar valores monetários grandes em Numeral peso 300 com R$ pequeno em texto secundário, e listas de valores alinhadas à direita em algarismos tabulares.
- **Do** aninhar raios decrescendo para dentro (36px, 28px, 20px, 16px) e usar pílula completa para ações compactas.
- **Do** colocar a ação principal primeiro no DOM e posicioná-la por grade no desktop.
- **Do** usar a curva `cubic-bezier(0.16, 1, 0.3, 1)` com 200ms para cor, 260ms para movimento e 320ms para conteúdo que entra, sempre com alternativa para movimento reduzido.

### Don't:
- **Don't** usar lima como fundo de área grande, como decoração ou em texto que não seja ação.
- **Don't** usar cor fixa (`bg-white`, `text-stone-500`, oklch solto) numa tela. A exceção é o fundo do logo da empresa, branco nos dois temas porque a arte vem pronta para papel branco.
- **Don't** usar lima em texto no tema claro; ali a ação em texto é `link`.
- **Don't** repetir o painel de contraste fora do login.
- **Don't** trocar o conteúdo de um painel no hover; hover sobe no máximo 4px e muda cor.
- **Don't** dar sombra a superfícies em repouso; o halo lima é exclusivo do estado ativo erguido.
- **Don't** usar bordas opacas; bordas são de 1px e translúcidas.
- **Don't** fazer conteúdo entrar a partir de invisível; ele parte de um estado legível e assenta.
