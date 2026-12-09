---
id: 01-arquitetura/decisoes/ADR-0020-pagamento-da-importacao-e-o-que-entrou
titulo: "ADR-0020: o pagamento da fatura importada é o que entrou, não o total do arquivo"
dono: por que a importacao da fatura classifica antes de lancar, por que o pagamento da fatura criada e calculado e por que a reimportacao paga o complemento
ler-junto: [01-arquitetura/decisoes/ADR-0019-importacao-escreve-no-passado-do-cartao, 02-dominio/importacao-conciliacao]
status: ativo
---

# ADR-0020: o pagamento da fatura importada é o que entrou, não o total do arquivo

- **Status:** aceita. **Substitui uma parte da decisão 2 do `ADR-0019`**, a que dizia que o
  pagamento da fatura criada leva "conta, dia e valor que o usuário confirma". Conta e dia
  continuam com o usuário, mas o valor passa a ser calculado. O resto do `ADR-0019` continua
  valendo por inteiro
- **Data:** 2026-12-08
- **Afeta:** `02-dominio/importacao-conciliacao`, `04-api/endpoints-importacoes`,
  `06-interface/importacao`, `03-dados/catalogo-tabelas-da-importacao`

## Contexto

A importação da fatura salvava em lotes, e o primeiro lote numa fatura a criar levava o
pagamento junto, com o valor sugerido pelo **total do arquivo**. Na prática, quem salvava duas
linhas e parava ficava com uma fatura de R$ 11 em compras e um pagamento de R$ 4 mil saindo da
conta corrente. O total do arquivo também não serve quando o usuário decide não trazer alguma
linha (uma cobrança que ele contesta, por exemplo). E o servidor não guardava o ignorado, então
reler a fatura em andamento, que é o caso normal, trazia de volta o que já tinha sido descartado.

## Decisão

**1. Classificar não lança.** A escolha de cada linha (categoria, ignorada, descrição) fica num
**rascunho no servidor**, pela `chave` da linha. Ele sobrevive a fechar a página e a reler o
arquivo.

**2. Efetivar lança tudo de uma vez**, numa transação só: a linha classificada entra com a
categoria, a não classificada entra sem categoria (pendência) e a ignorada fica gravada como
origem ignorada, sem lançamento.

**3. O pagamento da fatura criada é o a pagar dela depois dos lançamentos.** O usuário informa
conta e dia. O valor sai da soma do que entrou. A fatura do sistema pode divergir da do banco
pelos ignorados, e isso é decisão do usuário.

**4. A fatura que já estava quitada recebe um pagamento complementar** quando a reimportação
traz linhas novas: o novo a pagar, na conta e no dia do último pagamento dela, sem perguntar.

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **Manter os lotes e só recalcular o pagamento a cada lote** | Cada lote mexeria num pagamento que já saiu da conta. E a fatura continuaria pela metade entre um lote e outro |
| **Rascunho só no navegador** | Não volta em outro aparelho, e limpar os dados do navegador perde a classificação. O usuário escolheu o servidor |
| **Identidade do arquivo inteiro** (hash do OFX) | O banco gera o arquivo de novo a cada download, e a fatura em andamento cresce. A chave por linha já existia e já resolvia a releitura |
| **Linha nova numa fatura quitada sem pagamento** | O encerramento acharia saldo numa fatura vencida e rolaria a dívida para a `ABERTA` (`ADR-0005`) |
| **Perguntar conta e dia do complemento** | O pagamento real já aconteceu na conta do pagamento anterior. Perguntar de novo seria pedir ao usuário o que o sistema já sabe |

## Consequências

- **Ganhamos:** a fatura criada nunca fica com pagamento maior do que o que entrou; nada é
  lançado pela metade; o ignorado não volta; a linha sem categoria cai em Pendências, onde o
  usuário já resolve as outras.
- **Perdemos:** o servidor passa a guardar uma escolha por linha antes de efetivar (uma tabela
  nova), e "o servidor não guarda item" ganha uma exceção nomeada, a fatura por OFX.
- **Passa a ser proibido:** a fatura criada pela importação receber um valor de pagamento
  digitado; a importação lançar linha da fatura fora da efetivação.
- **Revisitar se:** o usuário quiser registrar que pagou ao banco mais do que entrou no sistema
  (a diferença dos ignorados), o que pediria um lançamento de ajuste, e não um pagamento maior.
