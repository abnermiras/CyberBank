---
id: 02-dominio/importacao-conciliacao
titulo: Importacao e conciliacao
dono: como fontes externas viram lancamentos sem duplicar
ler-junto: [05-integracoes/boleto-condominio, 05-integracoes/ofx, 02-dominio/lancamento, 06-interface/importacao]
status: rascunho
---

# Importação e conciliação

**Importar** é o usuário entregar um **arquivo** e o sistema propor os lançamentos que leu
nele. Nada vira lançamento sozinho: o sistema **lê e propõe**, o usuário **escolhe, categoriza
e salva**. É diferente de **capturar** (notificação, voz), que não passa por arquivo
(`docs/00-produto/glossario.md`).

**Ainda não há código.** Este doc fixa o modelo para o desenvolvimento começar por ele.

## Fontes

| Fonte | Formato | O que vira lançamento | Doc da borda | Estado |
|---|---|---|---|---|
| Boleto de condomínio | PDF digital (texto selecionável) | cada linha da **composição da cobrança** | `05-integracoes/boleto-condominio` | **primeira a construir** |
| Extrato do banco | OFX | cada transação, **menos** o pagamento de boleto já importado | `05-integracoes/ofx` | stub — depois do boleto |

## As duas coisas que existem

| Coisa | O que é | Ambiente |
|---|---|---|
| **Importação** | Um arquivo recebido: o arquivo guardado, a fonte, quem subiu, quando, e o resultado da leitura | O ambiente ativo de quem subiu |
| **Item importado** | Uma linha que o sistema leu no arquivo: descrição, valor, data proposta | O da importação |

Um item **não é lançamento**. Ele não entra em saldo, relatório nem pendência. Só o salvar
cria lançamento.

### Situação do item

| Valor | Significa |
|---|---|
| `A_LANCAR` | Lido e ainda não decidido. É o que a tela mostra no grid |
| `LANCADO` | Virou lançamento; guarda o `lancamentoId` |
| `DESCARTADO` | O usuário disse que não vira lançamento |

**Não chame `A_LANCAR` de "pendente".** *Pendência* já é termo do glossário — lançamento sem
categoria — e as duas coisas não se misturam.

Uma importação está **concluída** quando não sobra item `A_LANCAR`. Não é campo: é consulta,
pelo mesmo motivo que a pendência é consulta (`docs/02-dominio/lancamento.md`).

### Resultado da leitura

| Valor | Significa | Itens |
|---|---|---|
| `LIDO` | Layout reconhecido e a soma das linhas bate com o valor do documento | criados |
| `LIDO_COM_DIFERENCA` | Layout reconhecido, mas a soma das linhas **não** bate | criados; a tela mostra a diferença |
| `NAO_RECONHECIDO` | O sistema não soube ler o arquivo | nenhum; o arquivo fica guardado para reprocessar |

Falha de leitura **nunca** perde o arquivo. Ele fica visível na lista de importações com o
motivo, e é reprocessado quando o leitor daquele layout existir.

## Do item ao lançamento

O usuário marca um ou mais itens e escolhe, **uma vez para o lote**, a conta e a categoria. O
salvar cria um lançamento por item marcado, numa transação só: ou entram todos, ou nenhum.

| Campo do lançamento | Valor | De onde vem |
|---|---|---|
| `ambiente` | o ambiente ativo de quem salvou | regra comum (`lancamento.md`) |
| `autor` | quem clicou em salvar | **não** quem subiu o arquivo |
| `conta` | a conta escolhida no salvar | usuário |
| `meioDePagamento` | o meio da fonte naquela conta: **`BOLETO`** para o boleto | `docs/02-dominio/meio-de-pagamento.md` |
| `sentido` | `SAIDA` | fonte |
| `valor` | o do item, em centavos | fonte |
| `descricao` | a do item | fonte |
| `dataEvento` | a data proposta do item: no boleto, o **vencimento** | fonte |
| `dataEfeito` e `situacao` | pela regra do meio. Boleto: vencimento futuro → `PREVISTO`; vencimento passado → `REALIZADO` na data do vencimento | `meio-de-pagamento.md` |
| `categoria` | a escolhida no salvar, **obrigatória** nesta tela; a escolha da subcategoria segue `docs/02-dominio/categoria.md` | usuário |

O boleto passado que não foi pago no vencimento se conserta como qualquer boleto: corrigindo o
lançamento (`meio-de-pagamento.md`). A conciliação com o OFX é o que vai trazer a data real
(abaixo).

Se a conta escolhida não tem meio `BOLETO`, o salvar é recusado e diz por quê. O sistema não
cria o meio sozinho.

## Sem duplicar

| Nível | Chave | O que acontece na repetição |
|---|---|---|
| Arquivo | `sha256` do arquivo, por ambiente | Recusado; a resposta aponta a importação que já existe |
| Documento | a **linha digitável** do boleto, por ambiente | Recusado mesmo com arquivo diferente (o mesmo boleto baixado de novo) |
| Item | o `lancamentoId` guardado no item | Item `LANCADO` não volta ao grid nem é salvo de novo |

Subir **boletos passados** é caso normal: cada um é uma importação, e as chaves acima impedem
o mesmo mês duas vezes.

## Conciliação boleto × OFX

**O boleto é o detalhe; o débito do OFX é a liquidação.** Quando o OFX trouxer o pagamento de
um boleto já importado, ele **não vira lançamento novo**. Ele se casa com a importação do
boleto e, no máximo, traz a **data real do pagamento** para os lançamentos dela.

Sem essa regra, o mesmo condomínio entra duas vezes: uma em linhas e outra no total.

Como casar (valor total, data, texto do histórico) é decisão da fase do OFX. Ver *Decisões em
aberto*.

## Invariantes

- Item importado nunca entra em saldo, relatório ou pendência.
- Todo lançamento nascido de importação tem autor humano: quem salvou.
- Um item vira no máximo um lançamento.
- O mesmo arquivo, ou o mesmo boleto, não é importado duas vezes no mesmo ambiente.
- Arquivo que não foi lido continua guardado e visível.
- O débito do OFX que paga um boleto importado não gera lançamento.

## Decisões em aberto

| Pergunta | Por que importa |
|---|---|
| Linha de **desconto** (pontualidade) ou de valor negativo na composição: vira `ENTRADA`, abate de outra linha, ou é descartada? | A soma precisa bater com o valor do boleto |
| O usuário pode **editar a descrição** do item antes de salvar? E o valor? | Valor editado quebra a conferência da soma |
| Excluir um lançamento que veio de importação devolve o item para `A_LANCAR`? | Sem isso, o item fica `LANCADO` apontando para nada |
| Excluir uma importação: pode com item já `LANCADO`? | Os lançamentos sobrevivem a ela? |
| A importação em si grava **evento** (`docs/02-dominio/evento.md`)? | Os lançamentos já gravam o evento de lançar; falta decidir se o upload também grava |
| O casamento do débito do OFX com o boleto: por valor total, por data, por texto? E o que fazer com dois boletos de mesmo valor? | É a chave de conciliação da Fase 2 |

## O que ainda não existe

Tudo. Não há tabela, migration, pacote, endpoint nem tela. Ao construir:

- tabelas novas → `docs/08-fluxos/nova-migration.md`, e entram no catálogo;
- endpoints → `docs/08-fluxos/novo-endpoint.md`, num `04-api/endpoints-importacoes.md`;
- a leitura do PDF exige **dependência nova**, e com ela um **ADR** antes do código (regra 3 do
  `CLAUDE.md`) — ver `05-integracoes/boleto-condominio.md`.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Como o PDF do boleto é lido e guardado | `05-integracoes/boleto-condominio` |
| Como o OFX é lido | `05-integracoes/ofx` |
| A tela de upload e do grid | `06-interface/importacao` |
| Campos e invariantes do lançamento | `02-dominio/lancamento` |
| A regra de datas e situação do boleto | `02-dominio/meio-de-pagamento` |
| A árvore de categorias | `02-dominio/categoria` |
