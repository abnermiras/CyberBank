---
id: 02-dominio/importacao-conciliacao
titulo: Importacao e conciliacao
dono: como fontes externas viram lancamentos sem duplicar
ler-junto: [05-integracoes/boleto-condominio, 05-integracoes/holerite, 05-integracoes/ofx, 05-integracoes/ofx-conta, 02-dominio/lancamento, 06-interface/importacao]
status: rascunho
---

# Importação e conciliação

**Importar** é o usuário entregar um **arquivo** e o sistema propor os lançamentos que leu
nele. Nada vira lançamento sozinho: o sistema **lê e propõe**, o usuário **escolhe, categoriza
e salva**. É diferente de **capturar** (notificação, voz), que não passa por arquivo
(`docs/00-produto/glossario.md`).

**O boleto existe de ponta a ponta**: leitura, origem e salvar (pacote `importacao`, `V019`,
`docs/04-api/endpoints-importacoes.md`) e a tela (`docs/06-interface/importacao.md`). O
holerite, a **fatura de cartão por OFX** e o **extrato de conta por OFX** também.

## Fontes

| Fonte | Formato | O que vira lançamento | Doc da borda | Estado |
|---|---|---|---|---|
| Boleto de condomínio | PDF digital (texto selecionável) | cada linha da **composição da cobrança** que o usuário escolher | `05-integracoes/boleto-condominio` | construída |
| Holerite | PDF digital (texto selecionável) | cada linha do **quadro de vencimentos e descontos** que o usuário escolher | `05-integracoes/holerite` | construída |
| Fatura de cartão | OFX, de qualquer banco | cada transação da fatura que o usuário escolher, **menos** o pagamento da fatura anterior, e casando com o que o cartão já tem | `05-integracoes/ofx` | construída |
| Extrato de conta | OFX, de qualquer banco | cada transação que **ainda não está no sistema** | `05-integracoes/ofx-conta` | construída |

## O documento guardado

| Coisa | O que é | Onde vive |
|---|---|---|
| **Documento importado** | Um arquivo que foi lido por inteiro: a fonte, a conta, a identidade ou o período, e os totais | `documento_importado` |
| **Linha importada** | Uma linha dele: descrição, data, valor e posição | `linha_importada` |
| **Origem** | O registro de que um lançamento nasceu de uma linha | Tabela própria — ver *Onde a origem mora* |

**O arquivo não é guardado; as linhas, sim** (`ADR-0022`). Ler grava o documento e as linhas, e
não lança nada. Leitura recusada, ou fatura cuja soma não confere, não grava nada.

**Resolvida** é a linha lançada, casada com o que já existia, ou ignorada. **Pendente** é o resto,
inclusive a que ficou para depois. Isso é **calculado** da origem e do vínculo, nunca gravado:
excluir o lançamento devolve a linha a pendente. *(Aqui "pendente" é da linha do arquivo, e não a
pendência do lançamento sem categoria — glossário.)* A linha que só tem rascunho continua pendente.

**Reenviar atualiza o mesmo documento**, e vale o último arquivo. É o mesmo quando:

| Fonte | É o mesmo documento quando |
|---|---|
| Boleto, holerite | Mesma identidade |
| Fatura | Mesmo cartão e ao menos uma linha em comum. Com mais de um candidato, o que tem mais linhas em comum |
| Extrato | Mesma conta e mesmo início de período |

**Remover da lista** apaga o documento e as linhas guardadas. Os lançamentos e a origem ficam, e
por isso reenviar o arquivo traz as linhas já resolvidas.

A linha importada **não é lançamento**: não entra em saldo, relatório nem pendência.

### O que o usuário faz com cada item

| Ação | Efeito |
|---|---|
| **Lançar** | Vira lançamento, com origem. Passa a resolvida |
| **Ignorar** | Passa a resolvida, sem lançamento. No boleto e no holerite é gravado na hora, na linha, e **dá para desfazer**. Na fatura e no extrato fica no rascunho até efetivar |

Tudo o que a composição traz vira item — inclusive linha que o leitor nunca viu, desconto e
valor negativo. Quem decide o que vira lançamento é o usuário, não uma regra por tipo de
linha.

## A leitura é tudo ou nada

| Resultado | Quando | O que a tela recebe |
|---|---|---|
| **Lido** | Documento do tipo escolhido, layout reconhecido, toda linha lida inteira e a soma das linhas igual ao valor do documento | As linhas pendentes e as já resolvidas |
| **Recusado** | Qualquer outra coisa: arquivo inválido, tipo errado, layout desconhecido, linha incompleta, soma que não bate | O motivo. **Nenhum item, nada lançado** |

O "valor do documento" é de cada fonte: no boleto, o da linha digitável; no holerite, a soma dos
totais de vencimentos e descontos (`05-integracoes/holerite`); na fatura por OFX, o total da
fatura — o do arquivo ou, se ele não confere, o que o usuário digita (`05-integracoes/ofx`).

Não existe leitura parcial nem "lido com diferença". *(Grid incompleto vira lançamento que
parece certo. A conferência da soma é o que torna seguro confiar numa extração frágil.)*

## Do item ao lançamento

A **conta** é escolhida **antes** do envio e vale para ele todo.

**No boleto, vários documentos entram juntos.** O usuário classifica as linhas de todos e lança de
uma vez: um lançamento por linha classificada, cada um na data do seu boleto, numa transação só.
Linha sem categoria não é lançada. Para não classificar a mesma cobrança doze vezes, cada item tem
um **grupo**: o texto da descrição **antes do primeiro número ou parêntese** (`Condomínio 12/2025`
e `Condomínio 01/2026` são `Condomínio`). O grupo não é gravado, não entra na origem e não decide
nada: se juntar o que não devia, o usuário trata a linha sozinha.

**No holerite também vários documentos entram juntos**, e cada linha leva o seu sentido, a sua
categoria e o seu meio. O lançar cria **um lançamento por linha classificada** — nunca uma
soma —, cada um na data de pagamento do seu holerite, numa transação só: ou entram todos, ou
nenhum. Cada lançamento grava o seu `LANCAMENTO_CRIADO` (`docs/02-dominio/evento.md`). O grupo do
holerite é o **código da verba** (`05-integracoes/holerite`), e não o texto: a mesma descrição
aparece com códigos de sentidos opostos.

| Campo do lançamento | Valor | De onde vem |
|---|---|---|
| `ambiente` | o ambiente ativo de quem salvou | regra comum (`lancamento.md`) |
| `autor` | quem clicou em salvar | regra comum |
| `conta` | a escolhida antes do envio | usuário |
| `meioDePagamento` | boleto: o meio **`BOLETO`** daquela conta. Holerite: o escolhido **na classificação de cada linha**, entre os meios ativos da conta. Fatura: o **cartão** (meio de crédito) escolhido antes do envio | fonte ou usuário |
| `sentido` | boleto: `SAIDA`, e item de valor **negativo** vira `ENTRADA`. Holerite: o escolhido **na classificação de cada linha** | fonte ou usuário |
| `valor` | o do item, em centavos, sem sinal | fonte — **não editável** |
| `descricao` | o texto do grid, **editável**; por padrão, o lido no documento | usuário |
| `dataEvento` | a data proposta do item: no boleto, o **vencimento**; no holerite, a **data de pagamento**; na fatura, a **data da transação** (na parcela, a data estimada da compra — `02-dominio/recorrencia`) | fonte |
| `dataEfeito` e `situacao` | pela regra do meio. Boleto: vencimento futuro → `PREVISTO`; vencimento passado → `REALIZADO` na data do vencimento. Fatura: a do crédito, `PROVISIONADO` até a fatura encerrar | `meio-de-pagamento.md` |
| `fatura` | só na fatura por OFX: **a fatura confirmada pelo usuário**, de qualquer status (`ADR-0019`) | usuário |
| `categoria` | boleto e holerite: a da classificação de cada linha, **obrigatória**. Fatura por OFX: a da classificação de cada linha, **ou nenhuma**, e a linha sem categoria vira pendência. A subcategoria segue `docs/02-dominio/categoria.md` | usuário |

O valor não se edita porque quebraria a conferência da soma. A descrição se edita, e o que o
usuário escreveu é o que fica no lançamento.

A categoria tem de servir ao sentido de **cada** item: a linha negativa do boleto só aceita
categoria de entrada.

**No holerite o documento não diz o sentido.** Vencimento e desconto chegam iguais, como
descrição e valor positivo, e o usuário escolhe sentido, categoria e meio de cada linha. O
salário entra bruto e cada desconto sai da mesma conta (`meio-de-pagamento.md`), mas quem aplica
a regra é o usuário: o sistema não sugere. O meio tem de mover conta `CORRENTE`.

**O sentido escolhido tem de caber nos totais do holerite.** Em cada documento do lote, a soma
das linhas de entrada não passa do total de vencimentos, e a das de saída não passa do total de
descontos (`SENTIDO_NAO_CONFERE`; os totais estão na identidade). Como a soma das linhas é
vencimentos + descontos, o holerite lançado inteiro só passa com os sentidos certos: é a
conferência que o documento permite sem dizer a coluna de cada linha. *(O servidor confere o que
vem no pedido; a tela soma também as linhas já lançadas antes.)*

O salvar recebe de volta da tela a linha, a descrição e o valor de cada item, e não os confere
com a linha guardada. O servidor confia nesses dados: o que eles deixam fazer é só o que o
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
no **rascunho**, pela `chave` da linha, e volta ao abrir a fatura de novo, de qualquer aparelho:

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
proteção.

| O que acontece ao lançamento | A origem |
|---|---|
| Correção | Fica. A linha continua lançada |
| Exclusão | Sai junto, pelo `ON DELETE CASCADE`. A linha volta a pendente |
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
| `casada` | O lançamento já existia e a linha só se ligou a ele. É o que separa *lançada* de *já estava no sistema* |

**Único:** (`ambiente`, `fonte`, `documento`, `linha`), e um lançamento tem no máximo uma
origem. A tabela não guarda valor nem total.

Quem grava lançamento e origem juntos, na mesma transação, é a camada de aplicação: o
lançamento **não sabe que a importação existe** (`ADR-0010`, regra 8 do `CLAUDE.md`). O
`CASCADE` é o que faz a exclusão devolver a linha ao grid sem uma linha de código no pacote do
lançamento. *(Coluna no lançamento foi descartada: poria a regra da importação em outro pacote,
e o `lancamento.md` já reserva o nome `origem` para outra pergunta — ciclo × pessoa.)*

## Extrato de conta: o que cada linha vira

O extrato repete fatos que o sistema já tem. Por isso a pergunta de cada linha é **o que ela já
é**, antes de que categoria ela leva:

| Saída | Efeito ao efetivar |
|---|---|
| **Lançar** | Lançamento com categoria, ou sem (vai para Pendências) |
| **Já está no sistema** | Só grava o **vínculo** da linha com um ou mais lançamentos. Não altera nenhum deles |
| **Transferência** | Cria os dois lados. A outra conta tem de estar acessível; se for `APLICACAO`, é aporte ou resgate. Não pode ser `CARTAO` |
| **Ignorar** | Gravada como ignorada, não volta |
| **Deixar para depois** | Fica no rascunho, e a linha continua pendente |

Dinheiro que vai para a conta de outra pessoa, não cadastrada, é gasto ou receita comum.

### Com o que a linha casa

| Procura, nesta ordem | Casa quando |
|---|---|
| **Pagamento de fatura** | A linha é pagamento de fatura e há pagamento de uma fatura saindo da conta a até **10 dias**. O valor pode diferir, pelos ignorados (`ADR-0020`) |
| **Holerite** | Vencimentos menos descontos do documento = valor, a até **3 dias** da data de pagamento |
| **Boleto** | Valor do documento = valor, a até **10 dias** do vencimento |
| **Qualquer lançamento da conta** | Mesmo valor e sentido, a até **3 dias**. Pega o digitado à mão e o outro lado de uma transferência |

Valem o tipo mais específico, o valor mais próximo e depois a data. **Um lançamento casa com uma
linha só.** No holerite e no boleto a comparação é com o valor **do documento**: se o usuário não
lançou todas as linhas dele, o casamento vale e a tela mostra a diferença.

Vem casado por padrão, mas é sugestão: o usuário pode lançar a linha como nova. O casamento não
muda a data do lançamento.

**Pagamento de fatura sem par fica para depois, e nunca vira gasto.** Quando a fatura for
importada, abrir o extrato de novo casa. Pelo mesmo motivo o holerite, o boleto e a fatura do mês
devem entrar **antes** do extrato: depois dele, entrariam em dobro.

### A abertura da conta

Importar um período anterior ao cadastro da conta somaria o passado em cima de um saldo que já o
inclui. Quando o arquivo começa **antes da abertura, ou no dia seguinte a ela**, o sistema propõe
mudá-la para a véspera do período, com o saldo que o banco tinha naquele dia. Se já houver
lançamentos anteriores, eles são descontados. O usuário vê o antes e o depois e pode recusar. Nos
demais arquivos a abertura não muda (`ADR-0021`). Só a conta do próprio ambiente: numa conta
compartilhada, a abertura é do dono.

### Onde o vínculo mora

Em tabela própria, e não na origem: os lançamentos do boleto e do holerite já têm a origem deles.
Linha não ignorada **e sem vínculo** conta como aberta, e é por isso que excluir o lançamento a
devolve ao grid (`docs/03-dados/catalogo-tabelas-da-importacao.md`).

## Invariantes

- Item importado nunca entra em saldo, relatório ou pendência.
- Todo lançamento nascido de importação tem autor humano: quem salvou.
- Uma linha de um documento vira no máximo um lançamento por ambiente.
- Leitura que não confere não produz item nem documento.
- Nenhum arquivo importado é guardado. Só as linhas lidas.
- Resolvida ou pendente nunca é gravado: sai da origem, do vínculo e do ignorado.
- A linha do extrato que casa não gera lançamento, e pagamento de fatura nunca vira gasto.
- Casar um item com um lançamento que já existe só grava a origem: não move, não reescreve.

## O que ainda não existe

Aprender a categoria ou a conta pelo nome do favorecido, e tratar reembolso como estorno.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Como o PDF do boleto é lido, e por que não é guardado | `05-integracoes/boleto-condominio` |
| Como o PDF do holerite é lido | `05-integracoes/holerite` |
| Como o OFX é lido, os perfis por banco e a chave de cada linha | `05-integracoes/ofx`, `05-integracoes/ofx-conta` |
| Em que fatura o item importado nasce | `ADR-0019` |
| A tela do tipo, da conta, do envio e do grid | `06-interface/importacao` |
| Campos e invariantes do lançamento | `02-dominio/lancamento` |
| A regra de datas e situação do boleto | `02-dominio/meio-de-pagamento` |
| A árvore de categorias | `02-dominio/categoria` |
