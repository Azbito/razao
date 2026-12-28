---
version: 1
slug: "src-app-login-page-tsx"
primary_target: "src/app/login/page.tsx"
related_targets: []
---

# Surface: login (/login)

Scope: só a tela de login do apps/web. Modo: Operate (porta de entrada de um app de trabalho).
Público: contadores e auditores do escritório; recrutadores avaliando o portfólio.
Tarefa: entrar pelo SSO do Keycloak (botão único). Acesso demo discreto, nunca o foco.
Restrições: SSO mantido (sem formulário de senha); nada de alegação inventada; pt-BR.
Direção: fixada pelo usuário com a imagem de referência (dashboard de faturas escuro, verde-lima).

## Direction contract

THESIS: a porta do Razão mostra o mecanismo em vez de prometer: uma nota real atravessando
Receita, livro e apuração ao lado do único botão que importa. Recusa o cartão centralizado
sobre fundo liso que todo login de SaaS entrega.

OWN-WORLD: fundo tinta-azulada quase preta, painéis grafite com raio grande (28px) e borda
fina translúcida, verde-lima como única cor de ação e de estado ativo, um painel claro de alto
contraste para a ação. Números grandes em peso leve com prefixo R$ pequeno; pílulas para
segmentos; botões redondos de ícone com contorno fino. Manrope em toda a interface.

STORY: o visitante entende em segundos que é um sistema contábil que calcula CBS/IBS com a
calculadora oficial e contabiliza sozinho; acredita porque vê o exemplo oficial (R$ 1.200,
redução de 60%, CBS R$ 42,24); clica em Entrar com Keycloak, ou copia o usuário de demonstração.

FIRST VIEWPORT: desktop em duas colunas dentro de uma moldura escura arredondada. Esquerda
(~58%): marca Razão, uma frase do que o produto faz, e o fluxo da nota: quatro blocos em fila
(Nota de saída, Calculadora da Receita, Lançamento, Apuração) com o bloco ativo erguido em
lima, acima o numeral grande do estágio ativo e abaixo o detalhamento. Direita: painel claro com
título, texto curto, botão lima "Entrar com Keycloak" e, no rodapé do painel, o acesso de
demonstração em pílulas que copiam. O painel de entrada vem primeiro no DOM; no mobile, primeiro
na tela.

FORM: assinatura = o estágio ativo que se ergue em lima entre blocos grafite (como o cartão
selecionado da referência) e o numeral grande que acompanha o estágio. Avança no clique, nas
setas e uma vez no carregamento; não no hover, porque o painel trocaria sob um ponteiro que só
está passando.
seed: none (pinned) "use o impeccable e se inspire nesse design. faça a tela de login somente" +
"se inspire nesse design na vdd" (imagem de referência do dashboard de faturas). O mundo é fixado
pela referência; a composição é desta direção.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
