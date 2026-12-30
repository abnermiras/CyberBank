---
id: 04-api/endpoints-importacoes-extrato
titulo: Endpoints da importacao de extrato
dono: contrato dos endpoints de leitura, rascunho e efetivacao do extrato de conta em OFX
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/ofx-conta, 04-api/convencoes]
status: ativo
---

# Endpoints da importação de extrato

Família do ambiente, sob `/api/v1/ambientes/{ambienteId}/importacoes/extratos-ofx`. A regra é de
`docs/02-dominio/importacao-conciliacao.md`; como o arquivo é lido, de
`docs/05-integracoes/ofx-conta.md`. Os das outras fontes estão em
`docs/04-api/endpoints-importacoes.md`. Valores em centavos, **com sinal**: saída é negativa.

Quem é só leitor recebe `403` nos três.

## `POST …/extratos-ofx/leituras`

Lê o arquivo e **guarda as linhas dele**, sem lançar nada. `multipart/form-data`: `arquivo` (até 1 MB), `contaId` e `perfil`
(`NUBANK` ou `GENERICO`). `documentoId`, `resolvidas` e o reabrir são de
`docs/04-api/endpoints-importacoes-documentos.md`.

```json
200 OK
{ "documentoId": 15, "contaId": 4, "perfil": "NUBANK",
  "periodo": { "de": "2026-11-01", "ate": "2026-11-30" },
  "saldos": { "inicialDoBanco": 500000, "finalDoBanco": 553073,
              "inicialDoSistema": 500000, "finalDoSistema": 442000 },
  "abertura": { "diaAtual": "2026-12-13", "saldoAtual": 777700,
                "dia": "2026-10-31", "saldo": 500000 },
  "rendimentoFora": 0,
  "itens": [
    { "chave": "9f2c…", "data": "2026-11-12", "descricao": "CONDOMINIO EXEMPLO",
      "valor": -58000, "tipo": "COMUM", "estado": "ABERTA", "meioId": 7,
      "casamento": { "tipo": "BOLETO", "lancamentoIds": [31, 32], "data": "2026-11-12",
                     "valor": -58000, "lancado": -58000, "descricao": "Agua" },
      "rascunho": { "chave": "9f2c…", "decisao": null, "categoriaId": null,
                    "outraContaId": null, "descricao": null } } ],
  "resolvidas": [] }
```

| Campo | Nota |
|---|---|
| `saldos.inicialDoBanco`, `finalDoBanco` | Nulos quando o arquivo não traz o saldo do fim do período |
| `saldos.*DoSistema` | **Já contam a abertura proposta.** O final não conta as linhas abertas |
| `abertura` | A mudança proposta, com o antes e o depois. Nula quando não há o que mudar |
| `rendimentoFora` | O rendimento que não virou linha, porque o período não é um mês fechado |
| `itens[].tipo` | `COMUM`, `PAGAMENTO_DE_FATURA` ou `RENDIMENTO` |
| `itens[].estado` | `ABERTA`, `JA_IMPORTADA` ou `IGNORADA` |
| `itens[].meioId` | O meio da conta deduzido do texto, ou nulo |
| `itens[].casamento` | A sugestão. `lancado` é a soma dos lançamentos: difere de `valor` quando o usuário não lançou todas as linhas do documento |

**Erros:** `VALIDACAO`, `NAO_ENCONTRADO`, `CONTA_NAO_E_CORRENTE`, `CONTA_INATIVA`,
`OFX_INVALIDO`, `DOCUMENTO_DE_OUTRO_TIPO`.

## `PUT …/extratos-ofx/rascunho`

Guarda a escolha de uma ou mais linhas, pela `chave`. Não lança nada.

```json
{ "contaId": 4, "chaves": ["9f2c…"], "acao": "TRANSFERIR", "outraContaId": 9 }
```

| `acao` | Pede | Efeito |
|---|---|---|
| `CLASSIFICAR` | `categoriaId` | Lançar com a categoria |
| `LANCAR_COMO_NOVO` | — | Lançar, recusando o casamento sugerido |
| `CASAR` | — | Voltar ao casamento sugerido |
| `TRANSFERIR` | `outraContaId` | Transferência com a outra conta |
| `IGNORAR`, `ADIAR` | — | Ignorar, ou deixar para depois |
| `LIMPAR` | — | Sem escolha: volta o padrão da linha |
| `DESCREVER` | `descricao` | Em branco, volta a do arquivo |

Resposta: `200` com `itens`, o rascunho de cada chave.

## `POST …/extratos-ofx/lancamentos`

Efetiva tudo **numa transação só**.

```json
{ "contaId": 4, "de": "2026-11-01", "ate": "2026-11-30",
  "saldoInicial": 500000, "redefinirAbertura": true,
  "itens": [
    { "chave": "41ab…", "data": "2026-11-03", "descricao": "PADARIA", "valor": -4250,
      "tipo": "COMUM", "decisao": "LANCAR", "categoriaId": 12, "meioId": 6 },
    { "chave": "9f2c…", "data": "2026-11-12", "descricao": "CONDOMINIO EXEMPLO",
      "valor": -58000, "tipo": "COMUM", "decisao": "CASAR", "lancamentoIds": [31, 32] } ],
  "ignoradas": ["e8d0…"] }
```

```json
201 Created
{ "itens": [ { "chave": "41ab…", "decisao": "LANCAR", "lancamentoIds": [402] },
             { "chave": "9f2c…", "decisao": "CASAR", "lancamentoIds": [31, 32] } ],
  "ignoradas": ["e8d0…"], "aberturaRedefinida": true, "saldoDoSistema": 553073 }
```

| Campo | Nota |
|---|---|
| `itens[].decisao` | `LANCAR`, `CASAR` ou `TRANSFERIR`. A linha para depois não é enviada, e a ignorada vai em `ignoradas` |
| `itens[].categoriaId` | Opcional. Sem ela, o lançamento nasce pendente |
| `itens[].meioId` | Obrigatório ao lançar linha `COMUM`. Tem de ser da conta |
| `itens[].lancamentoIds` | O servidor **recalcula** os casamentos e recusa o que não serve mais |
| `redefinirAbertura` | O servidor recalcula a proposta. Se não há o que mudar, nada muda |
| Resposta `saldoDoSistema` | O saldo realizado da conta em `ate` |

**Erros:** `VALIDACAO` (422, todos de uma vez: lançar ou transferir pagamento de fatura, sem meio,
sem outra conta, sem descrição, chave ou lançamento repetido, lote vazio), `NAO_ENCONTRADO`,
`CONTA_NAO_E_CORRENTE`, `LINHA_JA_LANCADA` (409), `CASAMENTO_INVALIDO` (409), e os do lançamento e
da transferência. **Nada entra.**

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| O que cada decisão faz e com o que a linha casa | `02-dominio/importacao-conciliacao` |
| Como o arquivo é lido e a chave de cada linha | `05-integracoes/ofx-conta` |
| A tela | `06-interface/importacao-extrato` |
