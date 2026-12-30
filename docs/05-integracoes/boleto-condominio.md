---
id: 05-integracoes/boleto-condominio
titulo: Boleto de condominio
dono: como o PDF do boleto de condominio entra, como e lido sem ser guardado e o mapeamento das linhas para item importado
ler-junto: [02-dominio/importacao-conciliacao, 06-interface/importacao]
status: rascunho
---

# Boleto de condomínio

Integração **de entrada**, por arquivo. O usuário escolhe o tipo, a conta e sobe o PDF do
boleto; o sistema lê a **composição da cobrança** em memória e devolve um **item importado**
por linha. O que acontece com os itens é de `docs/02-dominio/importacao-conciliacao.md`.

**O leitor, a origem, os endpoints e a tela existem** (pacote `importacao`, `V019`,
`docs/04-api/endpoints-importacoes.md`, `docs/06-interface/importacao.md`), e o teste manual com
um boleto real passou em 04/12.

## O que entra

| Aspecto | Decisão |
|---|---|
| Tipo | Escolhido pelo usuário **antes** do envio. O primeiro é **Boleto Condomínio - Neon** |
| Formato | **PDF digital**, baixado do site ou app da administradora, com texto selecionável |
| Fora do escopo | PDF escaneado e foto: exigiriam OCR. São recusados |
| Quantidade | **Um ou vários.** A tela lê um arquivo por pedido, e a recusa de um não afeta os outros (`06-interface/importacao`) |
| Período | Qualquer mês, passado ou futuro |
| Validação na borda | Os primeiros bytes são `%PDF`; tamanho máximo de **2 MB** no endpoint; o PDF é só lido, nunca executado nem renderizado |

O tipo nomeia a **administradora**, e não o condomínio: o leitor depende do layout de quem
emite. Trocou a administradora, nasce outro tipo.

## O arquivo não é guardado

**Nem no banco, nem em disco, nem em arquivo temporário.** O PDF existe só durante a
requisição que o lê.

| Onde poderia ficar | Como se impede |
|---|---|
| Banco | Não há coluna para ele. Ficam só as linhas lidas, com descrição, data e valor (`ADR-0022`). O nosso número e os dados de quem paga são descartados |
| Temporário do upload | O multipart guarda em memória todo arquivo abaixo de `file-size-threshold`, e esse limiar (3 MB) fica acima do maior pedido aceito (`max-request-size`, 2100 KB). Um teste trava a relação |
| Rascunho do leitor | O PDFBox abre o documento só em memória (`ADR-0017`) |
| Log e exceção | Ver *O que vai para o log* |

**Por quê:** o boleto traz nome e CPF de quem paga, endereço, e o **usuário e a senha do portal
da administradora**. Guardar o arquivo seria guardar a senha de um terceiro, e o dump do banco a
levaria junto para todo backup. *(Substitui, em 04/12/2026, a decisão de guardar o PDF em
`bytea`.)*

## Duas exceções ao fluxo de integração externa

| O fluxo pede | Aqui | Por quê |
|---|---|---|
| Teste com **amostra real** salva como fixture | **Nenhum PDF real dentro do projeto.** Ver *Como se testa* | O repositório vai para o GitHub, e o PDF real carrega dado pessoal e senha |
| Um lugar onde o que falhou fica visível para reprocessar | A recusa volta para a tela com o motivo; o arquivo **continua com o usuário**, que reenvia | Guardar o que falhou seria guardar o arquivo |

## Como é lido

São duas leituras, e a primeira é a âncora da segunda.

### 1. A linha digitável: valor, vencimento e identidade

A linha digitável do boleto de cobrança (47 dígitos) é padrão **FEBRABAN** e não depende da
administradora. Dela saem:

| Dado | Onde está | Uso |
|---|---|---|
| Valor do documento | últimos 10 dígitos, em centavos | conferência da soma das linhas |
| Vencimento | fator de vencimento (4 dígitos antes do valor) | `dataEvento` proposta dos itens |
| Identidade | a linha inteira, normalizada só para dígitos | identidade do documento na origem dos lançamentos |

O fator de vencimento conta dias a partir de 07/10/1997 e **recomeçou em 1000 no dia
22/02/2025**. A conversão tem de tratar os dois ciclos.

Linha digitável ausente ou com dígito verificador errado → recusa.

### 2. A composição: as linhas que viram itens

Cada tipo tem um leitor. O leitor primeiro confere que o documento **é** daquela
administradora; se não for, recusa com `DOCUMENTO_DE_OUTRO_TIPO`. Na Neon, a marca é o rótulo
`Nº Neon` da ficha de compensação, junto com o quadro `COMPOSIÇÃO DO BOLETO`, a linha
`Nosso Numero` do cabeçalho e uma linha digitável válida.

**O layout da Neon**, como os boletos reais mostraram:

| Característica | Consequência para o leitor |
|---|---|
| A ordem das linhas muda de um mês para outro | Linha se reconhece pelo texto, nunca pela posição |
| Na extração de texto, as N descrições saem num bloco e os N valores noutro — duas vezes —, seguidos do total | Casar descrição e valor pela ordem dentro dos blocos, e conferir que as duas cópias dos valores são iguais |
| O quadro muda de lugar na página quando entra um bloco opcional | Âncora no texto: tudo entre `COMPOSIÇÃO DO BOLETO` e `TOTAL`. Coordenada fixa é proibida |
| Blocos opcionais: MENSAGEM IMPORTANTE, PASTAS DIGITAIS, segunda página em branco | Ficam fora da âncora e são ignorados |
| A descrição do gás vem truncada, e o formato dos números dela mudou no meio da série | Da descrição só se tira o texto para exibir; nada é interpretado dela |
| Bloco INTERNET com usuário e senha do portal | Ignorado. Nunca sai do leitor |

**Conferência:** soma das linhas = `TOTAL` do quadro = valor do cabeçalho = valor do documento
impresso = valor da linha digitável. Qualquer divergência → recusa (`importacao-conciliacao`).
O quadro com **uma só** cópia dos valores também se lê; com duas cópias diferentes, recusa.

O fator de vencimento é ambíguo entre os dois ciclos: o leitor escolhe a data mais próxima do
dia da leitura. Fator abaixo de 1000 só existe no primeiro ciclo; fator zero (boleto sem
vencimento) é recusado.

## Mapeamento: linha da composição → item importado

| Campo do item | Origem |
|---|---|
| `descricao` | o texto da linha, sem espaço duplicado e sem o valor. O sistema não traduz nem abrevia |
| `valor` | o valor da linha em centavos, **com sinal** (`1.234,56` → `123456`; `-10,00` → `-1000`) |
| `dataProposta` | o vencimento, lido da linha digitável. **Igual para todas as linhas do boleto** |
| `competencia` | o mês de referência impresso. É informação de tela, não vai para o lançamento |
| `ordem` | a posição da linha no documento. É a ordem do grid **e** a segunda parte da origem |

O sentido do lançamento que nasce de um valor negativo é regra de domínio
(`importacao-conciliacao`).

## Exemplo bruto (fictício)

**Valores, leituras e linha digitável inventados.** A estrutura é a que o PDFBox extrai do
layout da Neon:

```
COMPOSIÇÃO DO BOLETO
Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0
Condomínio 01/2027
Fundo de reserva 01/2027
Tx.Leitura 01/2027
Água 7,0000m³ (Leit.200,0000-207,0000)
80,00
400,00
20,00
8,00
72,00
580,00
80,00
400,00
20,00
8,00
72,00
580,00
TOTAL
```

Linha digitável fictícia, com o valor nos últimos 10 dígitos:
`23791.23454 67890.123457 67890.123457 5 13000000058000` (dígitos verificadores válidos, campo livre inventado; vence em 19/12/2025).

| `ordem` | `descricao` | `valor` |
|---|---|---|
| 1 | Gás 5,0000m³ 11,5000Kg (Leit.100,0000-105,0 | `8000` |
| 2 | Condomínio 01/2027 | `40000` |
| 3 | Fundo de reserva 01/2027 | `2000` |
| 4 | Tx.Leitura 01/2027 | `800` |
| 5 | Água 7,0000m³ (Leit.200,0000-207,0000) | `7200` |

Soma `58000` = `TOTAL` = valor da linha digitável → **lido**.

## Como se testa

| Camada | O que cobre | Com quê |
|---|---|---|
| PDF → linhas de texto | Só a extração do PDFBox | **Teste manual**: o Abner sobe um boleto real pela tela |
| Linhas → itens | Toda a regra: âncora, blocos, casamento, conferência, recusas | Texto **fictício** no formato do exemplo acima, escrito à mão |
| Endpoint | Borda, recusas, origem que impede duplicar | PDF **sintético** gerado dentro do próprio teste |

O PDF real **nunca entra na pasta do projeto**, e `*.pdf` está no `.gitignore`: um
`git add .` não o pega; só `git add -f`, que é ato deliberado.

## O que vai para o log

**Uma linha: o nosso número e o código do motivo**, em `INFO`. Exemplo:
`boleto 09/00000000001-0 recusado: COMPOSICAO_NAO_CONFERE`. O motivo é o código do catálogo
(`docs/04-api/erros.md`), nunca o trecho do documento que falhou. Leitura que confere não
escreve nada.

Nunca: texto do PDF, pagador, CPF, endereço, valores, usuário ou senha do portal — nem no log,
nem em mensagem de exceção. Se a recusa acontecer antes de o nosso número ser lido, a linha leva
só o motivo.

## Dependência nova

**Apache PDFBox**, com as condições em que ele pode abrir um arquivo: `ADR-0017`.

## Pronto quando

- [x] `ADR-0017` aceito
- [x] Leitor da Neon testado com texto fictício: ordem trocada, blocos opcionais, gás truncado,
      soma que não bate
- [x] A mesma linha lida duas vezes não gera dois lançamentos, com teste
- [x] PDF malformado, PDF sem texto e arquivo que não é PDF não derrubam nada e são recusados
- [x] Nada do upload é gravado em disco
- [x] Teste manual com um boleto real pela tela (04/12)
- [ ] Linha em `05-integracoes/visao-geral.md`

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, salvar como lançamento, origem e o que impede duplicar | `02-dominio/importacao-conciliacao` |
| A tela do tipo, da conta, do envio e do grid | `06-interface/importacao` |
| Isolamento por ambiente | `ADR-0002` |
| Superfície exposta e upload | `01-arquitetura/seguranca` |
