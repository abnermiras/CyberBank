---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: o tipo, a conta, o envio e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio, 05-integracoes/holerite, 05-integracoes/ofx]
status: ativo
---

# Importação

A tela em que o usuário **sobe um arquivo** (boleto de condomínio, holerite, fatura de cartão ou extrato de conta em OFX) e transforma
as linhas lidas em lançamentos, até não sobrar nada. O boleto e o holerite aceitam **vários
arquivos** por envio; os OFX, um.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela.

**Existe**, na rota `#/importacao` (`static/assets/js/telas/importacao.js`), sobre os endpoints
de `docs/04-api/endpoints-importacoes.md`. O holerite tem módulo próprio
(`importacao-holerite.js`) — ver *O holerite*. Daqui para baixo, até lá, a tela é a do boleto.

## As quatro etapas, nesta ordem

| Etapa | O que mostra | Regra |
|---|---|---|
| **1. Tipo** | Combo dos tipos de documento | **Boleto Condomínio - Neon**, **Holerite**, **Fatura de cartão (OFX)** ou **Extrato de conta (OFX)** |
| **2. Conta** | Combo das contas em que o usuário pode lançar **e que têm meio `BOLETO` ativo** | Só aparece depois do tipo. Vazio → diz por quê e aponta onde se cria o meio na conta. Com **uma conta só**, ela já vem escolhida |
| **3. Envio** | Área de soltar arquivo e botão de escolher, e a lista do que cada arquivo deu | **Um ou vários PDFs.** Só habilita com tipo e conta escolhidos. Escolher o arquivo já envia: não há botão de ler. Arquivo vazio ou acima de 2 MB é recusado antes de sair do navegador |
| **4. Grid** | Os itens lidos que ainda não viraram lançamento | Classificar ou ignorar, e lançar tudo de uma vez |

Combo de contas vazio sem explicação parece tela quebrada — por isso a frase e o caminho.

Com o grid na tela, **tipo e conta travam**: são do documento lido. Para trocar, *Enviar outro*.

## A fila de arquivos

A tela lê **um arquivo por vez**, um pedido para cada, e mostra o progresso. Um recusado não
impede os outros. Depois da leitura a lista fica acima do grid, recolhida se nada foi recusado:

| Estado | Quando |
|---|---|
| **Lido** | Tem linha para decidir. Mostra vencimento, valor e quantas linhas |
| **Já lançado por inteiro** | Todas as linhas já têm origem |
| **Repetido neste envio** | Mesma linha digitável de outro arquivo da lista. Conta uma vez só |
| **Recusado** | O motivo, em uma frase. Nada dele entra |

Se todos forem recusados não há grid, e o envio continua aberto.

## O grid

As linhas vêm **juntas pelo `grupo`** que a leitura devolve (`02-dominio/importacao-conciliacao`):
doze boletos viram seis grupos, e não sessenta linhas. Crédito e cobrança nunca dividem um grupo.

| Parte | Conteúdo |
|---|---|
| Grupo, recolhido | ☐, nome, quantas linhas, soma e o destino (`→ CATEGORIA`, `SEM CATEGORIA · FICA AQUI`, `IGNORADA`). Com destinos diferentes dentro, conta cada um: `5 × → GÁS` |
| Linha, com o grupo aberto | ☐, descrição **editável**, vencimento e valor. Serve para tratar um mês diferente dos outros |

Marcar o grupo marca as linhas dele. Valor negativo aparece com sinal e vira **entrada**.

Acima do grid: a conta, quantos boletos e de que competência a que competência. Com um boleto só,
o vencimento, a competência e o nosso número.

Abaixo da barra, o rodapé, somando todos os boletos do envio:

| Total dos boletos | Lançado | Classificado | Ignorado | Falta |
|---|---|---|---|---|

O **Lançado** começa com o que já tinha origem antes deste envio (`valorJaLancado`). Os números
levam sinal, e Lançado + Classificado + Ignorado + Falta = Total sempre.

## Classificar e lançar

Dois passos, como na fatura. **A barra só classifica:**

| Campo | Regra |
|---|---|
| Categoria | **Um campo só, com `optgroup`**, como no quick-add (`navegacao.md`). Lista só as categorias do **sentido das linhas marcadas**: de saída por padrão, de entrada quando só há crédito marcado. Saída e entrada marcadas juntas desabilitam o campo, e a dica pede um sentido de cada vez |
| **Classificar (n)** | Dá a categoria às marcadas, que ficam no grid, desmarcadas |
| **Ignorar (n)** | Risca as marcadas. Nada é gravado: num novo envio elas voltam |
| **Desfazer (n)** | Tira a categoria ou o ignorar |

**Lançar (n)** fica no rodapé e pede confirmação dizendo quantos lançamentos nascem, o valor e
quantas linhas ficam. Cria **um lançamento por linha classificada**, de todos os boletos, numa
transação só. A linha **sem categoria não é lançada**: fica no grid para o próximo lançar.
Descrição vazia numa linha classificada trava o botão.

A classificação vive **só na tela**, ao contrário da fatura: são poucos grupos, e refazer é rápido.

## Estados vazios e de erro

| Situação | O que a tela diz |
|---|---|
| Nada enviado | Convite para escolher o tipo e a conta e subir o boleto |
| Leitura recusada | O motivo, em uma frase (a do código, em `api.js`). Nenhum grid; nada foi lançado |
| Todas as linhas já lançadas | "Todas as linhas deste boleto já foram lançadas", no plural com vários |
| Grid vazio depois de lançar | "Tudo resolvido", e dois caminhos: novo envio ou o Extrato |
| Sair com linhas no grid | Aviso: a classificação se perde, e as linhas não lançadas voltam se os boletos forem enviados de novo. A frase fica fixa no rodapé do grid, e fechar ou recarregar a aba pede confirmação ao navegador. Trocar de tela dentro do app não pergunta: a rota não tem como ser segurada, e a frase já disse o que acontece |
| Papel só leitura | O botão Importar não aparece no Extrato; a rota aberta direto diz que importar lança, e por isso não está disponível |

## O holerite

Escolher **Holerite** no tipo troca as etapas 2 a 4 pelas do holerite (`importacao-holerite.js`);
o tipo, o aviso e a regra do arquivo descartado são os mesmos. **Ele segue o boleto** — vários
PDFs, fila de arquivos, grupos, classificar e lançar em dois passos —, com três diferenças: o
grupo, a barra e a conferência.

| Etapa | Regra |
|---|---|
| **2. Conta** | Contas `CORRENTE` ativas com **algum meio ativo**. Vazio → diz por quê e aponta o Cadastro. Com uma só, já vem escolhida |
| **3. Envio** | **Um ou vários PDFs**, com a mesma fila do boleto. Cada arquivo mostra a data de pagamento e o líquido; o repetido é o de mesma identidade |
| **4. Grid** | Linhas juntas **pelo código da verba**: o grupo mostra o código e a descrição. Aberto, cada linha tem descrição editável, data de pagamento e valor **sem sinal**. Nenhuma linha vem com sentido sugerido |

Acima do grid: a conta, quantos holerites, de que data a que data de pagamento e o líquido somado.
Com um holerite só, a referência, a data de pagamento e os três totais.

**A barra classifica com três campos**, nesta ordem:

| Campo | Regra |
|---|---|
| Sentido | Entrada ou saída, **sem padrão**. Sem ele, a categoria fica desabilitada e a dica diz que o holerite não informa |
| Categoria | A mesma lista com `optgroup` do boleto, filtrada pelo sentido escolhido |
| Meio | Os meios ativos da conta. Com um só, vem escolhido; na **saída**, vem **Desconto em folha** se a conta tiver. Na entrada não há sugestão. Trocar o sentido refaz a sugestão |

**Classificar (n)** exige os três campos. O destino aparece no grupo: `ENTRADA → SALÁRIO · TED`.
Ignorar e Desfazer são os do boleto. A linha classificada de entrada fica verde.

**A conferência.** Se, em algum holerite, o classificado (mais o lançado nesta tela) de entrada
passa dos vencimentos ou o de saída passa dos descontos, um aviso acima do rodapé lista cada
holerite que não fecha, com a data de pagamento, a referência e o número que passou, e **Lançar
fica desabilitado**. É a mesma regra do servidor (`02-dominio/importacao-conciliacao`).

O rodapé é o do boleto, somando vencimentos + descontos de todos os holerites no **Total das
linhas**; debaixo do **Classificado**, quanto entra e quanto sai. A confirmação do lançar diz o
mesmo. Estados vazios, recusa, sair com linhas no grid e papel só leitura: como no boleto, com
"holerite" no texto. As mensagens de recusa que falam do documento têm versão do holerite.

## A fatura de cartão (OFX)

Escolher **Fatura de cartão (OFX)** no tipo troca as etapas 2 a 4. Ele não reaproveita o grid do
boleto: cada linha tem um estado diante do que o cartão já tem (`02-dominio/importacao-conciliacao`).

| Etapa | Regra |
|---|---|
| **2. Cartão e banco** | Combo dos meios de **crédito** ativos, com o nome da conta `CARTAO` (`UltraVioleta · Físico ****4242`); com um só, já vem escolhido. Combo do banco: **Nubank** ou **Outro banco** |
| **3. Envio** | Um `.ofx`, escolher já envia. Vazio ou acima de 1 MB é recusado no navegador. Se a leitura pede o total, aparece o campo **Total da fatura**, com a soma lida ao lado, e um botão **Conferir** que reenvia o mesmo arquivo |
| **4. Fatura e grid** | O select da fatura de destino, já na sugerida, e o grid agrupado por estado |

**O select da fatura** lista as faturas da leitura com competência, status e datas. A opção
**Criar a fatura de <mês>** abre, logo abaixo, o bloco do **pagamento**: conta (a pagadora padrão
do cartão) e dia (o vencimento), editáveis, e o **valor pago calculado**, que não se edita: é a
soma do que vai entrar (`02-dominio/importacao-conciliacao`, *classificar e efetivar*). Escolher
uma fatura diferente da sugerida mostra um aviso: *"o banco fechou esta fatura em <DTEND>; o
ciclo do cartão no sistema está diferente"*.

Acima do grid: o cartão, o banco, o período do arquivo, o total conferido (e se veio do arquivo
ou do que o usuário digitou) e as linhas de pagamento da fatura anterior, como informação.

**O grid tem grupos**, nesta ordem, cada um com o seu número:

| Grupo | O que mostra | Ação |
|---|---|---|
| **Novos** | Descrição editável (na parcela, já o texto-base, sem o `k/N`), data, valor e, na parcela, a marca `PARCELA 2/5 · CRIA 2 A 5` (ou `· ESTENDE`) | Classificar, ignorar, desfazer |
| **Já lançados à mão** | A linha do OFX e, abaixo, o lançamento sugerido (descrição, data, categoria) | Casa por padrão, sem categoria. **Lançar como novo** move a linha para Novos, e lá **voltar a casar** desfaz |
| **Parcelas já lançadas** | A parcela do OFX e a do parcelamento | Casam |
| **Já importados** | Recolhido, só o número e o total | Nenhuma |
| **Ignorados numa importação anterior** | Recolhido, só o número e o total | Nenhuma |

**Abaixo de cada linha, o que vai acontecer com ela:** `→ CATEGORIA › SUBCATEGORIA` (ciano),
`SEM CLASSIFICAÇÃO · VAI PARA PENDÊNCIAS`, `IGNORADA · NÃO SERÁ LANÇADA` (linha apagada e
riscada), `CASA COM: …` ou, na parcela anterior, `ENTRA NO PARCELAMENTO QUE JÁ EXISTE · → CATEGORIA ›
SUBCATEGORIA`.

**A parcela anterior vem travada:** a categoria é a do parcelamento que ela estende, e a tela
mostra essa categoria. O tick vem marcado e desabilitado, e a descrição não se edita. A linha não
se classifica nem se ignora, e "marcar todas" passa por cima dela. Se o parcelamento não tem
categoria, a linha diz `· SEM CATEGORIA · VAI PARA PENDÊNCIAS` e conta em **Sem classificação**.
*(Mudar a categoria aqui seria mudar o parcelamento inteiro, e isso é edição do parcelamento, não
da importação.)*

**A barra abaixo do grid só classifica.** Marque as linhas parecidas, escolha a categoria e
clique em **Classificar (n)**: as linhas ficam no grid, desmarcadas, com a categoria ao lado.
**Ignorar (n)** e **Desfazer (n)** valem para qualquer linha marcada, sem confirmação, porque nada
é lançado ainda. A categoria lista só um sentido: compra e crédito marcados juntos desabilitam o
**Classificar**, e a dica pede *"classifique cada sentido de uma vez"*. Cada ação, e a descrição
editada ao sair do campo, vai na hora para o rascunho do servidor: fechar a página não perde nada,
e por isso a tela não avisa ao sair.

**O rodapé tem cinco números e o botão:**

| Total do arquivo | Classificado | Sem classificação | Ignorado | Total da fatura |
|---|---|---|---|---|
| O conferido | Com categoria ou casado | Vai para Pendências | Desta tela + de importações anteriores | O que fica no sistema, com o já importado |

**Efetivar importação** fica à direita (no celular, na largura toda). Ele pede confirmação numa
linha só (*"3 linhas entram (1 sem classificação, vão para Pendências) · 1 ignorada · total da
fatura R$ 210,00. Confirma?"*) e fica desabilitado sem fatura escolhida, com linha nova de
descrição vazia ou, na fatura a criar, sem conta e dia do pagamento. Depois de efetivar, o grid
mostra só os recolhidos, e o aviso diz o que entrou, quantas ficaram em Pendências, quantas foram
ignoradas e o pagamento feito, com *complementar* quando for o caso.

Estados vazios, recusa e papel só leitura: como no boleto, com "fatura" no texto. A recusa de
soma mostra a soma lida, o total e a diferença.

## O extrato de conta (OFX)

Tem módulo e doc próprios: `docs/06-interface/importacao-extrato.md`.

## Onde a tela vive

Rota própria, sem item no rail. A porta é o botão **Importar** no Extrato
(`docs/06-interface/navegacao.md`).

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, regra do salvar, origem, o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido e por que não é guardado | `05-integracoes/boleto-condominio`, `05-integracoes/holerite` |
| A linguagem visual | `06-interface/direcao-visual` |
| Onde a tela vive na navegação | `06-interface/navegacao` |
