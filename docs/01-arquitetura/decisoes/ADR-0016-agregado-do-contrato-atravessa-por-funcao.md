---
id: 01-arquitetura/decisoes/ADR-0016-agregado-do-contrato-atravessa-por-funcao
titulo: "ADR-0016: o agregado do contrato de cartão atravessa por função, a linha não"
dono: como quem recebe um cartão emprestado ve os numeros do contrato inteiro e liquida a fatura sem enxergar nem alterar o lancamento dos outros
ler-junto: [01-arquitetura/decisoes/ADR-0013-rotina-enxerga-ambientes-por-funcao, 01-arquitetura/decisoes/ADR-0015-gestao-de-acesso-por-funcao, 02-dominio/compartilhamento]
status: ativo
---

# ADR-0016: o agregado do contrato de cartão atravessa por função, a linha não

- **Status:** aceita · abre uma exceção estreita no "proibido" do `ADR-0013`
- **Data:** 2026-10-04
- **Afeta:** `02-dominio/compartilhamento`, `02-dominio/fatura-cartao`, `03-dados/catalogo-tabelas-do-cartao`, `ADR-0013`

## Contexto

Quem recebe **um** cartão de um contrato precisa ver o limite consumido e o `a pagar` da fatura —
os dois são do contrato inteiro, e pagar sem eles é pagar às cegas. Mas ele **não** pode ver as
compras dos outros cartões do contrato (`docs/02-dominio/compartilhamento.md`), e o RLS só
entrega linha: ou o destino lê todas, ou a soma sai errada.

O encerramento tem o mesmo nó do lado da escrita. Quitar a fatura liquida **todos** os
lançamentos dela, de qualquer ambiente, e o RLS só deixa cada ambiente alterar o que lançou: a
compra do destino ficaria `PROVISIONADO` para sempre, e a rotina tentaria encerrar a fatura todo
dia.

## Decisão

**Três funções `SECURITY DEFINER`, e nenhuma política nova para a aplicação:**

| Função | Devolve | Filtro próprio |
|---|---|---|
| `totais_das_faturas(ids)` | Total, pago, rolado, agendado e quantos provisionados, **por fatura** | Só as faturas que quem chama enxerga pelo RLS de `fatura` — a dele, ou a de um contrato de que ele recebeu um cartão |
| `saldo_do_contrato_de_cartao(conta, até)` | Um número: o saldo da conta `CARTAO` | Só se a conta é `CARTAO` e quem chama a enxerga |
| `liquidar_provisionados_da_fatura(fatura)` | Quantos lançamentos liquidou | Só fatura visível, `FECHADA` e com `a pagar` zerado — é a regra do encerramento, repetida no banco |

Para as funções enxergarem e alterarem o que o RLS esconde, o papel dono ganha duas políticas em
`lancamento`, escritas **para ele** (`TO`), no molde do `ADR-0015`: `SELECT` sem filtro, e
`UPDATE` que só passa `PROVISIONADO` para `REALIZADO` em lançamento de fatura.

**Toda leitura dos números da fatura passa pela função**, inclusive a da origem, que enxergaria a
soma sozinha: duas contas para o mesmo número divergem, e a primeira a divergir seria a da
rotina.

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| Dar ao destino `SELECT` em todo lançamento do contrato, e filtrar na aplicação | A linha do outro cartão passaria a sair do banco para o destino, e a segunda camada do `ADR-0002` deixaria de valer justo onde a regra diz *não vê* |
| Guardar o total e o consumo em coluna | O valor da fatura nunca é armazenado (`docs/02-dominio/fatura-cartao.md`). Coluna de total é a mesma conta feita em dois lugares |
| Mostrar ao destino só a soma do cartão dele | O `a pagar` e o limite **são** do contrato. Mostrar a soma parcial como se fosse o número da fatura é mentir na tela |
| Deixar a rotina liquidar a compra do destino no dia seguinte | A rotina roda no contexto da origem e esbarra no mesmo RLS: nunca liquidaria |

## Consequências

- **Ganhamos:** o destino vê o número verdadeiro do contrato sem ver uma única linha alheia, e a
  quitação de qualquer ambiente encerra a fatura de todos.
- **Perdemos:** o papel dono passa a ler **todo** lançamento, e a alterar a situação de qualquer
  lançamento de fatura. Só as funções assumem esse papel, mas cada função nova sobre `lancamento`
  precisa trazer o próprio filtro.
- **Passa a ser proibido:** função `SECURITY DEFINER` que devolva **linha** de lançamento; e
  função que devolva agregado de outra coisa que não um contrato de cartão visível a quem chama.
  O "proibido" do `ADR-0013` continua valendo fora dessas duas.
- **Revisitar se:** aparecer o cartão adicional com dono (`docs/02-dominio/meio-de-pagamento.md`)
  — a parte dele é agregado de um meio, e pode querer a mesma porta.
