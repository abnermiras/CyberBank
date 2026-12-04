---
id: 06-interface/importacao
titulo: Importação
dono: a tela de importar arquivo: o upload, a lista de importações e o grid em que se escolhe o que vira lançamento
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio]
status: rascunho
---

# Importação

A tela em que o usuário **sobe arquivos** (por enquanto, boleto de condomínio) e transforma
as linhas lidas em lançamentos, **um lote de cada vez**, até não sobrar nada.

Toda regra é de `docs/02-dominio/importacao-conciliacao.md`. Aqui fica só o que é decisão de
tela.

**Ainda não existe.**

## As três partes

| Parte | O que mostra | O que se faz |
|---|---|---|
| **Envio** | Área de soltar arquivo e botão de escolher; aceita vários de uma vez | Subir um ou mais PDFs |
| **Importações** | Uma linha por arquivo: competência ou vencimento, valor do documento, resultado da leitura, quantos itens faltam lançar | Abrir uma importação; ver o motivo de um `NAO_RECONHECIDO` |
| **Grid** | Os itens `A_LANCAR` da importação aberta | Marcar, categorizar e salvar |

A lista de importações mostra primeiro as que têm item a lançar. As concluídas ficam abaixo:
o arquivo continua guardado e consultável.

## O grid

| Coluna | Conteúdo |
|---|---|
| ☐ | Checkbox de seleção; o cabeçalho marca e desmarca todos |
| Descrição | Como lida no boleto |
| Data | O vencimento — igual em todas as linhas do mesmo boleto |
| Valor | Em reais, alinhado à direita |

Acima do grid: o valor do documento e a soma das linhas. Em `LIDO_COM_DIFERENCA`, a diferença
aparece em destaque, **antes** de qualquer salvar. O usuário pode lançar mesmo assim; o
sistema não esconde que a leitura ficou incompleta.

## Salvar

Abaixo do grid, uma barra com:

| Campo | Regra |
|---|---|
| Conta | Contas em que o usuário pode lançar; o salvar usa o meio `BOLETO` dela |
| Categoria | Obrigatória; escolhe a categoria e a subcategoria |
| **Salvar (n)** | Desabilitado com zero itens marcados ou sem categoria; o número diz quantos lançamentos vão nascer |

Ao salvar, os itens lançados **saem do grid**, e conta e categoria voltam vazias. O
usuário repete com o próximo grupo (água e gás numa categoria, taxa e fundo de reserva em
outra) até o grid esvaziar.

**Descartar (n)** fica ao lado do salvar, para as linhas que não devem virar lançamento.
Pede confirmação, porque o item some do grid.

## Estados vazios e de erro

| Situação | O que a tela diz |
|---|---|
| Nenhuma importação | Convite para subir o primeiro boleto |
| Arquivo repetido | "Este arquivo já foi importado em <data>" e o link para a importação |
| Mesmo boleto em outro arquivo | "Este boleto (vencimento <data>, <valor>) já foi importado" |
| `NAO_RECONHECIDO` | O motivo, e que o arquivo ficou guardado |
| Grid vazio | "Tudo lançado" e a volta para a lista |

## Decisões em aberto

| Pergunta | Depende de |
|---|---|
| Onde a tela entra na navegação: item próprio, ou ação a partir do Extrato | `06-interface/navegacao.md` |
| Edição da descrição no grid | decisão em aberto do `importacao-conciliacao.md` |
| Visualizar o PDF guardado dentro da tela, ou só baixar | custo no Pi e na tela |

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, situação, regra do salvar, idempotência | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido | `05-integracoes/boleto-condominio` |
| A linguagem visual | `06-interface/direcao-visual` |
| Onde a tela vive na navegação | `06-interface/navegacao` |
