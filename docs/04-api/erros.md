---
id: 04-api/erros
titulo: Contrato de erros
dono: o corpo de resposta de erro, o catalogo de codigos e a regra do que o erro nao conta
ler-junto: [04-api/convencoes, 01-arquitetura/seguranca]
status: ativo
---

# Contrato de erros

Duas regras sustentam tudo aqui:

1. **O cliente lê o código, nunca a mensagem.** A mensagem é para gente e pode ser reescrita a
   qualquer momento; o código é contrato e só muda com quebra registrada.
2. **O erro não conta o que a pessoa não podia saber.** Mensagem de erro é a fonte de
   informação mais barata que um curioso tem (`docs/01-arquitetura/seguranca.md`).

## O corpo

`application/problem+json` (RFC 7807), com dois acréscimos nossos — `codigo` e `erros`:

```json
{
  "type":     "https://cyberbank/erros/FATURA_NAO_RECEBE_PAGAMENTO",
  "title":    "Esta fatura não recebe pagamento",
  "status":   409,
  "detail":   "A fatura de agosto/2026 já foi encerrada.",
  "instance": "/api/v1/ambientes/7/faturas/42/pagamentos",
  "codigo":   "FATURA_NAO_RECEBE_PAGAMENTO"
}
```

`codigo` é o campo que o cliente usa. Ele repete o final do `type` de propósito: o `type` é o
que a RFC pede, e o `codigo` é o que se lê sem parsear URL.

**Validação de campo devolve `erros`**, e devolve **todos de uma vez** — validar um campo por
vez faz o usuário descobrir o formulário errado em quatro tentativas:

```json
{
  "type":   "https://cyberbank/erros/VALIDACAO",
  "title":  "Requisição inválida",
  "status": 422,
  "codigo": "VALIDACAO",
  "erros": [
    { "campo": "valor",     "codigo": "OBRIGATORIO",  "mensagem": "Informe o valor." },
    { "campo": "dataEvento","codigo": "FORMATO",      "mensagem": "Use AAAA-MM-DD." }
  ]
}
```

`campo` usa o **nome do campo no JSON** (`camelCase`, em português), não o nome interno.

## Os status, e o que cada um significa aqui

| Status | Quando |
|---|---|
| `400` | O corpo não é JSON válido, ou não dá para interpretar a requisição |
| `401` | Não autenticado, ou sessão expirada |
| `403` | Autenticado, **tem acesso ao ambiente**, e o papel não permite. Leitor tentando lançar |
| `404` | O recurso não existe **ou não é seu** — ver *O que o erro não conta* |
| `409` | Uma regra de domínio recusou o estado atual. É o status da maior parte do catálogo |
| `422` | A requisição foi entendida e os valores não passam na validação |
| `429` | Tentativas demais (login, recuperação de senha) |
| `500` | Falha nossa. **Nunca carrega `detail` com conteúdo** — ver abaixo |

**`409` e `422` não se confundem:** `422` é *"este valor não serve"* e se corrige mudando o
corpo; `409` é *"o mundo não está no estado que essa operação exige"* e o corpo está certo.
Pagar uma fatura encerrada é `409`; pagar com valor negativo é `422`.

## O catálogo

Erro previsível tem código, e **o código entra aqui antes de existir no código**
(`docs/08-fluxos/novo-endpoint.md`). Os que o domínio já força:

| Código | Status | Quando |
|---|---|---|
| `CORPO_INVALIDO` | 400 | O corpo não é JSON válido, ou um valor não cabe no tipo — enum fora da lista, número onde se espera texto. **Não repete o valor recebido**: ecoar entrada em mensagem de erro é como se planta XSS na tela que a mostra |
| `NAO_AUTENTICADO` | 401 | Sem sessão, ou sessão expirada |
| `CREDENCIAIS_INVALIDAS` | 401 | Login. **A mesma resposta para e-mail inexistente e senha errada** |
| `MUITAS_TENTATIVAS` | 429 | Login ou recuperação de senha barrados pelo atraso progressivo |
| `SEM_PERMISSAO` | 403 | O papel no ambiente não permite a operação |
| `NAO_ENCONTRADO` | 404 | Recurso inexistente, ou de um ambiente a que o usuário não tem acesso. **Cobre também rota e arquivo estático que não existem** — um `404` de asset não é falha nossa, e mandá-lo para o `500` enche o log de stack trace por erro de digitação |
| `EMAIL_JA_CADASTRADO` | 409 | Cadastro com e-mail que já existe. **É o único ponto do sistema que revela a existência de uma conta**, e não tem como não revelar: dois cadastros com o mesmo e-mail seriam o mesmo login. Login e recuperação continuam respondendo igual — a contenção do cadastro aberto é o que fecha esta porta, e está adiada de propósito (`docs/01-arquitetura/seguranca.md`) |
| `VALIDACAO` | 422 | Um ou mais campos inválidos. Traz `erros` |
| `SENHA_ATUAL_INVALIDA` | 422 | Troca de senha com a senha atual errada. **É `422` e não `401`**: o que não confere é um valor do corpo, e um `401` mandaria a pessoa para o login no meio de uma troca que nem começou. Conta para o mesmo bloqueio do login (`docs/02-dominio/usuario.md`) |
| `TELEGRAM_JA_VINCULADO` | 409 | Outro usuário já declarou aquele `chat id`. Revela que **alguém** o usa, e é informação que o dono do chat precisa ter: o vínculo não é verificado, e um id ocupado por engano fica calado para sempre |
| `CONTA_INATIVA` | 409 | Lançamento **do usuário** numa conta inativa. O que o ciclo cria não passa por aqui |
| `CONTA_COM_LANCAMENTO` | 409 | Excluir uma conta que já teve lançamento. O histórico é o saldo, e o caminho é inativar (`docs/02-dominio/conta.md`) |
| `CATEGORIA_NAO_ESCOLHIVEL` | 409 | Categoria inativa, raiz com filho ativo, ou categoria de sistema |
| `CATEGORIA_DE_OUTRO_SENTIDO` | 409 | Categoria de `ENTRADA` num lançamento de `SAIDA`, ou o contrário. **A regra é de escolha, não de dado**: o estorno herda a categoria do original com o sentido invertido e não passa por aqui (`docs/02-dominio/categoria.md`) |
| `CATEGORIA_COM_LANCAMENTO` | 409 | Excluir categoria cuja árvore tem lançamento. O caminho é inativar |
| `CATEGORIA_DE_SISTEMA_PROTEGIDA` | 409 | Renomear, inativar, excluir uma categoria de sistema — ou pendurar subcategoria nela. O sistema depende dela **por identidade**, e sem ela o ciclo não consegue lançar |
| `CATEGORIA_PAI_INVALIDO` | 409 | O `paiId` aponta para uma **subcategoria**. A árvore tem exatamente dois níveis: subcategoria não tem filhos |
| `CATEGORIA_COM_SUBCATEGORIA` | 409 | Excluir uma raiz que ainda tem subcategoria. Excluir a raiz orfanaria a filha; o caminho é esvaziar a árvore antes, ou inativar a raiz |
| `CATEGORIA_SEM_COR_PROPRIA` | 409 | Trocar a cor de uma **subcategoria**. Ela herda a cor da raiz e não tem cor própria (`docs/02-dominio/categoria.md`) |
| `FATURA_NAO_RECEBE_PAGAMENTO` | 409 | A fatura não é `FECHADA` com `a pagar` maior que zero |
| `FATURA_NAO_ABRE` | 409 | Não é a última fechada, ou já encerrou |
| `FATURA_FORA_DO_CICLO` | 409 | A transição pedida não sai do estado em que a fatura está: fechar o que não é `ABERTA`, abrir pelo ciclo o que não é `FUTURA`. **Não é erro de usuário** — é a invariante do ciclo recusando uma corrida entre duas rodadas da rotina |
| `LANCAMENTO_DO_CICLO` | 409 | Excluir o que o ciclo criou: parcela isolada, par de rolagem, lançamento de abertura. Também corrigir nele o que não é do usuário: na abertura só `valor` e `dataEvento` se corrigem, no resto só `valor` |
| `LANCAMENTO_COM_ESTORNO` | 409 | Excluir um lançamento que tem estorno apontando para ele. O estorno ficaria órfão; exclui-se o estorno primeiro |
| `PARCELA_ISOLADA` | 409 | Excluir **uma** parcela de um parcelamento. Quebraria a soma das parcelas, e o usuário já não edita parcela sozinha: quem se arrepende exclui o **parcelamento** (`docs/02-dominio/recorrencia.md`) |
| `TRANSFERENCIA_MESMA_CONTA` | 409 | Origem e destino iguais. Transferência é um par entre contas **diferentes** (`docs/02-dominio/lancamento.md`) |
| `BENEFICIO_NAO_TRANSFERE` | 409 | Conta `BENEFICIO` como origem ou destino de transferência. O saldo dela não é fungível — entra por receita e sai por gasto no meio dele |
| `CARTAO_SEM_SALDO_INICIAL` | 422 | Saldo inicial numa conta `CARTAO` |
| `TIPO_DE_CONTA_IMUTAVEL` | 409 | Trocar o tipo de uma conta que já tem lançamento |
| `CONTA_NAO_E_APLICACAO` | 409 | Informar o **valor atual** de uma conta que não é `APLICACAO`. O saldo das outras é a soma do que se movimentou de verdade; informá-lo à mão seria inventar dinheiro sem fato por trás (`docs/02-dominio/aplicacao-patrimonio.md`) |
| `CONTA_NAO_E_CARTAO` | 409 | Ler fatura, limite ou ciclo de uma conta que não é `CARTAO`. Fatura é recorte de um período do **contrato de cartão**, e as outras contas não têm ciclo nenhum para recortar (`docs/02-dominio/fatura-cartao.md`) |
| `CONTA_NAO_E_CORRENTE` | 409 | Importar extrato numa conta que não é `CORRENTE` (`docs/05-integracoes/ofx-conta.md`) |
| `MEIO_INCOMPATIVEL_COM_CONTA` | 409 | O tipo do meio não casa com o tipo da conta: `DEBITO`/`PIX`/`BOLETO` fora de uma `CORRENTE`, `DINHEIRO` fora de uma `CARTEIRA`, `BENEFICIO` fora de uma `BENEFICIO`, `CREDITO` fora de uma `CARTAO` — ou qualquer meio apontando para uma `APLICACAO`, com que não se paga (`docs/02-dominio/meio-de-pagamento.md`) |
| `TIPO_DE_MEIO_IMUTAVEL` | 409 | Trocar o tipo de um meio que já tem lançamento |
| `MEIO_COM_LANCAMENTO` | 409 | Excluir um meio que já teve lançamento. O caminho é inativar |
| `MEIO_DUPLICADO_NA_CONTA` | 409 | A conta já tem um meio desse tipo. O par `(conta, tipo)` identifica o meio, e só `CREDITO` se repete — um contrato tem vários cartões (`docs/02-dominio/meio-de-pagamento.md`) |
| `MEIO_INATIVO` | 409 | Lançamento **do usuário** num meio inativo, nem por captura |
| `MEIO_NAO_PARCELA` | 409 | Parcelar uma compra num meio que não é `CREDITO`. **Só o cartão tem fatura e só ele parcela** — o que espalha a cobrança pelos meses é a fatura de cada parcela, e fora do crédito não há fatura nenhuma (`docs/02-dominio/meio-de-pagamento.md`) |
| `MEIO_NAO_RECORRE` | 409 | Criar recorrência num meio que não é `CREDITO`. Hoje o gatilho da ocorrência é o **fechamento da fatura**, e fora do cartão não há fatura que dispare nada — a recorrência de débito e boleto espera a rotina de virada do mês (`docs/02-dominio/recorrencia.md`) |
| `AMBIENTE_INVALIDO` | 409 | Categoria de outro ambiente, ou conta sem vínculo (`ADR-0004`) |
| `COMPARTILHAMENTO_JA_EXISTE` | 409 | A conta ou o cartão já está compartilhado com aquele ambiente — inclusive ao aceitar uma oferta para um ambiente que já o recebeu. Um objeto tem no máximo um vínculo por destino (`docs/02-dominio/compartilhamento.md`) |
| `CONTA_CARTAO_NAO_SE_COMPARTILHA` | 409 | Compartilhar uma conta `CARTAO`. Dar a conta inteira entregaria todos os cartões do contrato; compartilha-se **um** cartão dela, pelo meio |
| `SO_CARTAO_SE_COMPARTILHA` | 409 | Compartilhar sozinho um meio que não é `CREDITO`. Pix, débito e boleto são a conta: vão junto quando se compartilha a conta, e não têm sentido sem ela |
| `OFERTA_JA_PENDENTE` | 409 | Já há uma oferta daquele cartão esperando resposta daquele e-mail. Para mudar algo, cancela-se a pendente e oferece-se de novo |
| `OFERTA_NAO_PENDENTE` | 409 | Aceitar, recusar ou cancelar uma oferta de cartão que já foi respondida ou cancelada. Oferta é resposta única |
| `OFERTA_PARA_SI_MESMO` | 422 | Oferecer o cartão ao próprio e-mail. Para os seus ambientes o caminho é o compartilhamento direto, que não espera aceite |
| `AMBIENTE_DESTINO_INVALIDO` | 422 | O destino não é um ambiente em que o usuário altera o dado — sem acesso, ou só de leitura —, ou é o ambiente de origem. **Não distingue os dois casos**: dizer que o id existe e é de outra pessoa seria contar o que o erro não pode contar |
| `CONVITE_JA_PENDENTE` | 409 | Já há um convite pendente para aquele e-mail naquele ambiente. Um e-mail tem no máximo um convite pendente por ambiente; para trocar o papel, cancela-se o pendente e convida-se de novo (`docs/02-dominio/ambiente-financeiro.md`) |
| `JA_TEM_ACESSO` | 409 | Convidar quem já tem acesso ao ambiente — o próprio dono incluído —, ou aceitar convite de um ambiente em que já se está. **Só o dono o recebe na hora de convidar**, e o dono já vê a lista de quem tem acesso: o erro não conta nada que a tela dele não mostre |
| `CONVITE_NAO_PENDENTE` | 409 | Aceitar, recusar ou cancelar um convite que já foi respondido ou cancelado. Convite é resposta única |
| `DONO_NAO_SAI` | 409 | O dono tentando sair do ambiente, ou alguém tentando removê-lo. **Não há saída que deixe o ambiente órfão**: o caminho é transferir a propriedade antes, e isso ainda não existe |
| `ARQUIVO_INVALIDO` | 422 | O arquivo enviado para importar não veio, veio vazio, não começa com `%PDF`, ou passa de 2 MB. Recusado na borda, antes de qualquer leitura (`docs/05-integracoes/boleto-condominio.md`) |
| `PDF_ILEGIVEL` | 422 | O PDF não se deixa ler: malformado, protegido por senha, com mais de 5 páginas ou sem texto selecionável — o escaneado cai aqui (`ADR-0017`) |
| `DOCUMENTO_DE_OUTRO_TIPO` | 422 | O PDF se leu, mas não é um documento do tipo escolhido: falta a marca da administradora, o quadro da composição ou uma linha digitável com dígitos verificadores válidos |
| `COMPOSICAO_NAO_CONFERE` | 422 | O documento é do tipo, mas a leitura não fecha: quadro fora do formato, linha incompleta, ou a soma das linhas diferente do total, do valor impresso ou da linha digitável. **A leitura é tudo ou nada** (`docs/02-dominio/importacao-conciliacao.md`) |
| `MEIO_NAO_E_BOLETO` | 409 | Salvar itens de um boleto num meio que não é `BOLETO`. O sistema não cria o meio sozinho |
| `LINHA_JA_LANCADA` | 409 | Salvar uma linha de documento que já virou lançamento neste ambiente. A origem é única por ambiente, documento e linha. Vale também para a linha do extrato já efetivada ou ignorada |
| `MEIO_FORA_DA_CONTA_CORRENTE` | 409 | Salvar itens de um holerite num meio que não move conta `CORRENTE` (cartão, dinheiro, benefício) |
| `SENTIDO_NAO_CONFERE` | 422 | Lançar itens de holerite em que, num mesmo documento, as entradas passam do total de vencimentos ou as saídas passam do total de descontos. Nada do lote entra (`docs/02-dominio/importacao-conciliacao.md`) |

**Cada linha aponta para uma invariante já escrita no domínio.** Código novo sem invariante
por trás é sinal de regra inventada no controller — e regra no controller é proibida
(regra 1 do `CLAUDE.md`).

## O que o erro não conta

- **Rota de `/api/**` sem sessão responde `401`, não `404`.** O interceptador de sessão roda
  **antes** do roteamento, então um anônimo recebe a mesma resposta para rota existente e
  inexistente — ele não descobre a superfície da API pelo código de erro. Com sessão válida, a
  rota inexistente responde `404` normalmente. Arquivo estático não passa pelo interceptador e
  responde `404` direto.
- **`404` cobre "não existe" e "não é seu".** Distinguir `403` de `404` num ambiente alheio
  conta ao curioso que aquele ambiente existe, e o identificador é sequencial. O `403` só
  aparece **dentro** de um ambiente a que a pessoa já tem acesso — ali ela já sabe que ele
  existe, e o que falta é papel.
- **O login responde igual em tudo.** Mesmo código, mesma mensagem e **mesmo tempo** para
  e-mail inexistente e senha errada. A recuperação de senha segue a mesma regra: responde
  igual exista ou não a conta.
- **`500` nunca carrega detalhe.** Sem stack trace, sem mensagem de exceção, sem SQL. O que
  vai para o cliente é o código e um identificador de ocorrência; o resto vai para o log — e
  o log obedece `docs/01-arquitetura/seguranca.md`, que proíbe valor e descrição de lançamento
  ali dentro.
- **Nenhuma mensagem repete o que o usuário mandou.** Ecoar entrada em mensagem de erro é como
  se planta *cross-site scripting* na tela que mostra o erro.

## Invariantes

- Todo erro previsível tem `codigo`, e o código está neste doc.
- O cliente decide pelo `codigo`; mensagem nunca é contrato.
- `VALIDACAO` devolve **todos** os campos inválidos de uma vez.
- Recurso de ambiente ao qual o usuário não tem acesso responde `404`, igual a inexistente.
- Login e recuperação de senha respondem o mesmo código, a mesma mensagem e no mesmo tempo,
  exista ou não a conta.
- `500` não expõe stack trace, mensagem de exceção, SQL nem valor informado.
- Código de erro só é removido ou renomeado com quebra registrada (`04-api/convencoes`).

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Forma da URL, formatos, paginação e compatibilidade | `04-api/convencoes` |
| Por que o ambiente sem acesso responde como inexistente | `01-arquitetura/seguranca` |
| A invariante por trás de cada código | o doc do agregado em `02-dominio/` |
| Roteiro de criar ou mudar endpoint | `08-fluxos/novo-endpoint` |
