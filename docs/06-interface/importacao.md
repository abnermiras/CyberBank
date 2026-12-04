---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: o tipo, a conta, o envio e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio]
status: rascunho
---

# Importação

A tela em que o usuário **sobe um arquivo** (por enquanto, boleto de condomínio) e transforma
as linhas lidas em lançamentos, **um lote de cada vez**, até não sobrar nada.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela.

**Ainda não existe.**

## As quatro etapas, nesta ordem

| Etapa | O que mostra | Regra |
|---|---|---|
| **1. Tipo** | Combo dos tipos de documento | Hoje, só **Boleto Condomínio - Neon** |
| **2. Conta** | Combo das contas em que o usuário pode lançar **e que têm meio `BOLETO` ativo** | Só aparece depois do tipo. Vazio → diz por quê e aponta onde se cria o meio na conta |
| **3. Envio** | Área de soltar arquivo e botão de escolher | **Um PDF.** Só habilita com tipo e conta escolhidos |
| **4. Grid** | Os itens lidos que ainda não viraram lançamento | Marcar, categorizar, salvar ou ignorar |

Combo de contas vazio sem explicação parece tela quebrada — por isso a frase e o caminho.

## O grid

| Coluna | Conteúdo |
|---|---|
| ☐ | Checkbox de seleção; o cabeçalho marca e desmarca todos |
| Descrição | Como lida no boleto, **editável na própria linha**. O que ficar escrito vai para o lançamento |
| Data | O vencimento — igual em todas as linhas do mesmo boleto |
| Valor | Em reais, alinhado à direita. Negativo aparece com sinal e vira **entrada** ao ser lançado |

Acima do grid: o tipo, a conta escolhida e o valor do documento.

Abaixo do grid, o rodapé:

| Total do documento | Lançado | Ignorado | Falta |
|---|---|---|---|

O grid termina quando **Falta** chega a zero.

## Salvar e ignorar

Uma barra abaixo do grid:

| Campo | Regra |
|---|---|
| Categoria | Obrigatória; escolhe a categoria e a subcategoria |
| **Salvar (n)** | Desabilitado com zero itens marcados ou sem categoria; o número diz quantos lançamentos vão nascer — **um por linha** |
| **Ignorar (n)** | Tira as linhas marcadas do grid sem lançar nada. Pede confirmação |

Ao salvar, os itens lançados **saem do grid** e a categoria volta vazia. A conta não muda: é
do documento. O usuário repete com o próximo grupo (água e gás numa categoria, condomínio e
fundo de reserva em outra) até o grid esvaziar.

A confirmação do ignorar diz a verdade: *"a linha some daqui; se você enviar este boleto de
novo, ela volta"*.

## Estados vazios e de erro

| Situação | O que a tela diz |
|---|---|
| Nada enviado | Convite para escolher o tipo e a conta e subir o boleto |
| Leitura recusada | O motivo, em uma frase. Nenhum grid; nada foi lançado |
| Boleto com todas as linhas já lançadas | "Todas as linhas deste boleto já foram lançadas" |
| Grid vazio depois de salvar | "Tudo resolvido", e a volta para um novo envio |
| Sair com linhas no grid | Aviso: o que foi salvo está salvo; as linhas restantes voltam se o boleto for enviado de novo |

## Decisões em aberto

| Pergunta | Depende de |
|---|---|
| Onde a tela entra na navegação: item próprio, ou ação a partir do Extrato | `06-interface/navegacao.md` |

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, regra do salvar, origem, o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido e por que não é guardado | `05-integracoes/boleto-condominio` |
| A linguagem visual | `06-interface/direcao-visual` |
| Onde a tela vive na navegação | `06-interface/navegacao` |
