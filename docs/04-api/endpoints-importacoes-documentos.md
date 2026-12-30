---
id: 04-api/endpoints-importacoes-documentos
titulo: Endpoints dos documentos importados
dono: contrato da lista de documentos importados, de reabrir uma leitura, de ignorar linha e de remover da lista
ler-junto: [02-dominio/importacao-conciliacao, 04-api/endpoints-importacoes, 04-api/endpoints-importacoes-extrato]
status: ativo
---

# Endpoints dos documentos importados

Família do ambiente, sob `/api/v1/ambientes/{ambienteId}/importacoes`. A regra é de
`docs/02-dominio/importacao-conciliacao.md`, *O documento guardado*. Valores em centavos.

Quem é só leitor recebe `403` em tudo que altera. Documento de outro ambiente é `NAO_ENCONTRADO`.

## `GET …/importacoes/documentos`

Os documentos das quatro fontes, do mais recente para o mais antigo. Sem página.

```json
200 OK
{ "itens": [
    { "id": 12, "tipo": "BOLETO_CONDOMINIO_NEON", "contaId": 3, "referencia": "12/2025",
      "data": "2025-12-19", "de": null, "ate": null, "valor": 58000,
      "linhas": 5, "resolvidas": 4, "pendentes": 1, "lidoEm": "2026-12-30T14:02:11Z" } ] }
```

| Campo | Nota |
|---|---|
| `tipo` | `BOLETO_CONDOMINIO_NEON`, `HOLERITE`, `OFX_CARTAO` ou `OFX_CONTA` |
| `referencia` | A competência do boleto ou a referência do holerite. Nula no OFX |
| `data` | O vencimento do boleto ou o pagamento do holerite. Nula no OFX |
| `de`, `ate` | O período do OFX. Nulos no boleto e no holerite |
| `valor` | Boleto: o do documento. Holerite: o líquido. Fatura: o total. Extrato: o saldo final, nulo quando o arquivo não traz |
| `linhas` | `resolvidas` + `pendentes`. O pagamento da fatura anterior não conta |

Documento de conta que deixou de ser acessível não vem.

## `GET …/leituras/{documentoId}`

Reabre a leitura, com o **mesmo corpo** do `POST …/leituras` de cada fonte. Não grava nada.

| Fonte | Rota |
|---|---|
| Boleto | `/importacoes/leituras/{documentoId}` |
| Holerite | `/importacoes/holerites/leituras/{documentoId}` |
| Fatura | `/importacoes/faturas-ofx/leituras/{documentoId}` |
| Extrato | `/importacoes/extratos-ofx/leituras/{documentoId}` |

Pedir pela rota de outra fonte é `NAO_ENCONTRADO`. A conta inativa ainda abre: só lançar é recusado.

### `resolvidas`, nas quatro leituras

```json
"documentoId": 12,
"resolvidas": [
  { "linha": 1, "chave": null, "data": null, "descricao": "Gás 5,0000m³", "valor": 8000,
    "destino": "LANCADA",
    "lancamentos": [ { "id": 101, "descricao": "Gás", "categoriaId": 9, "categoria": "Casa",
                       "sentido": "SAIDA", "valor": 8000 } ] } ]
```

| `destino` | Quando |
|---|---|
| `LANCADA` | Virou lançamento |
| `JA_ESTAVA_NO_SISTEMA` | Casou com o que já existia. A parcela que outra linha já trouxe vem sem `lancamentos` |
| `TRANSFERENCIA` | Virou transferência |
| `IGNORADA` | Sem `lancamentos` |

## `PUT …/importacoes/documentos/{id}/ignoradas`

Ignora linhas do boleto ou do holerite, ou desfaz. Na fatura e no extrato o ignorar é do rascunho.

```json
{ "linhas": [2, 5], "ignorada": true }
```

Resposta: `204`. **Erros:** `VALIDACAO` (sem `linhas` ou `ignorada`, ou linha que não é do
documento), `LINHA_JA_LANCADA` (409), `DOCUMENTO_DE_OUTRO_TIPO` (fatura ou extrato).

## `DELETE …/importacoes/documentos/{id}`

Apaga o documento e as linhas guardadas. **Os lançamentos ficam**, com a origem deles: enviar o
arquivo de novo traz as linhas já resolvidas. Resposta: `204`.
