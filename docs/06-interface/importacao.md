---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: as abas, o envio, os quadrados, a página do documento e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 04-api/endpoints-importacoes-documentos, 05-integracoes/boleto-condominio, 05-integracoes/holerite, 05-integracoes/ofx]
status: ativo
---

# Importação

A tela em que o usuário **sobe um arquivo** (holerite, boleto de condomínio, fatura de cartão ou
extrato de conta em OFX), **vê num quadrado o que já foi importado** e resolve o que falta.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela. Módulos, em `static/assets/js/telas/`: `importacao.js` (rota, abas, envio em fila e o
boleto), `importacao-quadros.js` (quadrados, topo da página e resolvidas, comum às quatro abas),
`importacao-holerite.js`, `importacao-fatura-ofx.js` e `importacao-extrato-ofx.js`.

## As abas e a rota

**Holerite, Boleto, Fatura e Extrato**, nesta ordem, que é a certa de importar: o extrato casa com
o que veio antes. O número na aba é o de **linhas pendentes** dela.

| Rota | O que abre |
|---|---|
| `#/importacao/<aba>` | O envio e os quadrados |
| `#/importacao/<aba>?documento=<id>` | A página de um documento. O que não está mais na lista volta aos quadrados e avisa |
| `#/importacao/<aba>?pendentes=<contaId>` | Só holerite e boleto: os documentos pendentes daquela conta, juntos |

## O envio

A conta à esquerda e a área de soltar à direita (no celular, uma embaixo da outra). A área só
habilita com a conta escolhida, e escolher o arquivo já envia. Arquivo vazio ou acima do limite é
recusado antes de sair do navegador. Combo de contas vazio diz por quê e aponta o Cadastro: sem a
frase, parece tela quebrada. Com **uma conta só**, ela já vem escolhida.

O boleto e o holerite aceitam **vários PDFs**; o OFX, um. A tela lê **um arquivo por vez** e mostra
o progresso. Um recusado não impede os outros.

| Estado do arquivo | Quando |
|---|---|
| **Lido** | Tem linha pendente, e diz quantas |
| **Já resolvido por inteiro** | Nenhuma pendente |
| **Repetido neste envio** | Mesmo documento de outro arquivo da lista |
| **Recusado** | O motivo, em uma frase. Não vira quadrado |

**Um arquivo só abre direto na página dele. Vários ficam nos quadrados**, com essa lista acima.

## Os quadrados

Um por documento, do mais recente para o mais antigo. A borda e a barra são verdes com tudo
resolvido e amarelas com pendência.

| Aba | Título | Abaixo | Valor |
|---|---|---|---|
| Holerite | Referência, `DEZ/2026` | Dia do pagamento | Líquido |
| Boleto | Competência | Vencimento | O do boleto |
| Fatura | Período, `11/11 – 10/12` | Cartão e fim do período | Total |
| Extrato | O mês, ou o período se não couber num mês só | Conta e período | Saldo final |

Com mais de uma conta na aba, o holerite e o boleto dizem também a conta. Na base, a barra e a
conta: `5/6 RESOLVIDOS · 1 PENDENTE`.

- **Só com pendência** filtra. Só aparece quando há dos dois tipos.
- **Resolver os N pendentes juntos** aparece no holerite e no boleto, por conta, com dois ou mais
  pendentes. Abre todos no mesmo grid, para classificar doze meses de uma vez.

## A página do documento

De cima para baixo: **Voltar**, o título, a barra e o resumo; **Pendentes**, com o grid e as barras
da fonte; **Resolvidas**, uma por linha, com o que ela virou e o link para o lançamento.

| Resolvida | O que diz |
|---|---|
| Lançada | `LANÇADA → CATEGORIA › SUBCATEGORIA`, ou `SEM CATEGORIA, EM PENDÊNCIAS` |
| Casada | `JÁ ESTAVA NO SISTEMA → CATEGORIA › SUBCATEGORIA` |
| Transferência | `TRANSFERÊNCIA` |
| Ignorada | `IGNORADA`, riscada. No holerite e no boleto, com **desfazer** |

**Toda linha, pendente ou resolvida, abre com uma bolinha** que diz a situação, com o nome dela no
`title` e a legenda no topo da página. O traço da borda esquerda é outra coisa: verde é entrada.

| Bolinha | Situação |
|---|---|
| Verde | Lançada, casada ou transferência |
| Azul | Classificada na tela, ainda não lançada. Na fatura e no extrato, também a que vai casar, transferir ou entrar como rendimento |
| Amarela | Pendente: sem classificação, adiada, ou lançada sem categoria |
| Cinza, vazada | Ignorada |

O grupo do boleto e do holerite é amarelo enquanto houver nele uma linha sem classificação.

**Remover da lista** pede confirmação e diz que os lançamentos ficam. Não aparece quando vários
estão abertos juntos.

Lançar, efetivar, ignorar e desfazer recarregam a página e os números. Se outra aba já resolveu a
linha, a recusa diz isso e a lista abaixo já vem atualizada.

## O grid do boleto

As linhas vêm **juntas pelo `grupo`** que a leitura devolve (`02-dominio/importacao-conciliacao`):
doze boletos viram seis grupos, e não sessenta linhas. Crédito e cobrança nunca dividem um grupo.

| Parte | Conteúdo |
|---|---|
| Grupo, recolhido | ☐, nome, quantas linhas, soma e o destino (`→ CATEGORIA` ou `SEM CATEGORIA`). Com destinos diferentes dentro, conta cada um: `5 × → GÁS` |
| Linha, com o grupo aberto | ☐, descrição **editável**, vencimento e valor. Serve para tratar um mês diferente dos outros |

Marcar o grupo marca as linhas dele. Valor negativo aparece com sinal e vira **entrada**.

No resumo: a conta, quantos boletos e de que competência a que competência. Com um boleto só, o
vencimento, a competência e o valor.

Abaixo da barra, o rodapé, somando todos os boletos abertos:

| Total dos boletos | Lançado | Classificado | Ignorado | Falta |
|---|---|---|---|---|

O **Lançado** e o **Ignorado** saem das resolvidas. Os números
levam sinal, e Lançado + Classificado + Ignorado + Falta = Total sempre.

## Classificar e lançar

Dois passos, como na fatura. **A barra só classifica:**

| Campo | Regra |
|---|---|
| Categoria | **Um campo só, com `optgroup`**, como no quick-add (`navegacao.md`). Lista só as categorias do **sentido das linhas marcadas**: de saída por padrão, de entrada quando só há crédito marcado. Saída e entrada marcadas juntas desabilitam o campo, e a dica pede um sentido de cada vez |
| **Classificar (n)** | Dá a categoria às marcadas, que ficam no grid, desmarcadas |
| **Ignorar (n)** | Grava na hora, e as marcadas descem para Resolvidas. Sem confirmação, porque lá dá para desfazer |
| **Desfazer (n)** | Tira a categoria das marcadas |

**Lançar (n)** fica no rodapé e pede confirmação dizendo quantos lançamentos nascem, o valor e
quantas linhas ficam. Cria **um lançamento por linha classificada**, de todos os boletos, numa
transação só. A linha **sem categoria não é lançada**: continua pendente.
Descrição vazia numa linha classificada trava o botão.

A classificação do boleto e do holerite vive **só na tela**, ao contrário da fatura: são poucos
grupos, e refazer é rápido. Por isso **sair com linha classificada ou editada pergunta antes**
(*Ficar* ou *Sair sem lançar*): vale para Voltar, trocar de aba, o menu e qualquer link. Fechar ou
recarregar a página usa a pergunta do navegador. O **voltar do navegador** não tem como ser segurado.
O lançamento rápido e a categoria criada no meio do caminho não perdem a classificação.

## Estados vazios e de erro

| Situação | O que a tela diz |
|---|---|
| Nada importado na aba | *"Nenhum boleto importado ainda. Envie o primeiro arquivo acima e ele aparece aqui."* |
| Leitura recusada | O motivo, em uma frase (a do código, em `api.js`). Nada foi guardado |
| Nada pendente | *"Nada pendente. Todas as linhas deste boleto estão resolvidas."* A regra longa some |
| Conta inativa ou sem o meio | O documento abre, **Lançar** fica desabilitado e a dica diz o que ativar |
| Papel só leitura | Não vê o item no menu. A rota aberta direto diz que importar lança, e por isso não está disponível |

## O holerite

**Ele segue o boleto** — vários PDFs, fila de arquivos, grupos, classificar e lançar em dois
passos —, com três diferenças: o grupo, a barra e a conferência.

| Parte | Regra |
|---|---|
| **Conta** | Contas `CORRENTE` ativas com **algum meio ativo**. Vazio → diz por quê e aponta o Cadastro. Com uma só, já vem escolhida |
| **Envio** | A mesma fila do boleto. Cada arquivo mostra a data de pagamento e o líquido |
| **Grid** | Linhas juntas **pelo código da verba**: o grupo mostra o código e a descrição. Aberto, cada linha tem descrição editável, data de pagamento e valor **sem sinal**. Nenhuma linha vem com sentido sugerido |

No resumo: a conta, quantos holerites, de que data a que data de pagamento e o líquido somado.
Com um holerite só, a referência, a data de pagamento e os três totais.

**A barra classifica com três campos**, nesta ordem:

| Campo | Regra |
|---|---|
| Sentido | Entrada ou saída, **sem padrão**. Sem ele, a categoria fica desabilitada e a dica diz que o holerite não informa |
| Categoria | A mesma lista com `optgroup` do boleto, filtrada pelo sentido escolhido |
| Meio | Os meios ativos da conta. Com um só, vem escolhido; na **saída**, vem **Desconto em folha** se a conta tiver. Na entrada não há sugestão. Trocar o sentido refaz a sugestão |

**Classificar (n)** exige os três campos. O destino aparece no grupo: `ENTRADA → SALÁRIO · TED`.
Ignorar e Desfazer são os do boleto. A linha classificada de entrada fica verde.

**A conferência.** Se, em algum holerite, o classificado (mais o já lançado, de qualquer dia) de entrada
passa dos vencimentos ou o de saída passa dos descontos, um aviso acima do rodapé lista cada
holerite que não fecha, com a data de pagamento, a referência e o número que passou, e **Lançar
fica desabilitado**. É a mesma regra do servidor (`02-dominio/importacao-conciliacao`).

O rodapé é o do boleto, somando vencimentos + descontos de todos os holerites no **Total das
linhas**; debaixo do **Classificado**, quanto entra e quanto sai. A confirmação do lançar diz o
mesmo. Estados vazios, recusa, sair com linhas no grid e papel só leitura: como no boleto, com
"holerite" no texto. As mensagens de recusa que falam do documento têm versão do holerite.

## A fatura de cartão (OFX)

A fatura não reaproveita o grid do boleto: cada linha tem um estado diante do que o cartão já tem (`02-dominio/importacao-conciliacao`).

| Parte | Regra |
|---|---|
| **Cartão e banco** | Combo dos meios de **crédito** ativos, com o nome da conta `CARTAO` (`UltraVioleta · Físico ****4242`); com um só, já vem escolhido. Combo do banco: **Nubank** ou **Outro banco** |
| **Envio** | Um `.ofx`. Vazio ou acima de 1 MB é recusado no navegador. Se a leitura pede o total, aparece o campo **Total da fatura**, com a soma lida ao lado, e um botão **Conferir** que reenvia o mesmo arquivo |
| **Página** | O select da fatura de destino, já na sugerida, e o grid agrupado por estado. Se a conta tem **mais de um cartão** ativo, também o de qual foi usado: vem escolhido logo depois do envio, e em branco ao reabrir, porque o arquivo não diz qual foi |

**O select da fatura** lista as faturas da leitura com competência, status e datas. A opção
**Criar a fatura de <mês>** abre, logo abaixo, o bloco do **pagamento**: conta (a pagadora padrão
do cartão) e dia (o vencimento), editáveis, e o **valor pago calculado**, que não se edita: é a
soma do que vai entrar (`02-dominio/importacao-conciliacao`, *classificar e efetivar*). Escolher
uma fatura diferente da sugerida mostra um aviso: *"o banco fechou esta fatura em <DTEND>; o
ciclo do cartão no sistema está diferente"*.

No resumo: o cartão, o banco, o período do arquivo, o total conferido (e se veio do arquivo
ou do que o usuário digitou) e as linhas de pagamento da fatura anterior, como informação.

**O grid tem grupos**, nesta ordem, cada um com o seu número:

| Grupo | O que mostra | Ação |
|---|---|---|
| **Novos** | Descrição editável (na parcela, já o texto-base, sem o `k/N`), data, valor e, na parcela, a marca `PARCELA 2/5 · CRIA 2 A 5` (ou `· ESTENDE`) | Classificar, ignorar, desfazer |
| **Já lançados à mão** | A linha do OFX e, abaixo, o lançamento sugerido (descrição, data, categoria) | Casa por padrão, sem categoria. **Lançar como novo** move a linha para Novos, e lá **voltar a casar** desfaz |
| **Parcelas já lançadas** | A parcela do OFX e a do parcelamento | Casam |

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
e por isso a tela não pergunta ao sair. A ignorada só passa a resolvida ao efetivar.

**O rodapé tem cinco números e o botão:**

| Total do arquivo | Classificado | Sem classificação | Ignorado | Total da fatura |
|---|---|---|---|---|
| O conferido | Com categoria ou casado | Vai para Pendências | Desta tela + de importações anteriores | O que fica no sistema, com o já importado |

**Efetivar importação** fica à direita (no celular, na largura toda). Ele pede confirmação numa
linha só (*"3 linhas entram (1 sem classificação, vão para Pendências) · 1 ignorada · total da
fatura R$ 210,00. Confirma?"*) e fica desabilitado sem fatura escolhida, com linha nova de
descrição vazia, sem o cartão usado ou, na fatura a criar, sem conta e dia do pagamento. Depois de
efetivar, as linhas descem para Resolvidas, e o aviso diz o que entrou, quantas ficaram em Pendências, quantas foram
ignoradas e o pagamento feito, com *complementar* quando for o caso.

Estados vazios, recusa e papel só leitura: como no boleto, com "fatura" no texto. A recusa de
soma mostra a soma lida, o total e a diferença.

## O extrato de conta (OFX)

Tem módulo e doc próprios: `docs/06-interface/importacao-extrato.md`.

## Onde a tela vive

No menu, logo abaixo do Extrato (`docs/06-interface/navegacao.md`).

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, documento guardado, origem, o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido e por que não é guardado | `05-integracoes/boleto-condominio`, `05-integracoes/holerite` |
| A linguagem visual | `06-interface/direcao-visual` |
| Onde a tela vive na navegação | `06-interface/navegacao` |
