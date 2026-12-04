---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: o tipo, a conta, o envio e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio]
status: ativo
---

# Importação

A tela em que o usuário **sobe um arquivo** (por enquanto, boleto de condomínio) e transforma
as linhas lidas em lançamentos, **um lote de cada vez**, até não sobrar nada.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela.

**Existe**, na rota `#/importacao` (`static/assets/js/telas/importacao.js`), sobre os endpoints
de `docs/04-api/endpoints-importacoes.md`.

## As quatro etapas, nesta ordem

| Etapa | O que mostra | Regra |
|---|---|---|
| **1. Tipo** | Combo dos tipos de documento | Hoje, só **Boleto Condomínio - Neon** |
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

## Onde a tela vive

Rota própria, sem item no rail. A porta é o botão **Importar** no Extrato
(`docs/06-interface/navegacao.md`).

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, regra do salvar, origem, o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido e por que não é guardado | `05-integracoes/boleto-condominio` |
| A linguagem visual | `06-interface/direcao-visual` |
| Onde a tela vive na navegação | `06-interface/navegacao` |
