---
id: 04-api/endpoints-relatorios
titulo: Endpoints de relatorios
dono: contrato dos endpoints de agregacao e relatorio
ler-junto: [04-api/convencoes, 06-interface/dashboard, 02-dominio/lancamento]
status: ativo
---

# Endpoints de relatórios

Família do ambiente, sob `/api/v1/ambientes/{ambienteId}/relatorios`. A regra de **o que conta
como gasto** é de `docs/02-dominio/lancamento.md` e `docs/02-dominio/conta.md`; aqui está o
contrato.

| Rota | O que responde |
|---|---|
| `GET .../relatorios/resumo` | Tudo o que a Home mostra de um mês, numa requisição |
| `GET .../relatorios/painel` | Tudo o que o Painel mostra de um período, numa requisição |

**Um endpoint, não seis.** A Home é um cockpit: ela precisa dos números *juntos* e na mesma
foto do banco. Seis requisições dariam seis fotos, e num app de dinheiro duas metades de tela
discordando é pior que a tela demorar.

## `GET /api/v1/ambientes/{ambienteId}/relatorios/resumo`

| Parâmetro | Valor | Para quê |
|---|---|---|
| `mes` | `AAAA-MM` (padrão: o mês corrente) | O mês do relatório. Mês no futuro é aceito: ele mostra o que já está previsto |

```
GET /api/v1/ambientes/1/relatorios/resumo?mes=2026-09

200 OK
{
  "mes": "2026-09",
  "primeiroDia": "2026-09-01",
  "ultimoDia": "2026-09-30",
  "hoje": "2026-09-17",
  "diasAteOFimDoMes": 13,

  "emCaixaCentavos": 1093600,
  "guardadoCentavos": 1342400,
  "patrimonioCentavos": 2524000,
  "sobraAteOFimDoMesCentavos": 830000,
  "aPagarCentavos": 320000,
  "faturasAPagarCentavos": 161060,
  "aReceberCentavos": 56400,

  "entrouNoMesCentavos": 1123600,
  "saiuNoMesCentavos": 430000,
  "guardadoNoMesCentavos": 100000,
  "pendencias": 4,

  "gastoPorCategoria": [
    { "categoriaId": 12, "nome": "Moradia", "cor": "AZUL",
      "totalCentavos": 210000, "lancamentos": 3 },
    { "categoriaId": null, "nome": null, "cor": null,
      "totalCentavos": 12000, "lancamentos": 1 }
  ],

  "proximos": [
    { "id": 22, "dataEfeito": "2026-09-20", "descricao": "Aluguel", "sentido": "SAIDA",
      "valorCentavos": 180000, "contaId": 1, "categoriaId": 12 }
  ]
}
```

### Os números

| Campo | Como é |
|---|---|
| `emCaixaCentavos`, `guardadoCentavos`, `patrimonioCentavos` | Os mesmos de `GET /contas`, e pela mesma consulta: eles vêm juntos aqui para a Home não precisar de duas requisições para os quatro números do topo |
| `sobraAteOFimDoMesCentavos` | Saldo **projetado** das contas de caixa até `ultimoDia`: o realizado mais tudo que ainda cai. É `emCaixa + aReceber − aPagar − faturasAPagar` |
| `aPagarCentavos`, `aReceberCentavos` | Os `PREVISTO` de **hoje até `ultimoDia`**, em conta de caixa. É o que sustenta a aritmética da sobra |
| `faturasAPagarCentavos` | O `a pagar` das faturas que **vencem na janela**, menos o que já tem pagamento agendado. Entra por **consulta**, não por lançamento: o sistema não cria pagamento previsto de fatura, porque não sabe de qual conta nem em que dia você vai pagar. E o desconto do agendado é o que impede a mesma dívida de ser contada duas vezes — o pagamento marcado já está no `aPagar` (`docs/02-dominio/conta.md`) |
| `entrouNoMesCentavos`, `saiuNoMesCentavos` | O que **aconteceu** no mês (`situacao != PREVISTO`), líquido de estorno, em conta de fluxo de caixa |
| `guardadoNoMesCentavos` | Transferência que **entrou** numa conta fora do fluxo de caixa: o aporte. Não é gasto, e por isso não está em `gastoPorCategoria` |
| `pendencias` | Quantos lançamentos do ambiente estão **sem categoria**. É a contagem inteira, não a da página |
| `gastoPorCategoria` | Uma linha por **raiz**, decrescente pelo total. `categoriaId: null` é o que ainda não tem categoria |
| `proximos` | Até **8** `PREVISTO` de hoje até `ultimoDia`, em ordem de `dataEfeito`. **Sem cursor**: a pergunta é sobre um horizonte, e o horizonte fecha |

**Só conta de caixa, nos quatro primeiros.** O vale-refeição fica fora: aquele saldo só compra
uma coisa (`docs/02-dominio/conta.md`), e somá-lo à sobra faria a tela prometer um dinheiro
que não paga o aluguel.

### As quatro regras do gasto

As mesmas que o protótipo já executava, e que agora valem no servidor:

1. **Quem manda é o sentido da categoria, não o do lançamento.** O estorno herda a categoria do
   original e chega como `ENTRADA` numa categoria de `SAIDA` — e **abate** o mês em que
   aconteceu. Sem isso, quem compra e devolve continua vendo o gasto cheio.
2. **Categoria de sistema não entra.** É um predicado, não uma lista de exceções: saldo de
   abertura, rendimento e pagamento de fatura não são gasto da vida.
3. **Só conta com `entraNoFluxoDeCaixa`.** É o campo que responde *"isso é gasto da vida?"* —
   nunca o tipo da conta (`docs/04-api/endpoints-contas.md`).
4. **Agrupa pela raiz.** Subcategoria soma na mãe; quem quer o detalhe abre o Extrato.

**Lançamento sem categoria entra como `categoriaId: null`** quando é `SAIDA`. O dinheiro saiu:
escondê-lo faria a soma das barras ser menor que o mês, e a tela mentiria por omissão.

**O mês é o do eixo por fatura** (`docs/02-dominio/lancamento.md`): a compra no crédito conta
no mês de vencimento da fatura em que entrou, e o resto pela `dataEfeito`. Vale para
`gastoPorCategoria`, `entrouNoMesCentavos`, `saiuNoMesCentavos` e `guardadoNoMesCentavos` — e é
a mesma regra, pela mesma implementação, do `/painel`. **Não há seletor de eixo**: o
*por compra* continua sendo uma leitura válida do domínio, mas nenhuma tela pediu.

| Erro | Quando |
|---|---|
| `NAO_AUTENTICADO` (401) | Sem sessão |
| `NAO_ENCONTRADO` (404) | Ambiente inexistente **ou sem acesso** |
| `VALIDACAO` (422) | `mes` fora do formato `AAAA-MM` |

## `GET /api/v1/ambientes/{ambienteId}/relatorios/painel`

O Painel (`docs/06-interface/painel.md`): um período de meses inteiros e um mês em foco.

| Parâmetro | Valor | Para quê |
|---|---|---|
| `de` | `AAAA-MM` (padrão: 11 meses antes de `ate`) | Primeiro mês do período |
| `ate` | `AAAA-MM` (padrão: o mês corrente) | Último mês do período |
| `foco` | `AAAA-MM` (padrão: `ate`, ou o mês anterior a ele quando `ate` é o mês corrente e o período tem mais de um mês) | O mês da comparação com a média. Precisa estar no período |

```
GET /api/v1/ambientes/1/relatorios/painel?de=2026-10&ate=2026-12

200 OK
{
  "de": "2026-10", "ate": "2026-12", "foco": "2026-11", "hoje": "2026-12-07",

  "totais": { "entrouCentavos": 3370800, "saiuCentavos": 2410000,
              "guardouCentavos": 300000, "sobrouCentavos": 960800,
              "patrimonioNoInicioCentavos": 2300000, "patrimonioNoFimCentavos": 2524000,
              "patrimonioVariacaoCentavos": 224000 },

  "meses": [
    { "mes": "2026-10", "emCurso": false,
      "entrouCentavos": 1123600, "saiuCentavos": 830000, "guardouCentavos": 100000,
      "sobrouCentavos": 293600,
      "emCaixaNoFimCentavos": 1093600, "guardadoNoFimCentavos": 1342400,
      "patrimonioNoFimCentavos": 2436000 }
  ],

  "categorias": [
    { "categoriaId": 12, "nome": "Moradia", "cor": "AZUL",
      "totalCentavos": 630000, "lancamentos": 9,
      "porMes": [210000, 210000, 210000],
      "filhas": [
        { "categoriaId": 13, "nome": "Aluguel", "cor": "AZUL",
          "totalCentavos": 540000, "lancamentos": 3, "porMes": [180000, 180000, 180000] }
      ] },
    { "categoriaId": null, "nome": null, "cor": null,
      "totalCentavos": 12000, "lancamentos": 1, "porMes": [0, 0, 12000], "filhas": [] }
  ],

  "comparacao": {
    "foco": "2026-11", "mesesNaMedia": 1, "compara": false,
    "linhas": []
  },

  "maiores": [
    { "id": 88, "dataEvento": "2026-11-28", "descricao": "Geladeira 1/10", "contaId": 4,
      "categoriaId": 31, "valorCentavos": 50000, "competencia": "2026-12" }
  ]
}
```

| Campo | Como é |
|---|---|
| `meses` | Um por mês do período, em ordem. `emCurso` é o mês corrente. `sobrouCentavos` = entrou − saiu |
| `entrou`, `saiu`, `guardou` | As mesmas regras do `/resumo`, mês a mês, pelo eixo por fatura |
| `emCaixaNoFim`, `guardadoNoFim`, `patrimonioNoFim` | Saldo **realizado** no último dia do mês — ou hoje, no mês corrente —, pela mesma consulta de `GET /contas`. Mês no futuro não tem saldo: vem `null` |
| `totais` | A soma dos meses; `patrimonioNoInicio` é o do último dia antes do período, `patrimonioNoFim` o do último mês que tem saldo, e `patrimonioVariacao` a diferença — `null` se faltar um dos dois |
| `categorias` | Uma linha por raiz, decrescente pelo total do período, com `porMes` alinhado a `meses` e as filhas que tiveram movimento. Raiz **sem movimento em nenhum mês** some; a que zerou no total mas mexeu num mês fica, porque a matriz mostra o mês. Total negativo é possível (estorno). Quando a raiz tem filhas, o que caiu direto nela vem como mais uma linha com o `categoriaId` dela — senão as filhas não somam a raiz |
| `comparacao` | Por raiz, o gasto do `foco` contra a média dos 12 meses anteriores (`ComparacaoComAMedia`). `mesesNaMedia` conta só desde o primeiro lançamento do ambiente; com menos de 3, `compara: false` e `linhas` vazia |
| `comparacao.linhas[]` | `{ categoriaId, nome, cor, noMesCentavos, mediaCentavos, diferencaCentavos, diferencaPercentual }`, pela maior `|diferencaCentavos|`. `diferencaPercentual` é `null` com média zero |
| `maiores` | Até **10** lançamentos `SAIDA` do período, fora categoria de sistema, pelo maior valor. `competencia` é o mês em que ele conta |

| Erro | Quando |
|---|---|
| `NAO_AUTENTICADO` (401) | Sem sessão |
| `NAO_ENCONTRADO` (404) | Ambiente inexistente **ou sem acesso** |
| `VALIDACAO` (422) | Mês fora do formato `AAAA-MM`, `de` depois de `ate`, período maior que **36 meses**, ou `foco` fora do período |

**O teto de 36 meses** existe porque o patrimônio no tempo é uma consulta de saldo por mês, e o
servidor é um Pi. Três anos cobrem a pergunta *"estou melhor do que antes?"*.

## O que ainda não existe

Orçamento consumido (`docs/02-dominio/orcamento.md`, stub) e o eixo *por compra* em tela.
