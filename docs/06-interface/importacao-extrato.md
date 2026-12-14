---
id: 06-interface/importacao-extrato
titulo: Importação do extrato de conta
dono: a tela do extrato de conta em OFX: os grupos do grid, as barras, o aviso de abertura e o rodape de saldos
ler-junto: [06-interface/importacao, 02-dominio/importacao-conciliacao, 05-integracoes/ofx-conta]
status: ativo
---

# Importação do extrato de conta

Parte da tela de importação (`docs/06-interface/importacao.md`), com módulo próprio:
`static/assets/js/telas/importacao-extrato-ofx.js`. Escolher **Extrato de conta (OFX)** no tipo
troca as etapas 2 a 4. Toda regra é de `docs/02-dominio/importacao-conciliacao.md`.

| Etapa | Regra |
|---|---|
| **2. Conta e banco** | Combo das contas `CORRENTE` ativas, próprias e compartilhadas; com uma só, já vem escolhida. Combo do banco: **Nubank** ou **Outro banco** |
| **3. Envio** | Um `.ofx`, escolher já envia. A dica lembra de importar **antes** o holerite, o boleto e a fatura do mês |
| **4. Grid** | O aviso da abertura, as linhas agrupadas pelo que vai acontecer, as barras e o rodapé |

## O aviso da abertura

Aparece só quando o arquivo propõe mudá-la. É uma caixa **já marcada**, com o saldo e o dia
novos, os atuais e o motivo. Desmarcar recalcula o rodapé na hora, e a diferença mostra o efeito.
A mudança volta a ser dita na confirmação de efetivar.

No mesmo lugar saem dois avisos: **falta um mês** (o saldo do banco antes do período difere do
sistema) e **rendimento de fora** (o período não é um mês fechado).

## Os grupos

| Grupo | Abaixo da linha |
|---|---|
| **Novas** | `→ CATEGORIA`, `SEM CLASSIFICAÇÃO · VAI PARA PENDÊNCIAS` ou `→ RENDIMENTO DA CONTA NO MÊS` |
| **Já estão no sistema** | Com o que casa, o dia e, se houver, `DIFERE EM R$ …`. Link **lançar como novo** na linha comum |
| **Transferências entre contas** | `VAI PARA` ou `VEM DE` a outra conta |
| **Para depois** | O motivo. No pagamento de fatura, pede para importar a fatura e enviar o arquivo de novo |
| **Ignoradas** | Linha apagada e riscada |
| **Já importadas** e **ignoradas antes** | Recolhidas, só o número e o total |

A linha com sugestão recusada mostra o link **casar com o que já existe**. Descrição só se edita
na linha que vai virar lançamento ou transferência.

## As barras

Marque as linhas e escolha **uma** saída: **Classificar** (pede categoria de um sentido só),
**Transferência** (pede a outra conta), **Deixar para depois**, **Ignorar** ou **Desfazer**.
Pagamento de fatura e rendimento não se classificam nem viram transferência, e a dica explica
isso. Cada ação vai na hora para o rascunho do servidor: fechar a página não perde nada.

O combo da outra conta não oferece `CARTAO` nem `BENEFICIO`.

## O rodapé

| Saldo no banco | Saldo no sistema | Diferença | Ficam de fora |
|---|---|---|---|
| O do fim do período | Como ficará **depois de efetivar** | Banco menos sistema. Verde em zero | Para depois + ignoradas, inclusive as de antes |

Com tudo em dia, **a diferença é igual ao que ficou de fora**. Se não for, falta um mês ou há
lançamento na conta que o banco não tem.

Se alguma linha nova não tem meio, aparece um combo de meio, que vale para todas elas.
**Efetivar importação** fica desabilitado até a escolha e pede confirmação numa linha só, com as
quantidades. Depois, sobram no grid só as que ficaram para depois, e o aviso diz se o saldo fechou.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| As outras fontes, a porta da tela e os estados vazios | `06-interface/importacao` |
| O que cada saída faz | `02-dominio/importacao-conciliacao` |
