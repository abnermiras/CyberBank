---
id: 04-api/endpoints-importacoes
titulo: Endpoints de importacoes
dono: contrato dos endpoints de leitura de documento e de lancamento dos itens lidos
ler-junto: [02-dominio/importacao-conciliacao, 05-integracoes/boleto-condominio, 05-integracoes/holerite, 04-api/convencoes]
status: ativo
---

# Endpoints de importações

Família do ambiente, sob `/api/v1/ambientes/{ambienteId}/importacoes` (`docs/04-api/convencoes.md`).
A regra é de `docs/02-dominio/importacao-conciliacao.md`; como o PDF é lido, de
`docs/05-integracoes/boleto-condominio.md`.

**São dois passos, e entre eles o servidor não guarda nada.** Ler devolve os itens; lançar cria
os lançamentos com origem. O estado do grid é da tela. Os dois alteram dado na leitura do
interceptador (`POST`), então **quem é só leitor recebe `403` nos dois**.

## `POST /api/v1/ambientes/{ambienteId}/importacoes/leituras`

Lê um documento e devolve **os itens ainda sem origem neste ambiente**. Não grava nada: nem o
arquivo, nem a leitura, nem os itens. É `POST` porque o arquivo vai no corpo.

`multipart/form-data`, com duas partes:

| Parte | Valor |
|---|---|
| `tipo` | `BOLETO_CONDOMINIO_NEON` |
| `arquivo` | O PDF, até **2 MB** |

```
POST /api/v1/ambientes/1/importacoes/leituras
Content-Type: multipart/form-data; boundary=...

tipo=BOLETO_CONDOMINIO_NEON
arquivo=<boleto.pdf>

200 OK
{ "tipo": "BOLETO_CONDOMINIO_NEON",
  "documento": "23791234546789012345767890123457513000000058000",
  "nossoNumero": "09/00000000001-0",
  "competencia": "12/2025",
  "vencimento": "2025-12-19",
  "valor": 58000,
  "valorJaLancado": 42000,
  "itens": [
    { "linha": 1, "descricao": "Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0", "valor": 8000 },
    { "linha": 4, "descricao": "Tx.Leitura 12/2025", "valor": 800 },
    { "linha": 5, "descricao": "Água 7,0000m³ (Leit.200,0000-207,0000)", "valor": 7200 }
  ] }
```

*(Exemplo fictício: as linhas 2 e 3 já foram lançadas neste ambiente, e por isso não vêm.)*

| Campo | Nota |
|---|---|
| `documento` | A identidade do documento: a linha digitável só com dígitos. A tela a devolve no lançar |
| `vencimento` | Lido da linha digitável. É a `dataEvento` de todo lançamento que sair deste documento |
| `valor` | O valor do documento, em centavos. Já conferido contra a soma das linhas |
| `valorJaLancado` | A soma, **com sinal**, das linhas que já têm origem neste ambiente. É o que o rodapé do grid precisa para fechar a conta quando o documento volta parcialmente lançado |
| `itens[].valor` | Em centavos, **com sinal**: negativo é crédito e vira `ENTRADA` ao ser lançado |
| `itens` | Vazio quando todas as linhas já foram lançadas |

**Erros:**

| Código | Quando |
|---|---|
| `ARQUIVO_INVALIDO` (422) | Corpo que não é `multipart`, sem arquivo, arquivo vazio, acima de 2 MB ou sem a assinatura `%PDF` |
| `PDF_ILEGIVEL` (422) | Malformado, com senha, com mais de 5 páginas ou sem texto |
| `DOCUMENTO_DE_OUTRO_TIPO` (422) | Não é um documento do tipo escolhido |
| `COMPOSICAO_NAO_CONFERE` (422) | É do tipo, mas a leitura não fecha. **Nenhum item volta** |
| `VALIDACAO` (422) | Sem `tipo` — campo `tipo` |
| `CORPO_INVALIDO` (400) | `tipo` fora da lista |

## `POST /api/v1/ambientes/{ambienteId}/importacoes/lancamentos`

Lança os itens marcados: **um lançamento por item**, no meio `BOLETO` escolhido, com a mesma
categoria, numa transação só. Ou entram todos, ou nenhum.

```
POST /api/v1/ambientes/1/importacoes/lancamentos
{ "tipo": "BOLETO_CONDOMINIO_NEON",
  "documento": "23791234546789012345767890123457513000000058000",
  "meioId": 2,
  "categoriaId": 9,
  "itens": [
    { "linha": 2, "descricao": "Condomínio de dezembro", "valor": 40000 },
    { "linha": 3, "descricao": "Fundo de reserva 12/2025", "valor": 2000 }
  ] }

201 Created
Location: /api/v1/ambientes/1/lancamentos
{ "itens": [
    { "linha": 2, "lancamentoId": 101, "sentido": "SAIDA", "valor": 40000,
      "dataEvento": "2025-12-19", "situacao": "REALIZADO" },
    { "linha": 3, "lancamentoId": 102, "sentido": "SAIDA", "valor": 2000,
      "dataEvento": "2025-12-19", "situacao": "REALIZADO" }
  ] }
```

| Campo | Nota |
|---|---|
| `meioId` | O meio `BOLETO` da conta escolhida antes do envio. A tela acha o meio pela lista de `meios-de-pagamento` |
| `categoriaId` | **Obrigatória** nesta tela. Ela tem de casar com o sentido de cada item: um lote que mistura linha positiva e negativa é recusado pela categoria (`CATEGORIA_DE_OUTRO_SENTIDO`), e a tela lança os dois sentidos em lotes separados |
| `itens[].descricao` | A do grid, editada ou não. É a que fica no lançamento |
| `itens[].valor` | O lido, **com sinal**. A tela não deixa editar |
| `dataEvento` | **Não vem na requisição**: sai do vencimento da linha digitável do `documento` |

**O servidor confia no `valor` e na `linha` que a tela devolve**, porque não guarda a leitura. O
que isso deixa fazer é só o que o lançamento manual já deixa: lançar um valor qualquer no próprio
ambiente. A chave de origem continua impedindo a mesma linha duas vezes.

**Erros:**

| Código | Quando |
|---|---|
| `VALIDACAO` (422) | Todos de uma vez: `tipo`, `documento` (linha digitável inválida), `meioId`, `categoriaId`, `itens` vazio, e por item `itens[i].linha` (ausente, menor que 1 ou `REPETIDA`), `itens[i].descricao`, `itens[i].valor` (zero) |
| `NAO_ENCONTRADO` (404) | O meio não existe ou não é acessível |
| `MEIO_NAO_E_BOLETO` (409) | O meio não é `BOLETO` |
| `LINHA_JA_LANCADA` (409) | Alguma das linhas já tem origem neste ambiente. **Nada do lote entra** |
| `MEIO_INATIVO`, `CONTA_INATIVA`, `CATEGORIA_NAO_ESCOLHIVEL`, `CATEGORIA_DE_OUTRO_SENTIDO` | Os do lançamento (`docs/04-api/endpoints-lancamentos.md`) |

## Holerite

O holerite tem endpoints próprios, sob `.../importacoes/holerites`, e não passa pelos do boleto
(`docs/05-integracoes/holerite.md`). Os dois passos são os mesmos: ler devolve os itens, lançar
cria os lançamentos com origem, e o servidor não guarda nada entre eles.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/holerites/leituras`

`multipart/form-data`, com uma parte só: `arquivo`, o PDF, até **2 MB**.

```
200 OK
{ "documento": "20270331202703000000500000000000275000",
  "referencia": "03/2027",
  "dataPagamento": "2027-03-31",
  "totalVencimentos": 500000,
  "totalDescontos": 275000,
  "liquido": 225000,
  "valorJaLancado": 200000,
  "itens": [
    { "linha": 1, "descricao": "Salário Base", "valor": 500000 },
    { "linha": 3, "descricao": "IR Retido", "valor": 30000 },
    { "linha": 4, "descricao": "INSS", "valor": 45000 }
  ] }
```

*(Exemplo fictício: a linha 2 já foi lançada neste ambiente.)*

| Campo | Nota |
|---|---|
| `documento` | A identidade do holerite: datas e totais, só dígitos. A tela a devolve no lançar |
| `dataPagamento` | É a `dataEvento` de todo lançamento que sair deste holerite |
| `totalVencimentos`, `totalDescontos`, `liquido` | Os da linha `TOTAIS`, já conferidos. Só para a tela comparar |
| `valorJaLancado` | A soma das linhas que já têm origem neste ambiente |
| `itens[].valor` | Em centavos, **sempre positivo**. O documento não diz se é entrada ou saída |

**Erros:** `ARQUIVO_INVALIDO`, `PDF_ILEGIVEL`, `DOCUMENTO_DE_OUTRO_TIPO` (não é o layout do
holerite) e `COMPOSICAO_NAO_CONFERE`, com o mesmo significado da leitura do boleto.

### `POST /api/v1/ambientes/{ambienteId}/importacoes/holerites/lancamentos`

Lança os itens marcados com o **sentido, a categoria e o meio do lote**: um lançamento por item,
numa transação só.

```
POST /api/v1/ambientes/1/importacoes/holerites/lancamentos
{ "documento": "20270331202703000000500000000000275000",
  "sentido": "SAIDA",
  "meioId": 7,
  "categoriaId": 12,
  "itens": [
    { "linha": 3, "descricao": "IR Retido", "valor": 30000 },
    { "linha": 4, "descricao": "INSS", "valor": 45000 }
  ] }

201 Created
```

A resposta tem o formato da do boleto. A `dataEvento` não vem na requisição: sai da data de
pagamento dentro do `documento`.

**Erros:**

| Código | Quando |
|---|---|
| `VALIDACAO` (422) | Todos de uma vez: `documento` (fora do formato), `sentido`, `meioId`, `categoriaId`, `itens` vazio, e por item `linha`, `descricao`, `valor` (zero ou negativo) |
| `CORPO_INVALIDO` (400) | `sentido` fora de `ENTRADA`/`SAIDA` |
| `NAO_ENCONTRADO` (404) | O meio não existe ou não é acessível |
| `MEIO_FORA_DA_CONTA_CORRENTE` (409) | O meio não move conta `CORRENTE` |
| `LINHA_JA_LANCADA` (409) | Alguma das linhas já tem origem neste ambiente. **Nada do lote entra** |
| `MEIO_INATIVO`, `CONTA_INATIVA`, `CATEGORIA_NAO_ESCOLHIVEL`, `CATEGORIA_DE_OUTRO_SENTIDO` | Os do lançamento |

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, origem e o que impede duplicar | `02-dominio/importacao-conciliacao` |
| Como o PDF é lido e o que vai para o log | `05-integracoes/boleto-condominio`, `05-integracoes/holerite` |
| O lançamento que nasce de cada item | `04-api/endpoints-lancamentos` |
