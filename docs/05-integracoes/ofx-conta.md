---
id: 05-integracoes/ofx-conta
titulo: Importacao OFX de conta corrente
dono: como o OFX de extrato de conta entra, os perfis de extrato, a limpeza da descricao, o meio deduzido, o rendimento, o saldo inicial calculado e a chave de cada linha
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/ofx, 06-interface/importacao, 01-arquitetura/decisoes/ADR-0021-linha-do-extrato-se-vincula-e-o-arquivo-redefine-a-abertura]
status: ativo
---

# Importação OFX de conta corrente

Integração **de entrada**, por arquivo. O usuário escolhe o tipo **Extrato de conta (OFX)**, a
**conta** (`CORRENTE`, própria ou compartilhada) e o **banco** que emitiu, e sobe o arquivo. O
sistema lê em memória e devolve uma linha por transação, com a sugestão do que ela já é no
sistema. O que cada linha pode virar é de `docs/02-dominio/importacao-conciliacao.md`.

O leitor de bytes é **o mesmo da fatura** (`docs/05-integracoes/ofx.md`): SGML e XML, codificação,
data e valor. Aqui fica só o que o extrato tem de diferente.

## O que entra

| Aspecto | Decisão |
|---|---|
| Conta | Só `CORRENTE` e ativa. Outra dá `CONTA_NAO_E_CORRENTE` |
| Mensagem | `BANKMSGSRSV1/STMTRS`. Arquivo com `CREDITCARDMSGSRSV1` é fatura: `DOCUMENTO_DE_OUTRO_TIPO` |
| Validação na borda | A da fatura (até 1 MB, cabeçalho de OFX, ao menos um `STMTTRN`), mais `DTSTART` e `DTEND` presentes e em ordem. Fora disso, `OFX_INVALIDO` |
| Quantidade | Um arquivo por envio, de qualquer período. Períodos que se sobrepõem não duplicam |
| O arquivo | **Não é guardado**, e nenhum OFX real entra no projeto |

**Consequência aceita:** extrato de mês sem nenhuma transação é recusado como inválido, mesmo
que traga rendimento.

## Os perfis de extrato

| Perfil | O que sabe |
|---|---|
| `NUBANK` | Tira da descrição o tipo do movimento, o documento, o banco, a agência e a conta: `Transferência enviada pelo Pix - FULANO - •••.111.222-•• - BCO X…` vira `FULANO` |
| `GENERICO` | Mantém a descrição. Se **todos** os `DEBIT` vêm positivos, inverte o sinal deles |

Nos dois, a descrição fica com até 200 caracteres, e o **documento de terceiros não é gravado** no
perfil `NUBANK`.

### O meio sai do texto

| O texto tem | Meio |
|---|---|
| `Pix` | `PIX` |
| `boleto` ou `pagamento de título` | `BOLETO` |
| começa por `débito` ou `compra` | `DEBITO` |
| começa por `transferência`, `TED` ou `DOC` | `TED` |
| nada disso | o usuário escolhe |

Se a conta não tem aquele meio ativo, o usuário também escolhe. O sistema não cria meio sozinho.

### Pagamento de fatura

Saída cujo texto começa por *pagamento de fatura* (ou variação: `pagto fatura`, `pagamento
cartão`) é um **tipo próprio** de linha. Ela nunca é gasto: casa com a fatura ou espera por ela.

## O rendimento

O Nubank não traz o rendimento da conta como transação: ele vem em `BALLIST`, no item `RENDIMENTO
LIQUIDO`. Sem ele, o saldo não fecha.

| O arquivo | O rendimento |
|---|---|
| Cobre **exatamente um mês fechado** (do dia 1 ao último) | Vira uma linha, datada em `DTEND`, com a categoria de sistema **Rendimento** |
| Qualquer outro período | Fica de fora e a tela mostra o valor. *(O valor é do período inteiro: dois arquivos sobrepostos somariam o mesmo rendimento duas vezes)* |

## O saldo inicial

O OFX não traz o saldo do começo. Ele é calculado:

```
saldo inicial = LEDGERBAL − soma das transações − rendimento
```

Só vale quando `DTASOF` é igual a `DTEND`. Há banco que informa o saldo do **dia da exportação**,
que não é o do fim do período. Nesse caso não há saldo inicial, proposta de abertura nem
conferência.

**A conferência é informativa, nunca bloqueia.** É diferente da fatura, em que a soma que não
fecha recusa o arquivo: aqui a diferença tem causa legítima (linha ignorada, linha para depois,
mês que falta).

## A chave de cada linha

| Linha | A chave é o hash de |
|---|---|
| Transação | conta + data + valor com sinal + texto original normalizado + **ocorrência** |
| Rendimento | conta + mês |

A **ocorrência** numera linhas idênticas do mesmo dia: dois cafés de R$ 15 no mesmo lugar são a 1
e a 2. O `FITID` não entra, pelo motivo já dito em `docs/05-integracoes/ofx.md`. A descrição
editada também não: editar não fura a proteção.

## Exemplo fictício

Novembro começa com R$ 5.000,00. O arquivo traz `+3000.00`, `-42.50` e `-1200.00` (pagamento de
fatura), rendimento de `33.13` e `BALAMT` de `6790.63`:

`679063 − (300000 − 4250 − 120000) − 3313 = 500000`. O saldo inicial calculado é R$ 5.000,00.

## Como se testa

| Camada | O que cobre |
|---|---|
| Unidade | Conta × cartão, rendimento, limpeza da descrição, meio, chave de linhas iguais, distribuição dos casamentos |
| Integração (Postgres real) | Reler e sobrepor sem duplicar; casar holerite, boleto e fatura; transferência dos dois lados; abertura; exclusão; isolamento |
| Arquivo real | **Teste manual** pela tela, com os arquivos fora do projeto |

Todo OFX de teste é fictício e escrito dentro do teste.

## O que vai para o log

O mesmo da fatura: perfil, período, quantas transações e o código da recusa. Nunca `ACCTID`,
texto de transação nem valor.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Como os bytes viram transações | `05-integracoes/ofx` |
| O que cada linha vira, com o que casa e quando a abertura muda | `02-dominio/importacao-conciliacao` |
| A tela | `06-interface/importacao-extrato` |
| O contrato dos endpoints | `04-api/endpoints-importacoes-extrato` |
