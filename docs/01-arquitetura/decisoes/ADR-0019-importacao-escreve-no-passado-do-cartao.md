---
id: 01-arquitetura/decisoes/ADR-0019-importacao-escreve-no-passado-do-cartao
titulo: "ADR-0019: a importação da fatura escreve no passado do cartão"
dono: por que o lancamento importado nasce na fatura escolhida, por que a fatura passada nasce paga e de tras para frente, e por que o parcelamento pode comecar antes do historico
ler-junto: [05-integracoes/ofx, 02-dominio/fatura-cartao, 02-dominio/fatura-pagamento, 02-dominio/recorrencia]
status: ativo
---

# ADR-0019: a importação da fatura escreve no passado do cartão

- **Status:** aceita
- **Data:** 2026-12-07
- **Afeta:** `02-dominio/fatura-cartao`, `02-dominio/recorrencia`, `02-dominio/importacao-conciliacao`, `05-integracoes/ofx`

## Contexto

O modelo do cartão foi desenhado para o **presente**: compra nova nasce na fatura `ABERTA`,
**nunca** numa `FECHADA` (a data de fechamento do sistema é palpite, o status é fato), e o
parcelamento nasce inteiro, da parcela 1 à N, na hora da compra.

A importação do OFX da fatura (`05-integracoes/ofx`) traz o contrário: **um fato do emissor
sobre um ciclo que pode já ter acabado** — a fatura que fechou ontem, ou a de oito meses atrás,
para ter histórico — e parcelas no meio do caminho (`Parcela 10/12`) de compras feitas antes de
o cartão existir no sistema. Aplicar as regras do presente jogaria todo o histórico na `ABERTA`.

## Decisão

**1. O lançamento importado nasce na fatura que o usuário confirmou**, de qualquer status. O
sistema sugere a fatura pelas datas das transações; quem confirma é o usuário. Isso **não
revoga** a regra do status: ela continua valendo para tudo que o usuário digita. A importação é
a exceção, porque ela traz o que o palpite de data não tem — o recorte que o emissor fez.

**2. A fatura do passado nasce na importação, já paga, e de trás para frente.** Quando o
arquivo é de antes da fatura mais antiga do cartão, a importação cria essa fatura `FECHADA`, com
as datas que o ciclo do cartão dá para aquele mês, e registra **na mesma transação** o pagamento
dela (conta, dia e valor que o usuário confirma). Só se cria a fatura **imediatamente anterior**
à mais antiga: o histórico entra de trás para frente, sem buraco.

**3. O parcelamento pode começar antes do histórico.** Ele ganha `primeiraParcela`: as parcelas
de 1 a `primeiraParcela − 1` aconteceram fora do sistema. A parcela `k/N` vista pela primeira vez
cria as parcelas `k..N`; importando o mês anterior, a `k−1` estende o mesmo parcelamento para
trás.

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **Importar tudo na `ABERTA`**, como compra digitada | O histórico inteiro cairia num mês só, e a fatura do sistema nunca bateria com a do banco |
| **Fatura passada sem pagamento** | O encerramento acha fatura vencida com `a pagar` e rola a dívida para a `ABERTA` no dia seguinte (`02-dominio/fatura-pagamento`): o cartão passaria a dever o histórico inteiro |
| **Inferir o pagamento do OFX seguinte** (a linha "Pagamento recebido") | Exigiria guardar estado entre duas importações, e o servidor não guarda leitura (`02-dominio/importacao-conciliacao`). E a conta de onde saiu o dinheiro nenhum OFX de cartão diz |
| **Fatura passada em qualquer ordem** | Um buraco entre a importada e a mais antiga deixaria as parcelas seguintes num mês sem fatura — criá-lo sem pagamento cai na linha de cima |
| **Criar as parcelas 1 a k−1 em faturas inventadas** | Seriam faturas que o usuário nunca importou, sem pagamento, e cairiam na rolagem pelo mesmo motivo |
| **Cada parcela como lançamento avulso** | Simples, mas o limite e a dívida não veriam as parcelas futuras, e o modelo existe justamente para elas nascerem provisionadas (`ADR-0006`) |

## Consequências

- **Ganhamos:** o histórico do cartão entra com as faturas iguais às do banco, quitadas, e as
  compras parceladas viram um parcelamento só, com as parcelas futuras na dívida.
- **Perdemos:** a frase "nenhum lançamento nasce em `FECHADA`" ganha exceção nomeada; a
  invariante da soma do parcelamento passa a contar só as parcelas que existem; e o histórico
  exige ordem (do mais novo para o mais antigo).
- **Passa a ser proibido:** criar fatura passada sem pagamento; criar fatura passada que não
  seja a imediatamente anterior à mais antiga; a importação mover lançamento que já existe de
  uma fatura para outra (ela só casa ou cria).
- **Revisitar se:** aparecer fonte que traga a conta pagadora junto com a fatura (Open Finance,
  `05-integracoes/open-finance`), o que permitiria criar o pagamento sem perguntar.
