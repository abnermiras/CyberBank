---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: o tipo, a conta, o envio e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio, 05-integracoes/holerite]
status: ativo
---

# Importação

A tela em que o usuário **sobe um arquivo** (boleto de condomínio ou holerite) e transforma
as linhas lidas em lançamentos, **um lote de cada vez**, até não sobrar nada.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela.

**Existe**, na rota `#/importacao` (`static/assets/js/telas/importacao.js`), sobre os endpoints
de `docs/04-api/endpoints-importacoes.md`. O holerite tem módulo próprio
(`importacao-holerite.js`) — ver *O holerite*. Daqui para baixo, até lá, a tela é a do boleto.

## As quatro etapas, nesta ordem

| Etapa | O que mostra | Regra |
|---|---|---|
| **1. Tipo** | Combo dos tipos de documento | **Boleto Condomínio - Neon** ou **Holerite** |
| **2. Conta** | Combo das contas em que o usuário pode lançar **e que têm meio `BOLETO` ativo** | Só aparece depois do tipo. Vazio → diz por quê e aponta onde se cria o meio na conta. Com **uma conta só**, ela já vem escolhida |
| **3. Envio** | Área de soltar arquivo e botão de escolher | **Um PDF.** Só habilita com tipo e conta escolhidos. Escolher o arquivo já envia: não há botão de ler. Arquivo vazio ou acima de 2 MB é recusado antes de sair do navegador |
| **4. Grid** | Os itens lidos que ainda não viraram lançamento | Marcar, categorizar, salvar ou ignorar |

Combo de contas vazio sem explicação parece tela quebrada — por isso a frase e o caminho.

Com o grid na tela, **tipo e conta travam**: são do documento lido. Para trocar, *Enviar outro*.

## O grid

| Coluna | Conteúdo |
|---|---|
| ☐ | Checkbox de seleção; o cabeçalho marca e desmarca todos |
| Descrição | Como lida no boleto, **editável na própria linha**. O que ficar escrito vai para o lançamento |
| Data | O vencimento — igual em todas as linhas do mesmo boleto |
| Valor | Em reais, alinhado à direita. Negativo aparece com sinal e vira **entrada** ao ser lançado |

Acima do grid: o tipo, a conta escolhida, o valor do documento, o vencimento, a competência e o
nosso número.

O **Lançado** começa com o que já tinha origem antes deste envio (`valorJaLancado`) e soma o que
se salva na tela; o **Ignorado** é só desta tela, e por isso volta a zero num novo envio. Os quatro
números levam sinal, e Lançado + Ignorado + Falta = Total sempre.

Abaixo do grid, o rodapé:

| Total do documento | Lançado | Ignorado | Falta |
|---|---|---|---|

O grid termina quando **Falta** chega a zero.

## Salvar e ignorar

Uma barra abaixo do grid:

| Campo | Regra |
|---|---|
| Categoria | Obrigatória. **Um campo só, com `optgroup`**, como no quick-add (`navegacao.md`): o painel é estreito e o campo vale para o lote inteiro. Lista só as categorias do **sentido das linhas marcadas** — de saída por padrão, de entrada quando só linhas negativas estão marcadas |
| **Salvar (n)** | Desabilitado com zero itens marcados, sem categoria, com linha marcada de descrição vazia, ou com **linhas de saída e de entrada marcadas juntas**; o número diz quantos lançamentos vão nascer — **um por linha** |
| **Ignorar (n)** | Tira as linhas marcadas do grid sem lançar nada. Pede confirmação |

Ao salvar, os itens lançados **saem do grid** e a categoria volta vazia. A conta não muda: é
do documento. O usuário repete com o próximo grupo (água e gás numa categoria, condomínio e
fundo de reserva em outra) até o grid esvaziar.

**Saída e entrada não salvam no mesmo lote**, porque categoria tem um sentido só
(`docs/02-dominio/categoria.md`) e o lote leva uma categoria. A tela não divide o lote sozinha:
ela diz *"salve cada sentido num lote"* e espera — dividir em silêncio daria a metade do lote
uma categoria que o usuário não escolheu para ela.

A confirmação do ignorar diz a verdade: *"a linha some daqui; se você enviar este boleto de
novo, ela volta"*.

## Estados vazios e de erro

| Situação | O que a tela diz |
|---|---|
| Nada enviado | Convite para escolher o tipo e a conta e subir o boleto |
| Leitura recusada | O motivo, em uma frase (a do código, em `api.js`). Nenhum grid; nada foi lançado |
| Boleto com todas as linhas já lançadas | "Todas as linhas deste boleto já foram lançadas" |
| Grid vazio depois de salvar | "Tudo resolvido", e dois caminhos: novo envio ou o Extrato |
| Sair com linhas no grid | Aviso: o que foi salvo está salvo; as linhas restantes voltam se o boleto for enviado de novo. A frase fica fixa no rodapé do grid, e fechar ou recarregar a aba pede confirmação ao navegador. Trocar de tela dentro do app não pergunta: a rota não tem como ser segurada, e a frase já disse o que acontece |
| Papel só leitura | O botão Importar não aparece no Extrato; a rota aberta direto diz que importar lança, e por isso não está disponível |

## O holerite

Escolher **Holerite** no tipo troca as etapas 2 a 4 pelas do holerite; o tipo, o aviso e a regra
do arquivo descartado são os mesmos. Ele não reaproveita o grid do boleto, porque o documento
não diz o sentido de nenhuma linha.

| Etapa | Regra |
|---|---|
| **2. Conta** | Contas `CORRENTE` ativas com **algum meio ativo**. Vazio → diz por quê e aponta o Cadastro. Com uma só, já vem escolhida |
| **3. Envio** | Igual ao do boleto: um PDF, escolher já envia, vazio ou acima de 2 MB recusado no navegador |
| **4. Grid** | Descrição editável, data de pagamento e valor **sem sinal**. Nenhuma linha vem com sentido sugerido |

Acima do grid: a conta, a referência, a data de pagamento e os três totais do holerite
(vencimentos, descontos, líquido), para o usuário conferir o que lança.

**A barra do lote tem três campos**, nesta ordem:

| Campo | Regra |
|---|---|
| Sentido | Entrada ou saída, **sem padrão**. Sem ele, a categoria fica desabilitada e a dica diz que o holerite não informa |
| Categoria | A mesma lista com `optgroup` do boleto, filtrada pelo sentido escolhido |
| Meio | Os meios ativos da conta. Com um só, vem escolhido; na **saída**, vem **Desconto em folha** se a conta tiver. Na entrada não há sugestão |

**Salvar (n)** exige linha marcada, os três campos e descrição em toda marcada. Salvo, as linhas
saem do grid e os três campos voltam vazios: o próximo lote costuma ser de outro sentido.

O rodapé é o do boleto, com **Total das linhas** (vencimentos + descontos) no lugar do total do
documento. Debaixo do **Lançado**, depois do primeiro salvar, a tela mostra quanto entrou e quanto
saiu nesta tela — o que já estava lançado antes do envio não tem sentido conhecido, e fica só no
número.

Estados vazios, recusa, ignorar, sair com linhas no grid e papel só leitura: como no boleto,
com "holerite" no texto. As mensagens de recusa que falam do documento têm versão do holerite.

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
