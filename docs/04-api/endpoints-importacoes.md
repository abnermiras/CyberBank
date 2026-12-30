---
id: 04-api/endpoints-importacoes
titulo: Endpoints de importacoes
dono: contrato dos endpoints de leitura de documento e de lancamento dos itens lidos
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio, 05-integracoes/holerite, 05-integracoes/ofx, 04-api/convencoes]
status: ativo
---

# Endpoints de importações

Família do ambiente, sob `/api/v1/ambientes/{ambienteId}/importacoes` (`docs/04-api/convencoes.md`).
A regra é de `docs/02-dominio/importacao-conciliacao.md`; como o PDF é lido, de
`docs/05-integracoes/boleto-condominio.md`. O extrato de conta está em
`docs/04-api/endpoints-importacoes-extrato.md`.

**São dois passos.** Ler guarda as linhas do documento e devolve as que falta resolver; lançar cria
os lançamentos com origem. **Quem é só leitor recebe `403` nos dois.** Listar, reabrir, ignorar e
remover são de `docs/04-api/endpoints-importacoes-documentos.md`, que também é dono de
`documentoId` e `resolvidas`, presentes nas quatro leituras.

## `POST /api/v1/ambientes/{ambienteId}/importacoes/leituras`

Lê um documento, **guarda as linhas dele** e devolve **os itens pendentes neste ambiente**. O
arquivo não é guardado. Reenviar o mesmo documento mantém o `documentoId`.

`multipart/form-data`, com três partes:

| Parte | Valor |
|---|---|
| `tipo` | `BOLETO_CONDOMINIO_NEON` |
| `contaId` | A conta `CORRENTE` ativa que paga |
| `arquivo` | O PDF, até **2 MB** |

```
POST /api/v1/ambientes/1/importacoes/leituras
Content-Type: multipart/form-data; boundary=...

tipo=BOLETO_CONDOMINIO_NEON
contaId=3
arquivo=<boleto.pdf>

200 OK
{ "documentoId": 12, "tipo": "BOLETO_CONDOMINIO_NEON", "contaId": 3,
  "documento": "23791234546789012345767890123457513000000058000",
  "competencia": "12/2025",
  "vencimento": "2025-12-19",
  "valor": 58000,
  "valorJaLancado": 42000,
  "itens": [
    { "linha": 1, "grupo": "Gás", "descricao": "Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0", "valor": 8000 },
    { "linha": 4, "grupo": "Tx.Leitura", "descricao": "Tx.Leitura 12/2025", "valor": 800 },
    { "linha": 5, "grupo": "Água", "descricao": "Água 7,0000m³ (Leit.200,0000-207,0000)", "valor": 7200 }
  ],
  "resolvidas": [ … ] }
```

*(Exemplo fictício: as linhas 2 e 3 já foram lançadas neste ambiente, e por isso vêm em
`resolvidas`.)*

| Campo | Nota |
|---|---|
| `documento` | A identidade do documento: a linha digitável só com dígitos. A tela a devolve no lançar |
| `vencimento` | Lido da linha digitável. É a `dataEvento` de todo lançamento que sair deste documento |
| `valor` | O valor do documento, em centavos. Já conferido contra a soma das linhas |
| `valorJaLancado` | A soma, **com sinal**, das linhas que já têm origem neste ambiente. As ignoradas não contam |
| `itens[].grupo` | O nome que a mesma cobrança tem em todos os meses. Só serve para a tela juntar linhas de vários boletos |
| `itens[].valor` | Em centavos, **com sinal**: negativo é crédito e vira `ENTRADA` ao ser lançado |
| `itens` | Só as pendentes. Vazio quando todas foram lançadas ou ignoradas |

**Erros:**

| Código | Quando |
|---|---|
| `ARQUIVO_INVALIDO` (422) | Corpo que não é `multipart`, sem arquivo, arquivo vazio, acima de 2 MB ou sem a assinatura `%PDF` |
| `PDF_ILEGIVEL` (422) | Malformado, com senha, com mais de 5 páginas ou sem texto |
| `DOCUMENTO_DE_OUTRO_TIPO` (422) | Não é um documento do tipo escolhido |
| `COMPOSICAO_NAO_CONFERE` (422) | É do tipo, mas a leitura não fecha. **Nenhum item volta** |
| `VALIDACAO` (422) | Sem `tipo` ou sem `contaId` |
| `NAO_ENCONTRADO` (404), `CONTA_NAO_E_CORRENTE` (409), `CONTA_INATIVA` (409) | A conta |
| `CORPO_INVALIDO` (400) | `tipo` fora da lista |

## `POST /api/v1/ambientes/{ambienteId}/importacoes/lancamentos`

Lança os itens classificados, de **um ou vários documentos**: um lançamento por item, no meio
`BOLETO` escolhido, cada um com a sua categoria, numa transação só. Ou entram todos, ou nenhum.

```
POST /api/v1/ambientes/1/importacoes/lancamentos
{ "tipo": "BOLETO_CONDOMINIO_NEON",
  "meioId": 2,
  "itens": [
    { "documento": "23791234546789012345767890123457513000000058000", "linha": 2,
      "descricao": "Condomínio de dezembro", "valor": 40000, "categoriaId": 9 },
    { "documento": "23791234546789012345767890123457413310000058000", "linha": 2,
      "descricao": "Condomínio 01/2026", "valor": 40000, "categoriaId": 9 }
  ] }

201 Created
Location: /api/v1/ambientes/1/lancamentos
{ "itens": [
    { "documento": "23791234546789012345767890123457513000000058000", "linha": 2,
      "lancamentoId": 101, "sentido": "SAIDA", "valor": 40000,
      "dataEvento": "2025-12-19", "situacao": "REALIZADO" },
    { "documento": "23791234546789012345767890123457413310000058000", "linha": 2,
      "lancamentoId": 102, "sentido": "SAIDA", "valor": 40000,
      "dataEvento": "2026-01-19", "situacao": "REALIZADO" }
  ] }
```

| Campo | Nota |
|---|---|
| `meioId` | O meio `BOLETO` da conta escolhida antes do envio. A tela acha o meio pela lista de `meios-de-pagamento` |
| `itens[].documento` | A identidade que a leitura devolveu. Cada item leva a sua |
| `itens[].categoriaId` | **Obrigatória.** Tem de servir ao sentido do item: negativo é `ENTRADA` (`CATEGORIA_DE_OUTRO_SENTIDO`) |
| `itens[].descricao` | A do grid, editada ou não. É a que fica no lançamento |
| `itens[].valor` | O lido, **com sinal**. A tela não deixa editar |
| `dataEvento` | **Não vem na requisição**: sai do vencimento da linha digitável do `documento` de cada item |

**O servidor confia no `valor` e na `linha` que a tela devolve**, sem conferir com a linha guardada. O
que isso deixa fazer é só o que o lançamento manual já deixa: lançar um valor qualquer no próprio
ambiente. A chave de origem continua impedindo a mesma linha duas vezes.

**Erros:**

| Código | Quando |
|---|---|
| `VALIDACAO` (422) | Todos de uma vez: `tipo`, `meioId`, `itens` vazio, e por item `itens[i].documento` (linha digitável inválida), `itens[i].linha` (ausente, menor que 1 ou `REPETIDA` no mesmo documento), `itens[i].descricao`, `itens[i].valor` (zero), `itens[i].categoriaId` |
| `NAO_ENCONTRADO` (404) | O meio não existe ou não é acessível |
| `MEIO_NAO_E_BOLETO` (409) | O meio não é `BOLETO` |
| `LINHA_JA_LANCADA` (409) | Alguma das linhas já tem origem neste ambiente. **Nada do lote entra** |
| `MEIO_INATIVO`, `CONTA_INATIVA`, `CATEGORIA_NAO_ESCOLHIVEL`, `CATEGORIA_DE_OUTRO_SENTIDO` | Os do lançamento (`docs/04-api/endpoints-lancamentos.md`) |

## Holerite

O holerite tem endpoints próprios, sob `.../importacoes/holerites`, e não passa pelos do boleto
(`docs/05-integracoes/holerite.md`). Os dois passos são os mesmos.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/holerites/leituras`

`multipart/form-data`, com `contaId`, a conta `CORRENTE` ativa que recebe, e `arquivo`, o PDF, até
**2 MB**.

```
200 OK
{ "documentoId": 13, "contaId": 3,
  "documento": "20270331202703000000500000000000275000",
  "referencia": "03/2027",
  "dataPagamento": "2027-03-31",
  "totalVencimentos": 500000,
  "totalDescontos": 275000,
  "liquido": 225000,
  "valorJaLancado": 200000,
  "itens": [
    { "linha": 1, "codigo": "0010", "descricao": "Salário Base", "valor": 500000 },
    { "linha": 3, "codigo": "5500", "descricao": "IR Retido", "valor": 30000 },
    { "linha": 4, "codigo": "5560", "descricao": "INSS", "valor": 45000 }
  ],
  "resolvidas": [ … ] }
```

*(Exemplo fictício: a linha 2 já foi lançada neste ambiente.)*

| Campo | Nota |
|---|---|
| `documento` | A identidade do holerite: datas e totais, só dígitos. A tela a devolve no lançar |
| `dataPagamento` | É a `dataEvento` de todo lançamento que sair deste holerite |
| `totalVencimentos`, `totalDescontos`, `liquido` | Os da linha `TOTAIS`, já conferidos. Só para a tela comparar |
| `valorJaLancado` | A soma das linhas que já têm origem neste ambiente. As ignoradas não contam |
| `itens[].codigo` | O código da verba, 4 dígitos. Só serve para a tela juntar linhas de vários holerites |
| `itens[].valor` | Em centavos, **sempre positivo**. O documento não diz se é entrada ou saída |

**Erros:** `ARQUIVO_INVALIDO`, `PDF_ILEGIVEL`, `DOCUMENTO_DE_OUTRO_TIPO` (não é o layout do
holerite), `COMPOSICAO_NAO_CONFERE` e os da conta, com o mesmo significado da leitura do boleto.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/holerites/lancamentos`

Lança os itens classificados, de **um ou vários holerites**: um lançamento por item, cada um com
o **seu sentido, categoria e meio**, numa transação só. Ou entram todos, ou nenhum.

```
POST /api/v1/ambientes/1/importacoes/holerites/lancamentos
{ "itens": [
    { "documento": "20270315202703000000200000000000000000", "linha": 1,
      "descricao": "Adiant Quinzenal", "valor": 200000,
      "sentido": "ENTRADA", "categoriaId": 9, "meioId": 6 },
    { "documento": "20270331202703000000500000000000275000", "linha": 2,
      "descricao": "Adiant Quinzenal", "valor": 200000,
      "sentido": "SAIDA", "categoriaId": 12, "meioId": 7 }
  ] }

201 Created
Location: /api/v1/ambientes/1/lancamentos
{ "itens": [
    { "documento": "20270315202703000000200000000000000000", "linha": 1,
      "lancamentoId": 201, "sentido": "ENTRADA", "valor": 200000,
      "dataEvento": "2027-03-15", "situacao": "REALIZADO" },
    { "documento": "20270331202703000000500000000000275000", "linha": 2,
      "lancamentoId": 202, "sentido": "SAIDA", "valor": 200000,
      "dataEvento": "2027-03-31", "situacao": "REALIZADO" }
  ] }
```

| Campo | Nota |
|---|---|
| `itens[].documento` | A identidade que a leitura devolveu. Cada item leva a sua |
| `itens[].sentido`, `itens[].categoriaId`, `itens[].meioId` | **Obrigatórios**, por item. A categoria tem de servir ao sentido, e o meio tem de mover conta `CORRENTE` |
| `dataEvento` | **Não vem na requisição**: sai da data de pagamento dentro do `documento` de cada item |

**Quebra de contrato, decidida em 21/12/2026:** até então o corpo levava um `documento`, um
`sentido`, um `meioId` e uma `categoriaId` para todos os itens. O único consumidor é a tela, que
mudou junto para o envio de vários holerites.

**Erros:**

| Código | Quando |
|---|---|
| `VALIDACAO` (422) | Todos de uma vez: `itens` vazio, e por item `documento` (fora do formato), `linha` (ausente, menor que 1 ou `REPETIDA` no mesmo documento), `descricao`, `valor` (zero ou negativo), `sentido`, `categoriaId`, `meioId` |
| `SENTIDO_NAO_CONFERE` (422) | Num mesmo documento, as entradas passam do total de vencimentos ou as saídas passam do de descontos. **Nada do lote entra** |
| `CORPO_INVALIDO` (400) | `sentido` fora de `ENTRADA`/`SAIDA` |
| `NAO_ENCONTRADO` (404) | O meio não existe ou não é acessível |
| `MEIO_FORA_DA_CONTA_CORRENTE` (409) | O meio não move conta `CORRENTE` |
| `LINHA_JA_LANCADA` (409) | Alguma das linhas já tem origem neste ambiente. **Nada do lote entra** |
| `MEIO_INATIVO`, `CONTA_INATIVA`, `CATEGORIA_NAO_ESCOLHIVEL`, `CATEGORIA_DE_OUTRO_SENTIDO` | Os do lançamento |

## Fatura de cartão (OFX)

Endpoints próprios, sob `.../importacoes/faturas-ofx` (`docs/05-integracoes/ofx.md`). São três
passos: ler, que guarda as linhas, classificar, que guarda a escolha de cada uma pela `chave`, e
efetivar (`02-dominio/importacao-conciliacao`, *classificar e efetivar*). **A fatura de destino não muda os
estados dos itens**: a tela troca a fatura no select sem ler de novo.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/faturas-ofx/leituras`

`multipart/form-data`:

| Parte | Valor |
|---|---|
| `arquivo` | O OFX, até **1 MB** |
| `contaId` | A conta `CARTAO` |
| `perfil` | `NUBANK` ou `GENERICO` |
| `totalDaFatura` | Opcional: o total como o app do banco mostra, em centavos, **positivo quando há o que pagar**. Só quando a leitura voltou sem conferir |

```
200 OK
{ "documentoId": 14, "contaId": 4, "perfil": "NUBANK",
  "periodo": { "de": "2027-02-11", "ate": "2027-03-11" },
  "conferencia": { "situacao": "CONFERIDA", "por": "ARQUIVO", "somaLida": 25175, "total": 25175 },
  "faturaSugerida": "2027-03",
  "faturas": [
    { "competencia": "2027-03", "faturaId": 12, "status": "ABERTA",
      "dataFechamento": "2027-03-11", "dataVencimento": "2027-03-18" },
    { "competencia": "2027-02", "faturaId": 11, "status": "FECHADA",
      "dataFechamento": "2027-02-11", "dataVencimento": "2027-02-18" },
    { "competencia": "2027-01", "faturaId": null, "status": "CRIAR",
      "dataFechamento": "2027-01-11", "dataVencimento": "2027-01-18" } ],
  "pagamentos": [ { "data": "2027-02-20", "descricao": "Pagamento recebido", "valor": 30000 } ],
  "itens": [
    { "chave": "9f2c…", "data": "2027-03-05", "descricao": "Padaria Central", "valor": -5000,
      "estado": "LANCADO_A_MAO", "lancamentoId": 381, "parcela": null,
      "rascunho": { "chave": "9f2c…", "categoriaId": null, "ignorada": false,
                    "descricao": null, "lancarComoNovo": false } },
    { "chave": "41ab…", "data": "2027-03-05", "descricao": "IOF de \"Loja X\"", "valor": -175,
      "estado": "NOVO", "lancamentoId": null, "parcela": null },
    { "chave": "c07e…", "data": "2027-02-11", "descricao": "Loja Y - Parcela 2/5", "valor": -20000,
      "estado": "PARCELA_NOVA", "lancamentoId": null,
      "parcela": { "numero": 2, "de": 5, "compra": "77d1…", "textoBase": "Loja Y" } } ],
  "resolvidas": [ … ] }
```

*(Exemplo fictício, o do `05-integracoes/ofx`. Todo item traz `rascunho`, vazio quando não há
escolha; os dois últimos foram abreviados. Itens `JA_IMPORTADO` e `IGNORADO` também vêm, para a
tela fechar a conta do rodapé.)*

| Campo | Nota |
|---|---|
| `conferencia` | `situacao`: `CONFERIDA`, `TOTAL_NECESSARIO` ou `NAO_CONFERE`; `por`: `ARQUIVO` (o `BALAMT`) ou `USUARIO` (o `totalDaFatura`). Valores positivos quando há o que pagar. **Sem `CONFERIDA`, nada é guardado: `documentoId` vem nulo, e `itens`, `faturas` e `pagamentos`, vazios** |
| `faturaSugerida` | A competência sugerida pelas datas. **Quem confirma é o usuário** |
| `faturas` | As do cartão em que se pode importar, mais **uma** com `status: CRIAR`: a imediatamente anterior à mais antiga (`ADR-0019`), com as datas do ciclo |
| `pagamentos` | Linhas de pagamento da fatura anterior. Só informação: não são itens |
| `itens[].estado` | `NOVO`, `JA_IMPORTADO`, `IGNORADO`, `LANCADO_A_MAO`, `PARCELA_EXISTENTE`, `PARCELA_NOVA` ou `PARCELA_ANTERIOR` (estende o parcelamento para trás) — `02-dominio/importacao-conciliacao` |
| `itens[].rascunho` | A escolha guardada para a linha: `categoriaId`, `ignorada`, `descricao` (nula = a do arquivo) e `lancarComoNovo` |
| `itens[].categoriaDoParcelamento` | Só em `PARCELA_ANTERIOR`: a categoria do parcelamento que a linha estende, que é a que a parcela vai ter. Nula nos outros estados, ou quando o parcelamento não tem categoria |
| `itens[].lancamentoId` | Em `LANCADO_A_MAO` e `PARCELA_EXISTENTE`: o lançamento com que o item casa |
| `itens[].valor` | Em centavos, **com sinal**: compra é negativa e vira `SAIDA`; crédito é positivo e vira `ENTRADA` |

**Erros:** `OFX_INVALIDO` (422: não é OFX, vazio, acima de 1 MB, sem transação, data ou valor ilegível),
`VALIDACAO` (sem `contaId` ou `perfil`), `CORPO_INVALIDO` (`perfil` fora da lista),
`NAO_ENCONTRADO` (a conta não existe ou não é acessível), `CONTA_NAO_E_CARTAO` (409).

### `PUT /api/v1/ambientes/{ambienteId}/importacoes/faturas-ofx/rascunho`

Guarda a escolha do usuário para as linhas marcadas. **Não lança nada.**

```
PUT /api/v1/ambientes/1/importacoes/faturas-ofx/rascunho
{ "contaId": 4, "chaves": ["41ab…", "c07e…"], "acao": "CLASSIFICAR", "categoriaId": 9 }

200 OK
{ "itens": [
    { "chave": "41ab…", "categoriaId": 9, "ignorada": false, "descricao": null, "lancarComoNovo": false },
    { "chave": "c07e…", "categoriaId": 9, "ignorada": false, "descricao": null, "lancarComoNovo": false } ] }
```

| Campo | Nota |
|---|---|
| `acao` | `CLASSIFICAR` (pede `categoriaId`), `IGNORAR`, `LIMPAR`, `DESCREVER` (usa `descricao`; em branco volta a do arquivo), `LANCAR_COMO_NOVO` ou `CASAR` |
| `categoriaId` | Tem de ser escolhível no ambiente. O sentido é conferido só ao efetivar |

**Erros:** `VALIDACAO` (422: `contaId`, `acao` ou `chaves` faltando, `chave` fora do formato,
`categoriaId` faltando no `CLASSIFICAR`, `descricao` acima de 200), `CORPO_INVALIDO` (`acao` fora
da lista), `NAO_ENCONTRADO`, `CONTA_NAO_E_CARTAO`, e os da escolha de categoria.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/faturas-ofx/lancamentos`

**Efetiva** a importação **na fatura confirmada**, numa transação só. Cada item ou **casa** com
um lançamento que já existe (`casarCom`) ou **nasce** com a sua `categoriaId`, que pode ser nula
(a linha vira pendência). As chaves em `ignorados` ficam gravadas como ignoradas.

```
POST /api/v1/ambientes/1/importacoes/faturas-ofx/lancamentos
{ "contaId": 4, "meioId": 5, "competencia": "2027-01",
  "pagamento": { "contaId": 1, "data": "2027-01-18" },
  "itens": [
    { "chave": "c07e…", "data": "2027-02-11", "descricao": "Loja Y", "valor": -20000,
      "parcela": { "numero": 2, "de": 5, "compra": "77d1…" }, "casarCom": null, "categoriaId": 9 },
    { "chave": "41ab…", "data": "2027-03-05", "descricao": "IOF de \"Loja X\"", "valor": -175,
      "parcela": null, "casarCom": null, "categoriaId": null },
    { "chave": "9f2c…", "data": "2027-03-05", "descricao": "Padaria Central", "valor": -5000,
      "parcela": null, "casarCom": 381, "categoriaId": null } ],
  "ignorados": ["e8d0…"] }

201 Created
{ "faturaId": 10, "faturaCriada": true,
  "itens": [
    { "chave": "c07e…", "lancamentoId": 402, "casado": false, "parcelamentoId": 33 },
    { "chave": "41ab…", "lancamentoId": 403, "casado": false, "parcelamentoId": null },
    { "chave": "9f2c…", "lancamentoId": 381, "casado": true, "parcelamentoId": null } ],
  "ignorados": ["e8d0…"],
  "pagamento": { "contaPagadoraId": 1, "dia": "2027-01-18", "valorCentavos": 20175,
                 "complementar": false } }
```

| Campo | Nota |
|---|---|
| `competencia` | A fatura confirmada. Se ela ainda não existe, só pode ser a `CRIAR` da leitura, e então `pagamento` é **obrigatório** (salvo quando só há `ignorados`); nas outras, `pagamento` é proibido |
| `pagamento` | Só conta e dia. **O valor é o a pagar da fatura depois dos lançamentos**, sem os ignorados (`02-dominio/importacao-conciliacao`) |
| `itens[].categoriaId` | Opcional no item que nasce: nula, o lançamento nasce pendente. Proibida no que casa. Tem de servir ao sentido do item |
| `itens[].casarCom` | O lançamento sugerido pela leitura. O servidor confere de novo que ele é do cartão, não tem origem e tem o mesmo valor (a parcela, a até N centavos) |
| `itens[].parcela` | Na parcela: cria o parcelamento, estende para trás ou casa, pela regra de `02-dominio/recorrencia` |
| `ignorados` | Chaves que o usuário ignorou. Não podem repetir as de `itens`. Só `ignorados`, sem `itens`, grava as ignoradas e não cria fatura (`faturaId` nulo) |
| Resposta `pagamento` | O pagamento feito: o da fatura criada ou, numa `FECHADA` que já estava quitada, o **complementar** (`complementar: true`), na conta e no dia do último pagamento dela. Nulo quando não houve |

**O servidor confia na `chave`, no `valor` e na `data` que a tela devolve**, como no boleto: o que
isso deixa fazer é o que o lançamento manual já deixa. A origem impede a mesma chave duas vezes.

**Erros:** `VALIDACAO` (422, todos de uma vez: `competencia`, `meioId`, `pagamento`, nada para
efetivar, e por item `chave`, `descricao`, `valor` zero, `parcela` incoerente, `categoriaId` em
item que casa, e chave repetida entre `itens` e `ignorados`), `NAO_ENCONTRADO` (404),
`FATURA_NAO_IMPORTAVEL` (409: a competência não existe e não é a imediatamente anterior à mais
antiga), `LINHA_JA_LANCADA` (409: alguma `chave` já tem origem, lançada ou ignorada),
`CASAMENTO_INVALIDO` (409: o `casarCom` não serve mais), e os do lançamento e do pagamento de
fatura. **Nada entra.**

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, origem e o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o arquivo é lido e o que vai para o log | `05-integracoes/boleto-condominio`, `05-integracoes/holerite`, `05-integracoes/ofx` |
| O lançamento que nasce de cada item | `04-api/endpoints-lancamentos` |
