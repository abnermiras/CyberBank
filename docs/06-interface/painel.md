---
id: 06-interface/painel
titulo: Painel
dono: o que o Painel mostra, em que ordem e por que — o mapa inteiro, para decidir com historico
ler-junto: [04-api/endpoints-relatorios, 06-interface/dashboard, 06-interface/direcao-visual]
status: ativo
---

# Painel

**A Home responde *"dá para gastar?"*; o Painel responde *"como a minha vida financeira está
andando?"*.** É a tela de sentar com calma: meses lado a lado, o ano inteiro, para onde o
dinheiro foi e se o patrimônio cresce. O que a Home corta de propósito — histórico, comparação
entre meses — mora aqui (`docs/06-interface/dashboard.md`).

O critério que corta: **um bloco fica no Painel se ele só faz sentido com mais de um mês na
tela.** O mês corrente sozinho é da Home.

Todos os números vêm de **uma requisição só** (`GET .../relatorios/painel`,
`docs/04-api/endpoints-relatorios.md`), pelo mesmo motivo da Home: duas metades de tela
discordando é pior que a tela demorar.

## Em que mês o gasto conta

**No mês em que o dinheiro sai**, que é o eixo *por fatura* do `docs/02-dominio/lancamento.md`:
a compra no crédito conta no mês de vencimento da fatura em que entrou; o resto conta pela
`dataEfeito`. **É o mesmo critério da Home** — o mês corrente no Painel e na Home dá o mesmo
número, e o `RelatorioPainelIT` confere isso.

## O período e o foco

O seletor tem três modos: **`MÊS`**, **`ANO`** e **`12 MESES`** (o padrão: os doze que terminam no
mês corrente), e `◀ ▶` andam o período inteiro. Dentro do período há sempre **um mês em foco**
— o último **fechado**, até o usuário clicar em outro na evolução. Quando o período termina no
mês corrente, o foco começa no anterior: comparar um mês de sete dias com a média de meses
inteiros pintaria toda categoria de −100%, e a primeira leitura da tela seria falsa. Clicar no
mês corrente continua possível, e o bloco avisa que ele está em curso. O foco decide a comparação com a média;
o resto mostra o período.

No modo `MÊS` o período é o próprio foco, e os blocos de série mostram um ponto só — o que é
honesto, não vazio.

## A ordem, e por que ela é essa

| # | Bloco | Responde |
|---|---|---|
| 1 | **O período em números** | Entrou, saiu, guardou e sobrou no período; patrimônio no fim e quanto ele andou |
| 2 | **Evolução mês a mês** | Em que mês a vida apertou ou folgou |
| 3 | **Patrimônio no tempo** | Se estou ficando mais rico ou mais pobre |
| 4 | **Categorias no período** | Para onde o dinheiro foi, somado |
| 5 | **Foco contra a média** | O que o mês em foco fez de diferente do normal |
| 6 | **Categoria × mês** | Qual categoria disparou em qual mês |
| 7 | **Maiores gastos** | Os lançamentos que pesaram |

Desce do **resumo** (1) para a **forma no tempo** (2 e 3), depois para o **onde** (4), o
**porquê** do mês em foco (5, ao lado do 4 na tela larga), o **onde no tempo** (6) e termina nos
lançamentos (7).

## 1. O período em números

Quatro números: `ENTROU`, `SAIU`, `SOBROU` (entrou − saiu, com o `GUARDOU` embaixo — não é
gasto, e por isso não sai do sobrou) e o **patrimônio no fim do período**, com a variação desde
o último dia antes dele. As cores são as de sinal: entrada em lima, saída em rosa; o patrimônio
é tinta, como na Home.

## 2. Evolução mês a mês

Um par de barras por mês — **entrou** (lima) e **saiu** (rosa) — com uma marca do **guardou**.
A escala é a do maior valor do período. Clicar num mês **muda o foco**. O mês em foco tem o
rótulo em ácido; o mês corrente, ainda em andamento, diz isso no rótulo (`DEZ · EM CURSO`):
compará-lo com um mês fechado sem aviso faria todo mês corrente parecer bom.

## 3. Patrimônio no tempo

Uma linha do **patrimônio** no último dia de cada mês, e duas finas: **em caixa** (ciano) e
**guardado** (lima). Os três são os mesmos números da Home — saldo realizado até aquele dia,
pela mesma consulta (`docs/02-dominio/conta.md`) —, então o último ponto do mês corrente é o
patrimônio de hoje. **Não há ponto no futuro**: o Painel não projeta.

## 4. Categorias no período

Uma barra por **raiz**, como na Home: proporcional à maior, decrescente, valor, lançamentos e
fatia do total. **Clicar na raiz abre as filhas** ali mesmo; a seta da linha leva ao Extrato
filtrado pela categoria e pelo período. "Sem categoria" aparece, em cinza, pelo mesmo motivo da
Home. **Categoria negativa** (estorno maior que o gasto no período) mostra o sinal e não tem
barra.

## 5. Foco contra a média

Para o mês em foco, cada raiz com o gasto do mês, a **média dos 12 meses anteriores** e a
diferença em R$ e em %, ordenadas pela **maior diferença em R$** — a de 300% sobre R$ 10 importa
menos que a de 20% sobre R$ 2.000.

**A média conta só os meses desde o primeiro lançamento do ambiente**, e mês sem gasto nesse
intervalo vale zero. **Com menos de 3 meses de histórico o bloco não compara**, e diz por quê:
uma média de um mês é o próprio mês, e o sistema não inventa número (regra 7 do `CLAUDE.md`).
O cálculo é do domínio (`ComparacaoComAMedia`), não da tela.

## 6. Categoria × mês

Uma tabela: raízes nas linhas, meses nas colunas, total à direita. **A intensidade da célula é
relativa à própria linha**: a célula mais forte é o pior mês *daquela* categoria. Com escala
única, uma categoria pequena ficaria apagada inteira, e a pergunta do bloco — *qual categoria
disparou* — é sobre cada linha contra ela mesma. A cor é a de identidade da categoria. Clicar
numa célula leva ao Extrato com a categoria e o mês.

**Clicar na raiz abre as filhas** logo abaixo dela, com os mesmos meses e o total, na cor da
raiz. A intensidade de cada filha também é relativa à própria linha. Gasto lançado direto na
raiz aparece como **"Direto em <raiz>"**, sem link: o filtro do Extrato pela raiz traz a raiz
inteira, e o número da célula não bateria com a lista.

## 7. Maiores gastos

Os **10 maiores** lançamentos de saída do período, fora categoria de sistema, com data, conta,
categoria e valor. Cada linha abre o detalhe no Extrato.

## O que o Painel nunca faz

| Não faz | Por quê |
|---|---|
| Projetar ou extrapolar | Ele mostra o que aconteceu. O previsto é da Home (`O que vem por aí`) |
| Contar o mesmo mês diferente da Home | Uma regra de competência, uma implementação (`CompetenciaDoGasto`) |
| Recalcular no JavaScript | Toda soma, média e variação vem do servidor |
| Mostrar pizza | Comparar ângulo é pior que comparar barra |
| Somar dois ambientes | O isolamento é do modelo (`ADR-0002`) |
| Gráfico de biblioteca | SVG desenhado à mão: nenhuma dependência nova sem ADR (regra 3) |
