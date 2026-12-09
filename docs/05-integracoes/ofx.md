---
id: 05-integracoes/ofx
titulo: Importacao OFX
dono: como o OFX de fatura de cartao entra, o leitor generico, os perfis por banco, a conferencia, a identidade de cada linha e o mapeamento para item importado
ler-junto: [02-dominio/importacao-conciliacao, 06-interface/importacao, 01-arquitetura/decisoes/ADR-0019-importacao-escreve-no-passado-do-cartao]
status: ativo
---

# Importação OFX

Integração **de entrada**, por arquivo, pela porta da importação: o usuário escolhe o tipo
**Fatura de cartão (OFX)**, o **cartão** (a conta `CARTAO` e o meio de crédito) e o **banco** que
emitiu o arquivo, e sobe o OFX. O sistema lê em memória e devolve um **item por transação**, já
com o estado de cada uma diante do que existe no cartão. O que acontece com os itens é de
`docs/02-dominio/importacao-conciliacao.md`; onde eles caem na fatura, do `ADR-0019`.

**Só fatura de cartão nesta fase.** O OFX de extrato de conta corrente é outra fonte, com outra
conciliação (a do boleto, em `importacao-conciliacao`), e fica para depois.

**Os três usos são um fluxo só:** a fatura que acabou de fechar, a fatura **em andamento**
(reimportada quantas vezes o usuário quiser: cada leitura propõe só o que é novo) e faturas
**antigas**, para ter histórico.

## O que entra

| Aspecto | Decisão |
|---|---|
| Tipo | **Fatura de cartão (OFX)**. Fonte da origem: `OFX_CARTAO` — uma só, de qualquer banco |
| Formato | OFX **1.x (SGML, tags sem fechamento)** e **2.x (XML)**. Mensagem de cartão (`CREDITCARDMSGSRSV1/CCSTMTRS`) ou, como alguns bancos exportam o cartão, de conta (`BANKMSGSRSV1/STMTRS`) |
| Quantidade | Um arquivo por envio, uma fatura por arquivo |
| Validação na borda | Até **1 MB**; começa por `OFXHEADER:` ou `<?xml`/`<OFX>`; tem pelo menos um `STMTTRN`. Fora disso, `OFX_INVALIDO` |
| O arquivo | **Não é guardado**, como o PDF (`05-integracoes/boleto-condominio`): traz o identificador da conta e todas as compras. Nenhum OFX real entra no projeto (`.gitignore` recusa `*.ofx`) |

**O leitor é nosso, sem biblioteca** (`CLAUDE.md`, regra 3): OFX é uma lista de tags; um
tokenizador que aceita tag sem fechamento lê as duas versões. **Ele nunca resolve entidade nem
DTD** — o XML 2.x não passa por parser de XML, então não há XXE para fechar.

### A codificação

O cabeçalho mente: o Nubank declara `CHARSET:1252` e manda UTF-8. Regra: **tenta UTF-8
estrito; se falhar, o `CHARSET` do cabeçalho** (`1252` por padrão, e `ENCODING:UTF-8` do 2.x
manda UTF-8 direto).

## Mapeamento: transação → item

| Tag | Campo do item | Regra |
|---|---|---|
| `DTPOSTED` | `data` | Os 8 primeiros dígitos (`AAAAMMDD`). Hora e fuso são descartados: data de domínio é dia local (`CLAUDE.md`, regra 5) |
| `TRNAMT` | `valor` | Em centavos, **com sinal do ponto de vista da conta `CARTAO`**: compra é negativa, crédito é positivo. Ponto ou vírgula decimal |
| `MEMO`, senão `NAME` | `descricao` | Sem espaço duplicado. É o texto proposto no grid, editável |
| `TRNTYPE` | — | Só serve para o perfil acertar o sinal (abaixo) |
| `FITID` | — | **Não entra na identidade.** No Nubank o IOF usa o FITID da compra, e um débito e um crédito do mesmo pedido dividem o mesmo |
| `LEDGERBAL/BALAMT` | — | O primeiro degrau da conferência |
| `DTSTART`, `DTEND` | — | Desempate na sugestão da fatura de destino |

O valor sai do item com sinal; a tela o mostra e o salvar o converte: negativo → `SAIDA`,
positivo → `ENTRADA`.

### Pagamento e parcela

| Linha | Como o perfil reconhece | O que vira |
|---|---|---|
| **Pagamento** da fatura anterior | Crédito cujo texto bate com um padrão do perfil (`Pagamento recebido`, `PAGAMENTO`, `PGTO`, `PAG FATURA`…) | **Não é item.** Volta na leitura como informação e fica fora da soma. O pagamento é transferência, e transferência quem cria é o usuário (`02-dominio/fatura-pagamento`) |
| **Parcela** | Texto terminado num padrão `k/N`: `Parcela 3/6`, `PARC 03/06`, `PARC.03/06`, `3/6` no fim | Item com `parcela: { numero: k, de: N }` e o **texto-base** (sem o padrão e sem o separador antes dele) |

O que o perfil não reconhece é item comum. **Não há marcar pagamento à mão no grid:** mudaria a
soma depois de conferida.

## Perfis por banco

O usuário diz o banco. **Perfil é configuração, não leitor:** um banco novo é um perfil novo
de poucas linhas.

| Perfil | Sinal | Padrões |
|---|---|---|
| `NUBANK` | Compra negativa, como o arquivo traz | Pagamento: `Pagamento recebido`. Parcela: ` - Parcela k/N` |
| `GENERICO` | Compra negativa; **se a maioria dos `DEBIT` vier positiva, inverte o arquivo inteiro**, saldo junto | Os amplos da tabela acima |

Os dois tentam o `BALAMT` como total (abaixo). O genérico lê o OFX do Nubank igual ao perfil
dele, com a mesma soma e as mesmas parcelas.

## A conferência

**Nenhum item volta sem conferir**, a mesma regra do boleto e do holerite. A soma, com sinal,
das linhas que **não** são pagamento tem de bater com o total da fatura:

| Degrau | Total usado | Se não bater |
|---|---|---|
| 1 | `BALAMT`, se o arquivo traz | Vai ao degrau 2 |
| 2 | O **total digitado** pelo usuário, como o app do banco mostra | Não confere: nenhum item |

**Não conferir não é erro, é resposta:** a leitura volta com a `conferencia` — `TOTAL_NECESSARIO`
(sem `BALAMT` confiável e sem total digitado) ou `NAO_CONFERE` — a soma lida e o total, e
**nenhum item**. A tela mostra a diferença e pede o total. *(O erro de domínio carrega só o
código, `01-arquitetura/padroes-de-codigo`; a soma lida é dado que a tela precisa.)* Fatura em
andamento confere do mesmo jeito: o `BALAMT` dela é o parcial até o dia da exportação.

## A identidade de cada linha

O que impede importar a mesma linha duas vezes, inclusive quando a fatura em andamento volta
reexportada com mais linhas:

> `chave` = os primeiros 128 bits do SHA-256 de
> `contaId | data | valor com sinal | descrição normalizada | ocorrência`, em hex (32 caracteres)

| Parte | Por quê |
|---|---|
| `contaId` | O mesmo OFX num cartão e noutro não se esconde |
| `descrição normalizada` | O texto **lido**, sem acento, minúsculo, sem espaço duplicado. A editada no grid não entra: editar não fura a proteção |
| `ocorrência` | A n-ésima linha igual (mesma data, valor e texto) no arquivo: duas corridas iguais no mesmo dia são duas linhas |

**Nem FITID nem posição.** O FITID não é único (acima) e muda de banco para banco; a posição
muda quando a fatura em andamento ganha linhas.

A **compra parcelada** tem uma segunda chave, a que reconhece a mesma compra nos meses
seguintes: `compra` = os primeiros 128 bits do SHA-256 de `contaId | texto-base normalizado | N`, em hex. O valor não entra: a
primeira parcela costuma levar o centavo do arredondamento (`02-dominio/recorrencia`).

## Exemplo bruto (fictício)

Estrutura de um OFX 1.02 de cartão como o Nubank exporta, valores inventados:

```
OFXHEADER:100
DATA:OFXSGML
VERSION:102
CHARSET:1252
<OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><CURDEF>BRL
<BANKTRANLIST><DTSTART>20270211000000[-3:BRT]<DTEND>20270311000000[-3:BRT]
<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20270305000000[-3:BRT]<TRNAMT>-50.00<FITID>a1<MEMO>Padaria Central
<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20270305000000[-3:BRT]<TRNAMT>-1.75<FITID>a1<MEMO>IOF de "Loja X"
<STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20270220000000[-3:BRT]<TRNAMT>300.00<FITID>b2<MEMO>Pagamento recebido
<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20270211000000[-3:BRT]<TRNAMT>-200.00<FITID>c3<MEMO>Loja Y - Parcela 2/5
</BANKTRANLIST><LEDGERBAL><BALAMT>-251.75<DTASOF>20270311000000[-3:BRT]</LEDGERBAL>
```

Soma sem o pagamento: `−5000 − 175 − 20000 = −25175` = `BALAMT` → **conferido**. Três itens; o
pagamento de R$ 300 volta só como informação; `Loja Y` é parcela 2 de 5, texto-base `Loja Y`.

## Como se testa

| Camada | O que cobre | Com quê |
|---|---|---|
| Bytes → transações | SGML e XML, codificação, tag sem fechamento, vírgula decimal | OFX **fictício** escrito dentro do teste, como texto. Nunca arquivo `.ofx` no projeto |
| Transações → itens | Perfis, sinal invertido, pagamento, parcela, conferência nos dois degraus, chave e ocorrência | O mesmo |
| Endpoint | Borda, recusas, estados contra o que existe, idempotência | Postgres real (`ADR-0011`) e OFX fictício |
| Arquivo real | Que os OFX de verdade fecham | **Teste manual** pela tela, com os arquivos fora do projeto |

## O que vai para o log

**Uma linha**, em `INFO`: o perfil, o período (`DTSTART`–`DTEND`), quantas transações e o código
do motivo, se recusou. Nunca: `ACCTID`, texto de transação, valores.

## Pronto quando

- [x] Leitor testado com SGML e XML fictícios, UTF-8 e 1252, sinal invertido, pagamento, as
      quatro formas de parcela, soma que não bate e total digitado
- [x] Reimportar o mesmo arquivo, e a fatura em andamento com linhas novas, não duplica, com teste
- [x] Arquivo malformado, vazio ou de outro formato é recusado sem derrubar nada
- [x] Teste manual com os OFX reais de três faturas (fechada, fechada e em andamento)
- [x] Classificar sem lançar, efetivar de uma vez, ignorada gravada e pagamento só do que entrou,
      com teste (`02-dominio/importacao-conciliacao`, *classificar e efetivar*)

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Estados do item, casar com o que existe, rascunho, efetivar, origem e pagamento da importação | `02-dominio/importacao-conciliacao` |
| Em que fatura o lançamento importado nasce, fatura passada e parcelamento antes do histórico | `ADR-0019`, `02-dominio/fatura-cartao`, `02-dominio/recorrencia` |
| A tela | `06-interface/importacao` |
| O contrato dos endpoints | `04-api/endpoints-importacoes` |
