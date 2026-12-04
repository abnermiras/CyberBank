---
id: 05-integracoes/boleto-condominio
titulo: Boleto de condominio
dono: como o PDF do boleto de condominio entra, onde fica guardado, como e lido e o mapeamento das linhas para item importado
ler-junto: [02-dominio/importacao-conciliacao, 06-interface/importacao]
status: rascunho
---

# Boleto de condomínio

Integração **de entrada**, por arquivo. O usuário sobe o PDF do boleto, o sistema guarda o
arquivo no Pi, lê a **composição da cobrança** e cria um **item importado** por linha. O que
acontece com os itens é de `docs/02-dominio/importacao-conciliacao.md`.

**Ainda não há código.** Este é o doc que o passo 1 do `08-fluxos/nova-integracao-externa.md`
pede antes do código.

## O que entra

| Aspecto | Decisão |
|---|---|
| Formato | **PDF digital**, baixado do site ou app da administradora, com texto selecionável |
| Fora do escopo | PDF escaneado e foto: exigiriam OCR. Chegam como `NAO_RECONHECIDO` |
| Quantidade | Um ou vários arquivos por envio; cada arquivo é uma importação |
| Período | Qualquer mês, passado ou futuro |
| Validação na borda | Os primeiros bytes são `%PDF`; tamanho máximo definido no endpoint; o PDF é só lido, nunca executado nem renderizado |

## Onde fica guardado

**No Postgres do Pi, em coluna `bytea` da tabela da importação, com `ambiente_id`.**

| Por quê | |
|---|---|
| Isolamento | O RLS do `ADR-0002` protege o arquivo como protege o resto. Em disco, o isolamento seria código novo |
| Backup | O dump do banco leva o arquivo junto. Não existe segundo lugar para esquecer |
| Tamanho | Boleto tem dezenas a centenas de KB; doze por ano por ambiente cabem sem custo |

**Revisitar se** os arquivos passarem a ser grandes (o extrato em PDF, por exemplo) ou o banco
crescer por causa deles.

## Como é lido

São duas leituras, e a primeira é a âncora da segunda.

### 1. A linha digitável: valor, vencimento e identidade

A linha digitável do boleto de cobrança (47 dígitos) é padrão **FEBRABAN** e não depende da
administradora. Dela saem:

| Dado | Onde está | Uso |
|---|---|---|
| Valor do documento | últimos 10 dígitos, em centavos | conferência da soma das linhas |
| Vencimento | fator de vencimento (4 dígitos antes do valor) | `dataEvento` proposta dos itens |
| Identidade | a linha inteira, normalizada só para dígitos | chave de idempotência do documento |

O fator de vencimento conta dias a partir de 07/10/1997 e **recomeçou em 1000 no dia
22/02/2025**. A conversão tem de tratar os dois ciclos.

Se a linha digitável não for encontrada ou o dígito verificador falhar, a importação é
`NAO_RECONHECIDO`.

### 2. A composição: as linhas que viram itens

A composição da cobrança (taxa ordinária, fundo de reserva, água, gás, multa…) **varia por
administradora**. Cada layout tem um leitor próprio, escolhido pelo texto do documento
(nome ou CNPJ do beneficiário).

| Situação | Resultado |
|---|---|
| Layout conhecido e soma das linhas = valor do documento | `LIDO` |
| Layout conhecido e a soma não bate | `LIDO_COM_DIFERENCA`; os itens são criados e a diferença aparece na tela |
| Nenhum leitor reconhece o layout | `NAO_RECONHECIDO`; o arquivo fica guardado |

**Começa com um leitor só**: o layout da administradora do condomínio do Abner.

## Mapeamento: linha da composição → item importado

| Campo do item | Origem |
|---|---|
| `descricao` | o texto da linha, sem espaço duplicado e sem o valor. O sistema não traduz nem abrevia |
| `valor` | o valor da linha, convertido para centavos (`1.234,56` → `123456`) |
| `dataProposta` | o vencimento, lido da linha digitável. **Igual para todas as linhas do boleto** |
| `competencia` | o mês de referência impresso, se o layout trouxer. É informação de tela, não vai para o lançamento |
| `ordem` | a posição da linha no documento, para o grid mostrar na ordem do boleto |

Linha que não se lê inteira (texto sem valor, valor sem texto) **não** vira item calado. Ela
conta para a diferença da soma e deixa a importação em `LIDO_COM_DIFERENCA`.

## Exemplo bruto real

**Falta.** O teste exige um PDF real como fixture (passo 3 do fluxo). Antes de codar, o Abner
entrega um boleto e este bloco ganha:

- o texto extraído do trecho da composição, literal, com dados pessoais mascarados;
- a linha digitável mascarada;
- os itens esperados, campo a campo.

## Dependência nova

Extrair texto de PDF em Java exige biblioteca. A candidata é **Apache PDFBox**: licença
Apache 2.0, Java puro, roda no Pi, sem serviço externo. Pela regra 3 do `CLAUDE.md`, ela
**só entra com ADR**, escrito antes do primeiro código desta integração.

## Pronto quando

- [ ] ADR da biblioteca de PDF aceito
- [ ] Exemplo bruto real neste doc e salvo como fixture
- [ ] Mesmo arquivo e mesmo boleto em outro arquivo recusados, com teste
- [ ] PDF malformado, PDF sem texto e arquivo que não é PDF não derrubam nada e terminam em
      `NAO_RECONHECIDO` ou em recusa na borda
- [ ] Linha em `05-integracoes/visao-geral.md`

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Item, situação do item, salvar como lançamento, idempotência | `02-dominio/importacao-conciliacao` |
| A tela de upload e do grid | `06-interface/importacao` |
| Isolamento por ambiente | `ADR-0002` |
| Superfície exposta e upload | `01-arquitetura/seguranca` |
