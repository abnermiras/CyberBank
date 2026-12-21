---
id: 05-integracoes/holerite
titulo: Holerite
dono: como o PDF do holerite entra, como e lido sem ser guardado e o mapeamento das linhas para item importado
ler-junto: [02-dominio/importacao-conciliacao, 06-interface/importacao]
status: rascunho
---

# Holerite

Integração **de entrada**, por arquivo, pela mesma porta do boleto: o usuário escolhe o tipo
**Holerite**, a conta e sobe o PDF do *Demonstrativo de Pagamento*. O sistema lê o quadro de
vencimentos e descontos em memória e devolve um **item** por linha: **descrição e valor**, e
nada mais. **Quem decide o que cada linha é** — entrada ou saída, categoria e meio — **é o
usuário.** O que acontece com os itens é de `docs/02-dominio/importacao-conciliacao.md`.

**O leitor, os endpoints e a tela existem** (`QuadroDeHolerite`, pacote `importacao`, `V020`,
`docs/04-api/endpoints-importacoes.md`, `docs/06-interface/importacao.md`); o leitor leu os 14
holerites reais de teste, e o teste manual com um holerite real pela tela passou em 04/12. Em
21/12 leu **27 dos 28** holerites reais de 2026 — adiantamento, mensal, férias, PLR e 13º no
mesmo layout. O recusado (`COMPOSICAO_NAO_CONFERE`) é um demonstrativo **zerado** que o portal
emitiu, sem linha no quadro: recusa correta.

**Não é um boleto, e não reaproveita a leitura dele.** O holerite tem leitor, identidade,
endpoints e tela próprios. Do boleto só compartilha a extração do texto (`ADR-0017`), a borda do
arquivo e a tabela de origem.

## O que entra

| Aspecto | Decisão |
|---|---|
| Tipo | **Holerite**. O nome não leva o empregador: o código vai para o repositório |
| Formato | **PDF digital** do *Demonstrativo de Pagamento*, com texto selecionável |
| Fora do escopo | PDF escaneado e foto; holerite de outro layout. São recusados |
| Quantidade | **Um ou vários arquivos por envio**, lidos um por pedido (`06-interface/importacao`) |
| Espécie | Mensal, férias, 13º: o layout é o mesmo e o leitor não distingue |
| Validação na borda | A mesma do boleto: assinatura `%PDF`, até **2 MB**, até 5 páginas, só lido |

## O arquivo não é guardado

Vale tudo o que `05-integracoes/boleto-condominio` diz em *O arquivo não é guardado*: nem banco,
nem disco, nem temporário. **Por quê, aqui:** o holerite traz nome, matrícula, empresa, banco,
agência, conta e salário. As duas exceções ao fluxo de integração externa também valem: nenhum
PDF real dentro do projeto, e a recusa volta para a tela, com o arquivo ainda com o usuário.

## Como é lido

O leitor trabalha sobre o texto que o PDFBox extrai, linha a linha. **Âncora no texto, nunca
coordenada.**

### A marca do layout

O documento é deste tipo se tiver as três: o título `Demonstrativo de Pagamento`, o cabeçalho
do quadro `CONTA QTDE VENCIMENTOS DESCONTOS` e a linha `TOTAIS`. Faltou uma →
`DOCUMENTO_DE_OUTRO_TIPO`. **O empregador não entra na marca:** nome e CNPJ da empresa nunca
aparecem no código.

### O cabeçalho

| Dado | Onde está | Uso |
|---|---|---|
| Referência | a linha que começa por `dd/<mês por extenso>/aaaa` | competência, só para a tela |
| Data de pagamento | a linha que começa por `dd/mm/aaaa` | `dataEvento` de todo lançamento |

Faltou alguma das duas → `DOCUMENTO_DE_OUTRO_TIPO`.

### O quadro

Os itens são as linhas **entre o cabeçalho do quadro e `BASE / OUTROS`**. Sem esse bloco, o
quadro termina no cabeçalho dos totais (`VENCIMENTOS DESCONTOS LÍQUIDO`).

Cada linha tem a forma `CCCC descrição [quantidade] valor`:

| Parte | Regra |
|---|---|
| `CCCC` | o código da verba, 4 dígitos. Sai da descrição e vai para o `codigo` do item |
| quantidade | um número sem vírgula no fim da descrição (`200`, `113.33`, `19`). Sai da descrição |
| valor | o último número, no formato `1.234,56` |

Linha dentro do quadro que não tem essa forma → `COMPOSICAO_NAO_CONFERE`.

**O leitor não sabe se o valor é vencimento ou desconto.** Na extração de texto, as duas colunas
viram uma só. Não há como saber pelo código da verba (horas de banco e adiantamento estão na
mesma faixa), e o usuário conhece a regra melhor que qualquer tabela.

**Tudo de `BASE / OUTROS` para baixo é ignorado:** bases de IR e INSS, FGTS e capital segurado
não passam pela conta.

### A conferência

A linha `TOTAIS` traz três valores: vencimentos, descontos e líquido.

> **Soma das linhas = vencimentos + descontos**, e **vencimentos − descontos = líquido**.

Qualquer divergência → `COMPOSICAO_NAO_CONFERE`, e nenhum item volta. É o que garante que
nenhuma linha se perdeu, mesmo sem o leitor saber a coluna de cada uma.

## Mapeamento: linha do quadro → item

| Campo do item | Origem |
|---|---|
| `codigo` | o código da verba, como está no documento (`2820`). A tela junta as linhas de vários holerites por ele: a mesma descrição pode ter códigos de sentidos opostos (`2820 Adiant Quinzenal` é vencimento no holerite do adiantamento, `2821 Adiant Quinzenal` é desconto no mensal). Não é gravado e não decide nada |
| `descricao` | o texto da linha, sem código, sem quantidade e sem espaço duplicado |
| `valor` | em centavos, **sempre positivo** |
| `linha` | a posição no quadro, a partir de 1. É a ordem do grid **e** a segunda parte da origem |

O sentido, a categoria e o meio **não vêm do documento**: o usuário escolhe por lote
(`importacao-conciliacao`).

## A identidade do documento

Só dígitos, montada pelo leitor:

| Parte | Tamanho |
|---|---|
| data de pagamento, `AAAAMMDD` | 8 |
| referência, `AAAAMM` | 6 |
| total de vencimentos, em centavos | 12 |
| total de descontos, em centavos | 12 |

**Nem CNPJ nem matrícula:** a origem fica no banco, e não precisa guardar o empregador. Os
totais entram porque dois holerites com a mesma data e a mesma referência (férias e mensal, 13º
e mensal) esconderiam as linhas um do outro. **Preço aceito:** um holerite reemitido com outro
valor volta como documento novo.

## Exemplo bruto (fictício)

**Valores inventados.** A estrutura é a que o PDFBox extrai do layout:

```
Demonstrativo de Pagamento
...
31/março/2027 000 0000 00000-0
31/03/2027 5.000,00/MÊS
CONTA QTDE VENCIMENTOS DESCONTOS
0010 Salário Base 200 5.000,00
2821 Adiant Quinzenal 2.000,00
5500 IR Retido 300,00
5560 INSS 450,00
----- BASE / OUTROS ----- ----- -------- --------
5501 Base IR 4.550,00
1330 FGTS RecMes - Remun 400,00
VENCIMENTOS DESCONTOS LÍQUIDO
TOTAIS 5.000,00 2.750,00 2.250,00
```

| `linha` | `codigo` | `descricao` | `valor` |
|---|---|---|---|
| 1 | `0010` | Salário Base | `500000` |
| 2 | `2821` | Adiant Quinzenal | `200000` |
| 3 | `5500` | IR Retido | `30000` |
| 4 | `5560` | INSS | `45000` |

Soma `775000` = `500000 + 275000`; `500000 − 275000 = 225000` → **lido**. Identidade:
`20270331` `202703` `000000500000` `000000275000`.

## Como se testa

| Camada | O que cobre | Com quê |
|---|---|---|
| PDF → linhas de texto | Só a extração do PDFBox | **Teste manual**: o Abner sobe um holerite real pela tela |
| Linhas → itens | Marca, cabeçalho, quadro, quantidade, BASE / OUTROS, conferência, recusas | Texto **fictício** no formato do exemplo acima |
| Endpoint | Borda, recusas, origem que impede duplicar | PDF **sintético** gerado dentro do próprio teste |

## O que vai para o log

**Uma linha: a referência, a data de pagamento e o código do motivo**, em `INFO`. Exemplo:
`holerite 03/2027 pago em 31/03/2027 recusado: COMPOSICAO_NAO_CONFERE`. Recusa antes de as duas
datas serem lidas leva só o motivo.

Nunca: texto do PDF, nome, matrícula, empresa, CNPJ, banco, valores — nem no log, nem em
mensagem de exceção.

## Pronto quando

- [x] Leitor testado com texto fictício: mensal, férias, 13º, quantidade decimal, com e sem
      `BASE / OUTROS`, soma que não bate, líquido que não bate, linha estranha
- [x] A mesma linha lida duas vezes não gera dois lançamentos, com teste
- [x] PDF malformado, sem texto e de outro tipo não derrubam nada e são recusados
- [x] Teste manual com um holerite real pela tela (04/12)

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, salvar como lançamento, origem e o que impede duplicar | `02-dominio/importacao-conciliacao` |
| A tela do tipo, da conta, do envio e do grid | `06-interface/importacao` |
| Borda do arquivo e extração do texto | `05-integracoes/boleto-condominio`, `ADR-0017` |
| Salário bruto e desconto em folha | `02-dominio/meio-de-pagamento` |
