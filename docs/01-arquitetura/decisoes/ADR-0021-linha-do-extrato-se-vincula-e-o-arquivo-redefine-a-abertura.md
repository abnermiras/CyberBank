---
id: 01-arquitetura/decisoes/ADR-0021-linha-do-extrato-se-vincula-e-o-arquivo-redefine-a-abertura
titulo: "ADR-0021: a linha do extrato se vincula a lançamentos, e o arquivo redefine a abertura"
dono: por que a linha do extrato tem tabela propria com varios lancamentos, e por que importar o passado muda a abertura da conta
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/ofx-conta, 02-dominio/conta]
status: ativo
---

# ADR-0021: a linha do extrato se vincula a lançamentos, e o arquivo redefine a abertura

- **Status:** aceita
- **Data:** 2026-12-13
- **Afeta:** `02-dominio/importacao-conciliacao`, `02-dominio/conta`, `05-integracoes/ofx-conta`,
  `03-dados/catalogo-tabelas-da-importacao`

## Contexto

O extrato da conta repete fatos que o sistema já tem: o salário (holerite), o boleto (várias
linhas), o pagamento de fatura e o outro lado de uma transferência. Uma linha do extrato pode
corresponder a **vários** lançamentos, e esses lançamentos já têm a origem deles em
`origem_de_importacao`, que aceita uma só por lançamento.

Há também o saldo. A conta foi aberta com o saldo do dia do cadastro. Importar meses anteriores
somaria o passado em cima de um saldo que já o inclui.

## Decisão

**1. A linha do extrato tem tabela própria e se vincula a N lançamentos.** Casar só grava o
vínculo: não cria, não move e não reescreve lançamento. Linha não ignorada e sem vínculo está
aberta, e por isso excluir o lançamento a devolve ao grid.

**2. O arquivo que começa antes da abertura da conta redefine a abertura**, para a véspera do
período, com o saldo que o banco tinha. Vale também para o que começa no dia seguinte a ela. A
tela mostra o antes e o depois, e o usuário pode recusar.

**3. A conferência de saldo informa e não bloqueia.**

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **Segunda origem em `origem_de_importacao`** | Derrubaria a unicidade por lançamento, que é o que protege o boleto, o holerite e a fatura |
| **Lançar tudo e apagar os repetidos depois** | O usuário veria o saldo errado até limpar, e a limpeza seria manual |
| **Não mexer na abertura e recusar o passado** | O histórico é metade do motivo de importar |
| **Lançamento de ajuste no lugar de redefinir** | Criaria um movimento que nunca aconteceu, e cada arquivo mais antigo pediria outro |
| **Bloquear quando o saldo não fecha** | Ignorar uma linha é decisão legítima, e ela sozinha já abre diferença |

## Consequências

- **Ganhamos:** o extrato não duplica o que já foi lançado; a ordem dos arquivos não importa; o
  saldo do sistema pode ser comparado com o do banco mês a mês.
- **Perdemos:** a abertura deixa de ser fixa depois do cadastro. Cada mudança fica no Diário.
- **Passa a ser proibido:** pagamento de fatura do extrato virar gasto; casar alterando o
  lançamento.
- **Revisitar se:** aparecer banco cujo arquivo não traga o saldo do fim do período e o usuário
  precisar da conferência.
