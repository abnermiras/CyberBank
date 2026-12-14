---
id: 02-dominio/aplicacao-patrimonio
titulo: Aplicação e patrimônio
dono: aplicacao como conta, aporte e resgate, atualizacao do valor atual e o calculo do patrimonio
ler-junto: [02-dominio/conta, 02-dominio/lancamento, 06-interface/reserva, 00-produto/roadmap]
status: rascunho
---

# Aplicação e patrimônio

É a fatia da aposta que entra na Fase 1 (`docs/00-produto/roadmap.md`). O que ela precisa
entregar é uma frase: **quanto eu tenho**, e não só para onde o dinheiro foi.

Escopo fechado pelo roadmap: valor atual informado **à mão**. Sem rentabilidade calculada,
sem cotação, sem consulta a serviço externo — custo externo zero é restrição.

## Aplicação é uma conta

Aplicação tem saldo, recebe dinheiro e devolve dinheiro. Isso é uma conta
(`docs/02-dominio/conta.md`): tipo `APLICACAO`, com `entraNoFluxoDeCaixa = false`.

Não é entidade própria porque entidade própria teria que reaprender saldo, extrato e
transferência — tudo que Conta já sabe fazer.

O que a distingue das outras contas:

- Nenhum meio de pagamento aponta para ela: **não se compra com uma aplicação**. Para
  gastar, resgata-se primeiro.
- Mover dinheiro para ela **não é gasto**.

**Poupança é uma aplicação**, não um tipo de conta à parte: mesmo comportamento em tudo
que o sistema modela. O mesmo vale para CDB, reserva de emergência e afins — o que muda
entre eles (liquidez, imposto, risco) o Cyberbank não acompanha na Fase 1.

**`APLICACAO` não tem `subtipo`:** o nome da conta basta. A regra é a de `conta.md` — só
vira campo se alguma **regra do sistema** mudar por subtipo, e hoje nenhuma muda. CDB,
poupança e reserva de emergência são nomes, não comportamentos. **Revisitar se** liquidez,
imposto ou risco entrarem no modelo.

## Aporte e resgate

São transferências, e nada além disso (`docs/02-dominio/lancamento.md`):

| Operação | O par de lançamentos |
|---|---|
| **Aporte** | `SAIDA` na conta corrente + `ENTRADA` na aplicação, mesmo `transferenciaId` |
| **Resgate** | `SAIDA` na aplicação + `ENTRADA` na conta corrente |

Como toda transferência, carregam **categoria de sistema** — "Aporte" e "Resgate"
(`docs/02-dominio/categoria.md`) — e **não aparecem no relatório de gasto por categoria**. Guardar dinheiro não é despesa; se aparecesse, o relatório de gasto mentiria
e comparar mês a mês ficaria distorcido por quem aportou muito.

**Consequência aceita, e ela precisa aparecer na tela:** o mês deixa de fechar na soma
simples. Quem recebeu 5 mil, gastou 3 e guardou 2 vê 3 de gasto e some com 2. O dashboard
mostra **uma linha "guardado" separada do gasto** — fora do relatório por categoria, mas
visível no fechamento do mês, senão o usuário procura o dinheiro que sumiu.
Regras da tela: `docs/06-interface/dashboard.md`.

## O valor atual, e por que ele também é lançamento

Uma aplicação rende. O saldo dos aportes diz quanto foi colocado, não quanto vale hoje.

Quando o usuário informa o valor atual, o sistema **não sobrescreve nada**: ele cria um
lançamento de **rendimento** na conta de aplicação, com a diferença entre o valor
informado e o saldo atual — `ENTRADA` se rendeu, `SAIDA` se perdeu.

Isso mantém de pé a regra que vale para todas as contas: *saldo é a soma dos lançamentos,
sempre, sem campo guardando total*. E dá de graça três coisas: o rendimento tem data,
aparece no extrato, e o histórico de quanto a aplicação valeu ao longo do tempo existe sem
tabela nova.

O lançamento de rendimento carrega a categoria de sistema "Rendimento" e não entra no fluxo de caixa — ele não é
receita da vida, é a aplicação valendo mais. Nasce `REALIZADO`: o valor informado é o de hoje.

A **conta corrente que rende** também recebe esse lançamento, pela importação do extrato, com o
valor que o banco informou no mês (`docs/05-integracoes/ofx-conta.md`).

**Quando o usuário passa meses sem atualizar, o sistema não faz nada com o número — e diz
isso.** É a **regra 7** do `CLAUDE.md`: valor informado nunca é extrapolado nem corrigido
sozinho. Não há rendimento estimado nem projeção de curva; o saldo continua sendo o último
valor informado.

O que muda é o que a tela mostra:

- Toda aplicação exibe **a data da última atualização** — a `dataEvento` do último lançamento
  de rendimento, ou a da abertura, se nunca houve. Não é campo: é consulta, como todo o resto.
- Passados **30 dias** sem atualização, a aplicação aparece marcada como **desatualizada**, e
  o patrimônio que a inclui carrega a mesma marca. Trinta dias porque o ritmo do app é mensal
  — é o prazo em que o próprio usuário espera já ter olhado. **Revisitar se** a marca aparecer
  o tempo todo e virar ruído.

Número velho apresentado como atual é pior que número nenhum; número velho **com a idade ao
lado** é honesto e continua servindo.

**Aplicação que nunca teve valor informado não é desatualizada.** Ela não tem idade: marcar de
velho o que nunca existiu é ruído, e ruído é como a marca perde o sentido. A tela diz *sem valor
informado* e para por aí (`docs/06-interface/reserva.md`).

**Informar o valor que a aplicação já vale não grava nada, e não é erro.** Zero não é
lançamento, e não houve fato — o sistema responde com o mesmo estado em vez de recusar. Quem
recusa é o domínio, contra si mesmo: a fábrica do rendimento não aceita diferença zero, e é o
caso de uso que não chega a chamá-la.

## Patrimônio

**Patrimônio = soma do saldo de todas as contas do ambiente**, aplicações e cartões
inclusive. É consulta, não entidade: nada é armazenado.

Dívida de cartão não é mais um termo separado nesta conta: o contrato de cartão **é** uma
conta `CARTAO` de saldo negativo (`ADR-0003`), e somar as contas já desconta.

**Qual saldo entra:** o **realizado** de todas as contas, e nada além disso — a `CARTAO`
não é caso especial. A frase que parecia regra virou consequência: **dívida futura já é sua;
receita futura ainda não.** A parcela de 2027 pesa hoje porque é `PROVISIONADA` (a compra
aconteceu); o salário do mês que vem não pesa porque é `PREVISTO` (`ADR-0006`).

Conta compartilhada entra no patrimônio de **todos** os ambientes que a usam
(`docs/02-dominio/compartilhamento.md`). Isso é conta conjunta, não bug — e é por isso que
somar os patrimônios de vários ambientes não é uma tela que o sistema oferece.

A distinção que dá sentido a tudo:

| Leitura | O que responde |
|---|---|
| **Fluxo de caixa** | Só contas com `entraNoFluxoDeCaixa = true`. "Quanto entrou e saiu da minha vida este mês" |
| **Patrimônio** | Todas as contas, com a `CARTAO` negativa. "Quanto eu tenho de verdade" |

Um aporte muda o fluxo de caixa do mês e **não muda o patrimônio** — o dinheiro só trocou
de bolso. Se um aporte alterar o patrimônio, é bug.

**Pagar uma fatura também não muda o patrimônio**, e não por regra: pagamento de fatura é
uma transferência (`docs/02-dominio/fatura-cartao.md`), e transferência move dinheiro de
bolso sem criar nem destruir nada.

## Invariantes

- Conta `APLICACAO` tem `entraNoFluxoDeCaixa = false`.
- Nenhum meio de pagamento aponta para uma conta `APLICACAO`.
- Aporte e resgate são sempre um par de lançamentos com o mesmo `transferenciaId`.
- Aporte, resgate e rendimento carregam categoria de sistema e nunca entram no relatório de gasto.
- Patrimônio nunca é armazenado; é sempre derivado dos saldos.
- O valor de uma aplicação nunca é estimado pelo sistema: só o usuário o informa, e a idade
  do último valor é sempre visível.
- Conta `APLICACAO` tem `entraEmCaixa = false`: aplicação não é caixa
  (`docs/02-dominio/conta.md`).
- Pagar fatura não altera o patrimônio, pelo mesmo motivo do aporte.
- Aporte e resgate não alteram o patrimônio total. Só rendimento altera.

## Fora da Fase 1

Rentabilidade calculada, cotação automática, preço de ativo e meta com valor-alvo. A meta
ainda não tem doc dono — quando a Fase 3 chegar, ela ganha o dela.
