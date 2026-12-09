---
id: 02-dominio/importacao-conciliacao
titulo: Importacao e conciliacao
dono: como fontes externas viram lancamentos sem duplicar
ler-junto: [05-integracoes/boleto-condominio, 05-integracoes/holerite, 05-integracoes/ofx, 02-dominio/lancamento, 06-interface/importacao]
status: rascunho
---

# Importação e conciliação

**Importar** é o usuário entregar um **arquivo** e o sistema propor os lançamentos que leu
nele. Nada vira lançamento sozinho: o sistema **lê e propõe**, o usuário **escolhe, categoriza
e salva**. É diferente de **capturar** (notificação, voz), que não passa por arquivo
(`docs/00-produto/glossario.md`).

**O boleto existe de ponta a ponta**: leitura, origem e salvar (pacote `importacao`, `V019`,
`docs/04-api/endpoints-importacoes.md`) e a tela (`docs/06-interface/importacao.md`). O
holerite também. A **fatura de cartão por OFX** está em construção; o OFX de extrato não começou.

## Fontes

| Fonte | Formato | O que vira lançamento | Doc da borda | Estado |
|---|---|---|---|---|
| Boleto de condomínio | PDF digital (texto selecionável) | cada linha da **composição da cobrança** que o usuário escolher | `05-integracoes/boleto-condominio` | construída |
| Holerite | PDF digital (texto selecionável) | cada linha do **quadro de vencimentos e descontos** que o usuário escolher | `05-integracoes/holerite` | em construção |
| Fatura de cartão | OFX, de qualquer banco | cada transação da fatura que o usuário escolher, **menos** o pagamento da fatura anterior, e casando com o que o cartão já tem | `05-integracoes/ofx` | em construção |
| Extrato do banco | OFX | cada transação, **menos** o pagamento de boleto já lançado | `05-integracoes/ofx` | depois da fatura |

## O que existe, e o que não existe

| Coisa | O que é | Onde vive |
|---|---|---|
| **Item importado** | Uma linha lida no arquivo: descrição, valor, data proposta, posição | **Só na resposta da leitura e na tela.** O servidor não o guarda. Exceção: na fatura por OFX, a **escolha** do usuário sobre a linha fica no rascunho (*Fatura de cartão: classificar e efetivar*) |
| **Origem** | O registro de que um lançamento nasceu de uma linha de um documento: identidade do documento + posição da linha | Tabela própria deste pacote — ver *Onde a origem mora* |

**O servidor não guarda arquivo, importação nem item.** Ler devolve os itens; salvar cria
lançamentos com origem. Entre um e outro, o estado é da tela. A fatura por OFX guarda só a
escolha de cada linha, pela `chave` dela, e nunca a linha lida. *(O arquivo não é guardado —
`05-integracoes/boleto-condominio`. Sem ele, guardar a importação seria guardar o estado de
algo que não se pode reabrir.)*

Um item **não é lançamento**: não entra em saldo, relatório nem pendência. Não chame item
ainda não lançado de "pendente" — *pendência* é lançamento sem categoria (glossário).

### O que o usuário faz com cada item

| Ação | Efeito |
|---|---|
| **Lançar** | Vira lançamento, com origem. Sai do grid |
| **Ignorar** | Sai do grid. **Nada é gravado**. Na fatura por OFX, a linha fica no grid riscada e, ao efetivar, é gravada como ignorada |

Tudo o que a composição traz vira item — inclusive linha que o leitor nunca viu, desconto e
valor negativo. Quem decide o que vira lançamento é o usuário, não uma regra por tipo de
linha.

**Consequência aceita:** no boleto e no holerite, item ignorado **volta** se o mesmo documento
for lido de novo. Lembrar o ignorado exigiria guardar estado de importação, e reler é raro. Na
fatura por OFX reler é o caso normal (a fatura em andamento volta com linhas novas), e por isso
a linha ignorada fica gravada.

## A leitura é tudo ou nada

| Resultado | Quando | O que a tela recebe |
|---|---|---|
| **Lido** | Documento do tipo escolhido, layout reconhecido, toda linha lida inteira e a soma das linhas igual ao valor do documento | Os itens ainda sem origem naquele ambiente |
| **Recusado** | Qualquer outra coisa: arquivo inválido, tipo errado, layout desconhecido, linha incompleta, soma que não bate | O motivo. **Nenhum item, nada lançado** |

O "valor do documento" é de cada fonte: no boleto, o da linha digitável; no holerite, a soma dos
totais de vencimentos e descontos (`05-integracoes/holerite`); na fatura por OFX, o total da
fatura — o do arquivo ou, se ele não confere, o que o usuário digita (`05-integracoes/ofx`).

Não existe leitura parcial nem "lido com diferença". *(Grid incompleto vira lançamento que
parece certo. A conferência da soma é o que torna seguro confiar numa extração frágil.)*

## Do item ao lançamento

A **conta** é escolhida **antes** do envio, uma vez por documento. No grid, o usuário marca
um ou mais itens e escolhe a categoria **uma vez para o lote**. O salvar cria **um lançamento
por item marcado** — nunca uma soma — numa transação só: ou entram todos, ou nenhum. Cada
lançamento grava o seu `LANCAMENTO_CRIADO` (`docs/02-dominio/evento.md`).

| Campo do lançamento | Valor | De onde vem |
|---|---|---|
| `ambiente` | o ambiente ativo de quem salvou | regra comum (`lancamento.md`) |
| `autor` | quem clicou em salvar | regra comum |
| `conta` | a escolhida antes do envio | usuário |
| `meioDePagamento` | boleto: o meio **`BOLETO`** daquela conta. Holerite: o escolhido **no lote**, entre os meios ativos da conta. Fatura: o **cartão** (meio de crédito) escolhido antes do envio | fonte ou usuário |
| `sentido` | boleto: `SAIDA`, e item de valor **negativo** vira `ENTRADA`. Holerite: o escolhido **no lote** | fonte ou usuário |
| `valor` | o do item, em centavos, sem sinal | fonte — **não editável** |
| `descricao` | o texto do grid, **editável**; por padrão, o lido no documento | usuário |
| `dataEvento` | a data proposta do item: no boleto, o **vencimento**; no holerite, a **data de pagamento**; na fatura, a **data da transação** (na parcela, a data estimada da compra — `02-dominio/recorrencia`) | fonte |
| `dataEfeito` e `situacao` | pela regra do meio. Boleto: vencimento futuro → `PREVISTO`; vencimento passado → `REALIZADO` na data do vencimento. Fatura: a do crédito, `PROVISIONADO` até a fatura encerrar | `meio-de-pagamento.md` |
| `fatura` | só na fatura por OFX: **a fatura confirmada pelo usuário**, de qualquer status (`ADR-0019`) | usuário |
| `categoria` | boleto e holerite: a escolhida no salvar, **obrigatória**. Fatura por OFX: a da classificação de cada linha, **ou nenhuma**, e a linha sem categoria vira pendência. A subcategoria segue `docs/02-dominio/categoria.md` | usuário |

O valor não se edita porque quebraria a conferência da soma. A descrição se edita, e o que o
usuário escreveu é o que fica no lançamento.

A categoria do lote tem de servir ao sentido de **cada** item. Um lote que mistura linha
positiva e negativa é recusado pela categoria, e a tela lança os dois sentidos em lotes
separados.

**No holerite o documento não diz o sentido.** Vencimento e desconto chegam iguais, como
descrição e valor positivo, e o usuário escolhe sentido, categoria e meio para o lote. O salário
entra bruto e cada desconto sai da mesma conta (`meio-de-pagamento.md`), mas quem aplica a regra
é o usuário: o sistema não sugere. O meio tem de mover conta `CORRENTE`.

Como o servidor não guarda a leitura, o salvar recebe de volta da tela a linha, a descrição e o
valor de cada item. O servidor confia nesses dados: o que eles deixam fazer é só o que o
lançamento manual já deixa, e a origem continua impedindo a mesma linha duas vezes. A
`dataEvento` é a exceção: o servidor a tira da própria identidade do documento — a linha
digitável do boleto, a data de pagamento dentro da identidade do holerite.

**De quem é o boleto não importa.** O lançamento é do ambiente e do usuário que salvaram — dá
para pagar o boleto de outra pessoa. A leitura não confere pagador nem CPF.

A tela só oferece contas que têm meio `BOLETO` (`06-interface/importacao`). O salvar recusa
mesmo assim se o meio não existir, porque a tela pode estar velha. O sistema não cria o meio
sozinho.

O boleto passado que não foi pago no vencimento se conserta como qualquer boleto: corrigindo o
lançamento (`meio-de-pagamento.md`).

## Fatura de cartão: o item diante do que já existe

Na fatura por OFX o cartão quase nunca está vazio: o usuário lançou compras à mão, uma
importação anterior trouxe parte da fatura em andamento, um parcelamento já provisionou a
parcela deste mês. Por isso **cada item volta da leitura com um estado**, e só o **novo** vira
lançamento novo:

| Estado | Quando | O que o salvar faz |
|---|---|---|
| **Já importado** | Existe origem com a `chave` do item (`05-integracoes/ofx`) | Nada. A tela o mostra recolhido |
| **Lançado à mão** | Um lançamento **sem origem** do mesmo cartão, mesmo sentido, **mesmo valor** e `dataEvento` a até **3 dias** da transação, que não é parcela | Se o usuário **confirma o casamento**: grava a origem **nesse lançamento** e não cria outro. Se recusa, lança como novo |
| **Parcela existente** | Uma parcela `k` de um parcelamento do cartão com o mesmo N, valor a até N centavos e a mesma `compra` na origem — ou, sem origem, na fatura de destino | Casa como acima. A de parcelamento com origem casa sem perguntar; a sem origem é sugestão |
| **Parcela nova** | Parcela `k/N` sem parcelamento que case | Cria o parcelamento (`02-dominio/recorrencia`) |
| **Parcela anterior** | Parcela `k/N` de um parcelamento do cartão cuja primeira parcela no sistema é a `k + 1` | Estende o parcelamento para trás (`02-dominio/recorrencia`) |
| **Novo** | Nenhum dos anteriores | Lançar ou ignorar, como no boleto |
| **Ignorado** | Existe origem **ignorada** com a `chave` do item | Nada. A tela o mostra recolhido |

**Casar com o que o usuário digitou é sempre sugestão confirmada**, nunca automático: valor e
data iguais são indício, não prova. Casar não move o lançamento de fatura, não troca a descrição
nem a categoria dele: só grava a origem. *(Mover seria a importação decidindo pelo usuário; se a
fatura está errada, a edição normal resolve.)*

**A linha de pagamento da fatura anterior não é item** e não casa com nada: volta como
informação. Na fatura passada, o pagamento entra pela própria importação (`ADR-0019`).

## Fatura de cartão: classificar e efetivar

Na fatura por OFX, salvar em lotes deixava a fatura pela metade: o primeiro lote criava a
fatura do passado já com o pagamento do **total do arquivo**, e quem parava depois de duas
linhas ficava com um pagamento de milhares de reais para duas compras de poucos reais. Por isso
a fatura tem dois passos.

**1. Classificar** não lança nada. O usuário marca linhas e faz uma destas ações. A escolha fica
no **rascunho**, pela `chave` da linha, e volta em qualquer leitura do mesmo arquivo, de
qualquer aparelho:

| Ação | O rascunho passa a dizer |
|---|---|
| Classificar | a categoria escolhida, e deixa de ser ignorada |
| Ignorar | ignorada, e sem categoria |
| Desfazer | nem categoria nem ignorada |
| Descrever | a descrição editada. Em branco, volta a do arquivo |
| Lançar como novo / voltar a casar | a linha "lançada à mão" vira novo, ou volta a casar |

Rascunho sem escolha nenhuma é apagado. Linha que casa não leva categoria.

**2. Efetivar** grava tudo numa transação só. A linha classificada vira lançamento com aquela
categoria. A que não foi classificada vira lançamento **sem categoria**, ou seja, pendência. A
ignorada vira origem **ignorada**, sem lançamento. A linha que casa só grava a origem, e a
parcela segue a tabela de estados. O rascunho das linhas efetivadas é apagado. Efetivar só
ignoradas não cria fatura.

**O pagamento é o que entrou, não o total do arquivo** (`ADR-0020`).

| Fatura de destino | Pagamento na efetivação |
|---|---|
| Criada agora (`ADR-0019`) | O **a pagar** dela depois dos lançamentos, na conta e no dia que o usuário informa. Os ignorados ficam de fora |
| `FECHADA` que já estava **quitada** antes (reimportação com linhas novas) | Um **pagamento complementar** do novo a pagar, na conta e no dia do último pagamento dela, sem perguntar |
| Qualquer outra | Nenhum. Vale o ciclo normal (`02-dominio/fatura-pagamento`) |

A fatura do sistema passa a divergir da do banco **pelos ignorados**, e isso é decisão do
usuário, não erro. *(O complementar existe porque, sem ele, a linha nova deixaria a fatura
quitada com saldo, e o encerramento rolaria esse saldo para a `ABERTA`.)*

## Sem duplicar

| Chave | Escopo | Na repetição |
|---|---|---|
| **Identidade do documento + posição da linha** | por ambiente | A linha com origem não volta ao grid, e o banco recusa um segundo lançamento com a mesma origem |

A identidade do documento é de cada fonte — no boleto, a linha digitável
(`05-integracoes/boleto-condominio`); no holerite, datas e totais, sem empregador
(`05-integracoes/holerite`). **Na fatura por OFX a identidade é de cada linha**, não do arquivo:
o `documento` é a `chave` da transação e a `linha` é sempre 1 (`05-integracoes/ofx`), porque a
fatura em andamento volta reexportada com linhas novas e as posições mudam. A **descrição não entra** na chave: editá-la não fura a
proteção. Documento com todas as linhas lançadas abre com o grid vazio.

| O que acontece ao lançamento | A origem |
|---|---|
| Correção | Fica. A linha continua lançada |
| Exclusão | Sai junto, pelo `ON DELETE CASCADE`. A linha volta ao grid na próxima leitura |
| Estorno | Fica no original. O estorno não tem origem |

Subir **boletos passados** é caso normal: cada leitura propõe só as linhas sem origem.

### Onde a origem mora

Numa **tabela própria do pacote de importação**, e não em coluna do lançamento.

| Coluna | Regra |
|---|---|
| `ambiente` | O do lançamento. RLS como todo dado (`ADR-0002`) |
| `fonte` | O tipo do documento: `BOLETO_CONDOMINIO_NEON`, `HOLERITE` ou `OFX_CARTAO` |
| `documento` | A identidade do documento na fonte: só dígitos no boleto e no holerite; a `chave` em hex na fatura por OFX |
| `compra` | Só na parcela importada: a chave da compra parcelada (`05-integracoes/ofx`). É o que acha o mesmo parcelamento nos meses seguintes |
| `linha` | A posição da linha no documento |
| `lancamentoId` | O lançamento que nasceu dela. Chave estrangeira com `ON DELETE CASCADE`. Nulo só na linha ignorada |
| `ignorada` | Só na fatura por OFX: a linha que o usuário ignorou ao efetivar. Não tem lançamento, e não volta ao grid |

**Único:** (`ambiente`, `fonte`, `documento`, `linha`), e um lançamento tem no máximo uma
origem. A tabela não guarda valor nem total.

Quem grava lançamento e origem juntos, na mesma transação, é a camada de aplicação: o
lançamento **não sabe que a importação existe** (`ADR-0010`, regra 8 do `CLAUDE.md`). O
`CASCADE` é o que faz a exclusão devolver a linha ao grid sem uma linha de código no pacote do
lançamento. *(Coluna no lançamento foi descartada: poria a regra da importação em outro pacote,
e o `lancamento.md` já reserva o nome `origem` para outra pergunta — ciclo × pessoa.)*

## Conciliação boleto × OFX

**O boleto é o detalhe; o débito do OFX é a liquidação.** Quando o OFX trouxer o pagamento de
um boleto já lançado, ele **não vira lançamento novo**. Ele se casa com **os lançamentos que
têm origem naquele boleto** e, no máximo, traz a **data real do pagamento** para eles.

Sem essa regra, o mesmo condomínio entra duas vezes: uma em linhas e outra no total.

Como não há importação guardada, o casamento parte da origem: os lançamentos com aquela
`fonte` e aquele `documento`. Como casar (valor, data, texto) é decisão da fase do OFX.

## Invariantes

- Item importado nunca entra em saldo, relatório ou pendência.
- Todo lançamento nascido de importação tem autor humano: quem salvou.
- Uma linha de um documento vira no máximo um lançamento por ambiente.
- Leitura que não confere não produz item.
- Nenhum arquivo importado é guardado.
- O débito do OFX que paga um boleto lançado não gera lançamento.
- Casar um item com um lançamento que já existe só grava a origem: não move, não reescreve.

## Decisões em aberto

| Pergunta | Por que importa |
|---|---|
| O casamento do débito do OFX com o boleto: por valor total, por data, por texto? E com dois boletos de mesmo valor? | É a chave de conciliação da Fase 2 |

## O que ainda não existe

O OFX de extrato e a conciliação com o boleto. A fatura por OFX é construída em fatias:
leitor, banco, aplicação e API, tela (`05-integracoes/ofx`, *Pronto quando*).

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Como o PDF do boleto é lido, e por que não é guardado | `05-integracoes/boleto-condominio` |
| Como o PDF do holerite é lido | `05-integracoes/holerite` |
| Como o OFX é lido, os perfis por banco e a chave de cada linha | `05-integracoes/ofx` |
| Em que fatura o item importado nasce | `ADR-0019` |
| A tela do tipo, da conta, do envio e do grid | `06-interface/importacao` |
| Campos e invariantes do lançamento | `02-dominio/lancamento` |
| A regra de datas e situação do boleto | `02-dominio/meio-de-pagamento` |
| A árvore de categorias | `02-dominio/categoria` |
