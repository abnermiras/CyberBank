---
id: 03-dados/catalogo-tabelas-da-importacao
titulo: Catalogo de tabelas da importacao
dono: definicao coluna a coluna do documento importado e das linhas dele, de origem_de_importacao, dos rascunhos e da linha de extrato, com constraints, indices e politicas
ler-junto: [03-dados/catalogo-tabelas-do-ambiente, 02-dominio/importacao-conciliacao]
status: ativo
---

# Catálogo de tabelas da importação

`documento_importado`, `linha_importada`, `origem_de_importacao`, `rascunho_de_fatura_ofx`,
`linha_de_extrato`, `linha_de_extrato_lancamento` e `rascunho_de_extrato`. Todas são **da família do ambiente** — têm
`ambiente_id` e política de RLS por ambiente, como as de
`docs/03-dados/catalogo-tabelas-do-ambiente.md` —, e saíram para cá quando aquele doc passou das
300 linhas do `CONVENTIONS`, pelo mesmo corte por assunto do catálogo do cartão.

As convenções de tipo e o padrão de RLS continuam sendo de
`docs/03-dados/catalogo-tabelas.md` e `docs/03-dados/modelo-de-dados.md`.

## `documento_importado` — família do ambiente (`V024`)

O cabeçalho de um arquivo lido (`ADR-0022`). **O arquivo e o nome dele não são guardados.**

| Coluna | Tipo | Nulo | Nota |
|---|---|---|---|
| `id` | `bigint` identity | não | PK |
| `ambiente_id`, `conta_id` | `bigint` | não | FKs com `ON DELETE CASCADE`. A conta escolhida no envio |
| `fonte` | `varchar(40)` | não | `BOLETO_CONDOMINIO_NEON`, `HOLERITE`, `OFX_CARTAO` ou `OFX_CONTA` |
| `identidade` | `varchar(64)` | sim | Só dígitos. Obrigatória no boleto e no holerite, proibida no OFX |
| `competencia`, `vencimento` | `varchar(10)`, `date` | sim | Do boleto. No holerite, as datas e os totais saem da identidade |
| `perfil` | `varchar(20)` | sim | O banco. Só no OFX, e obrigatório nele |
| `periodo_de`, `periodo_ate` | `date` | sim | Do OFX. Obrigatórios no extrato |
| `total_centavos`, `conferido_por` | `bigint`, `varchar(10)` | sim | Da fatura: o total e quem o conferiu, `ARQUIVO` ou `USUARIO` |
| `saldo_inicial_centavos`, `saldo_final_centavos` | `bigint` | sim | Do extrato. Nulos quando o arquivo não traz |
| `rendimento_fora_centavos` | `bigint` | não | Do extrato. Default `0` |
| `lido_em` | `timestamptz` | não | A última leitura |

`uq_documento_importado_identidade` `(ambiente_id, fonte, identidade)` e
`uq_documento_importado_extrato` `(ambiente_id, conta_id, periodo_de)`, parciais, impedem dois
documentos do mesmo arquivo. A fatura não tem único: quem decide é a comparação das linhas
(`docs/02-dominio/importacao-conciliacao.md`, *O documento guardado*).

## `linha_importada` — família do ambiente (`V024`)

| Coluna | Tipo | Nulo | Nota |
|---|---|---|---|
| `id` | `bigint` identity | não | PK |
| `ambiente_id` | `bigint` | não | FK → `ambiente`, `ON DELETE CASCADE` |
| `documento_id` | `bigint` | não | FK `(documento_id, ambiente_id)` → `documento_importado`, `ON DELETE CASCADE` |
| `posicao` | `integer` | não | A partir de 1, única no documento. No boleto e no holerite é a `linha` da origem |
| `tipo` | `varchar(20)` | não | `ITEM`, `PAGAMENTO` (da fatura anterior, só informação), `PAGAMENTO_DE_FATURA` ou `RENDIMENTO` |
| `chave` | `varchar(32)` | sim | A da transação, no OFX. Liga à origem e ao vínculo |
| `codigo` | `varchar(20)` | sim | O da verba do holerite |
| `data` | `date` | sim | A da transação, no OFX |
| `descricao`, `valor_centavos` | `text`, `bigint` | não | Os lidos. Do extrato, a descrição já limpa, sem CPF nem conta de terceiros |
| `meio` | `varchar(10)` | sim | O deduzido do texto do extrato |
| `parcela_numero`, `parcela_de`, `parcela_texto`, `compra` | | sim | A parcela da fatura |
| `ignorada` | `boolean` | não | Só no boleto e no holerite. Default `false` |

**Não há coluna de resolvida ou pendente**: isso se calcula da origem e do vínculo. RLS das duas
habilitado e forçado, `ambiente_id = app_ambiente_id()`, como a origem.

## `origem_de_importacao` — família do ambiente (`V019`, `V020`, `V021`, `V022`, `V024`)

O registro de que um lançamento nasceu de uma linha de um documento importado
(`docs/02-dominio/importacao-conciliacao.md`). **Não guarda valor, descrição nem nada do arquivo**.

| Coluna | Tipo | Nulo | Default | Nota |
|---|---|---|---|---|
| `id` | `bigint` identity | não | — | PK |
| `ambiente_id` | `bigint` | não | — | FK → `ambiente`, `ON DELETE CASCADE`. O ambiente do lançamento |
| `fonte` | `varchar(40)` | não | — | O tipo do documento: `BOLETO_CONDOMINIO_NEON`, `HOLERITE` (`V020`) ou `OFX_CARTAO` (`V021`) |
| `documento` | `varchar(64)` | não | — | A identidade do documento na fonte. No boleto, a linha digitável; no holerite, datas e totais — só dígitos. No `OFX_CARTAO`, a chave da transação, 32 caracteres hex (`docs/05-integracoes/ofx.md`) |
| `linha` | `smallint` | não | — | A posição da linha no documento, a partir de 1. No `OFX_CARTAO`, sempre 1: a chave já é da linha |
| `compra` | `varchar(32)` | sim | — | Só na parcela do `OFX_CARTAO`: a chave da compra parcelada, que acha o mesmo parcelamento nos meses seguintes (`V021`) |
| `lancamento_id` | `bigint` | sim (`V022`) | — | FK → `lancamento`, **`ON DELETE CASCADE`**. Nulo só na linha ignorada |
| `ignorada` | `boolean` | não | `false` | Só no `OFX_CARTAO`: a linha que o usuário ignorou ao efetivar. Não tem lançamento (`V022`) |
| `casada` | `boolean` | não | `false` | O lançamento já existia, e a linha só se ligou a ele (`V024`) |
| `criado_em` | `timestamptz` | não | `now()` | |

| Constraint | Protege |
|---|---|
| `uq_origem_de_importacao_linha` | `(ambiente_id, fonte, documento, linha)`. **É o que impede a mesma linha de virar dois lançamentos**, inclusive com dois cliques ao mesmo tempo. Serve também de índice para a leitura, que pergunta pelas linhas de um documento |
| `uq_origem_de_importacao_lancamento` | Um lançamento nasce de no máximo uma linha. Serve de índice para o `CASCADE` |
| `ck_origem_de_importacao_*` | `fonte` na lista fechada; `documento` só com dígitos (a mesma linha digitável escrita com pontos não fura a chave), ou hex de 32 no `OFX_CARTAO`; `compra` só no `OFX_CARTAO`; `linha > 0`; `ignorada` sem lançamento e só no `OFX_CARTAO`, e a não ignorada sempre com lançamento |
| `ix_origem_de_importacao_compra` | `(ambiente_id, compra)`, parcial onde há `compra`: a leitura do OFX pergunta pelas parcelas de uma compra |

**O `CASCADE` é o que devolve a linha ao grid quando o lançamento é excluído**, sem código no
pacote do lançamento. A ação referencial roda fora do RLS, então funciona com a política forçada.

**RLS:** habilitado e forçado, com uma política só, `ambiente_id = app_ambiente_id()`, **sem o
`OR` do `ADR-0004`**. A origem é do ambiente que importou: quem recebe a conta compartilhada vê o
lançamento, mas não precisa saber de que documento ele veio, e o mesmo boleto lido em outro
ambiente propõe todas as linhas de novo.

## `rascunho_de_fatura_ofx` — família do ambiente (`V022`)

A escolha do usuário sobre uma linha do OFX da fatura **antes de efetivar**
(`docs/02-dominio/importacao-conciliacao.md`, *classificar e efetivar*). **Não guarda valor, data
nem nada do arquivo**: só a chave da linha e a escolha. Some quando a linha é efetivada ou quando
fica sem escolha.

| Coluna | Tipo | Nulo | Default | Nota |
|---|---|---|---|---|
| `id` | `bigint` identity | não | — | PK |
| `ambiente_id` | `bigint` | não | — | FK → `ambiente`, `ON DELETE CASCADE` |
| `conta_id` | `bigint` | não | — | FK → `conta`, `ON DELETE CASCADE`. O cartão da leitura |
| `chave` | `varchar(32)` | não | — | A chave da transação, hex de 32 (`docs/05-integracoes/ofx.md`) |
| `categoria_id` | `bigint` | sim | — | FK `(categoria_id, ambiente_id)` → `categoria`, `ON DELETE SET NULL (categoria_id)` |
| `ignorada` | `boolean` | não | `false` | |
| `descricao` | `varchar(200)` | sim | — | A descrição editada; nula = a do arquivo |
| `lancar_como_novo` | `boolean` | não | `false` | A linha "lançada à mão" que o usuário quer como lançamento novo |
| `atualizado_em` | `timestamptz` | não | `now()` | |

| Constraint | Protege |
|---|---|
| `uq_rascunho_de_fatura_ofx_chave` | `(ambiente_id, chave)`: uma escolha por linha. Serve de índice para a leitura |
| `ck_rascunho_de_fatura_ofx_chave` | `chave` hex de 32 |
| `ck_rascunho_de_fatura_ofx_ignorada` | Ignorada não tem categoria |
| `ix_rascunho_de_fatura_ofx_conta` | `(ambiente_id, conta_id)` |

**RLS:** habilitado e forçado, `ambiente_id = app_ambiente_id()`, sem o `OR` do `ADR-0004`, como
a origem.

## `linha_de_extrato` — família do ambiente (`V023`, `V024`)

A linha do extrato de conta que já foi efetivada ou ignorada (`ADR-0021`). **Não guarda valor,
data nem texto.**

| Coluna | Tipo | Nulo | Default | Nota |
|---|---|---|---|---|
| `id` | `bigint` identity | não | — | PK |
| `ambiente_id` | `bigint` | não | — | FK → `ambiente`, `ON DELETE CASCADE` |
| `conta_id` | `bigint` | não | — | FK → `conta`, `ON DELETE CASCADE` |
| `chave` | `varchar(32)` | não | — | Hex de 32 (`docs/05-integracoes/ofx-conta.md`) |
| `ignorada` | `boolean` | não | `false` | |
| `casada` | `boolean` | não | `false` | Casou com lançamento que já existia (`V024`) |
| `criado_em` | `timestamptz` | não | `now()` | |

`uq_linha_de_extrato_chave` `(ambiente_id, chave)` impede efetivar a mesma linha duas vezes.
`uq_linha_de_extrato_ambiente` `(id, ambiente_id)` existe para a FK composta da tabela seguinte.

## `linha_de_extrato_lancamento` — família do ambiente (`V023`)

O vínculo da linha com **um ou mais** lançamentos.

| Coluna | Tipo | Nulo | Nota |
|---|---|---|---|
| `id` | `bigint` identity | não | PK |
| `ambiente_id` | `bigint` | não | FK → `ambiente`, `ON DELETE CASCADE` |
| `linha_id` | `bigint` | não | FK `(linha_id, ambiente_id)` → `linha_de_extrato`, `ON DELETE CASCADE` |
| `lancamento_id` | `bigint` | não | FK → `lancamento`, **`ON DELETE CASCADE`** |

`uq_linha_de_extrato_lancamento` `(lancamento_id, ambiente_id)`: um lançamento casa com uma linha
só. Linha não ignorada sem nenhum vínculo conta como **aberta**: é o `CASCADE` do lançamento que
a devolve ao grid.

## `rascunho_de_extrato` — família do ambiente (`V023`)

A escolha sobre uma linha do extrato antes de efetivar. Some quando a linha é efetivada.

| Coluna | Tipo | Nulo | Nota |
|---|---|---|---|
| `id` | `bigint` identity | não | PK |
| `ambiente_id`, `conta_id` | `bigint` | não | FKs com `ON DELETE CASCADE` |
| `chave` | `varchar(32)` | não | Única por ambiente, hex de 32 |
| `decisao` | `varchar(20)` | sim | `LANCAR`, `CASAR`, `TRANSFERIR`, `IGNORAR` ou `ADIAR`. Nula = o padrão da linha |
| `categoria_id` | `bigint` | sim | FK `(categoria_id, ambiente_id)` → `categoria`. Só com `LANCAR` |
| `outra_conta_id` | `bigint` | sim | FK → `conta`, `ON DELETE CASCADE`. Obrigatória com `TRANSFERIR`, proibida fora |
| `descricao` | `varchar(200)` | sim | A editada; nula = a do arquivo |
| `atualizado_em` | `timestamptz` | não | Default `now()` |

**RLS das três:** habilitado e forçado, `ambiente_id = app_ambiente_id()`, como a origem.
