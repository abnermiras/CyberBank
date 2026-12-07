# Cyberbank

App de finanças pessoais auto-hospedado e **multiusuário**. Evolução do RaspyBank —
**não é refatoração**: modelo de domínio e arquitetura novos. Aposta central: enxergar a
vida financeira inteira — entrada, gasto, investido, guardado. O **ambiente financeiro**
é o dono de todo dado; usuário só tem acesso a ambientes.

**Stack:** Java 21 + Spring Boot · PostgreSQL · Docker · Raspberry Pi (self-hosted, custo externo zero).

---

## Regra de contexto (leia antes de qualquer coisa)

**Não faça varredura no repositório.** Nada de `grep`/`glob` amplo, nada de ler `docs/`
inteiro, nada de abrir arquivos "para entender o projeto". Este arquivo é o roteador:
localize a tarefa na tabela abaixo, leia **apenas** os docs listados e vá.

- **O código tem endereço, e ele é o nome do doc** (`ADR-0008`): o doc dono de um assunto em
  `docs/02-dominio/` nomeia o pacote de domínio daquele assunto, e a mesma regra vale nas
  outras camadas. Você nunca precisa procurar o código de uma tarefa — a rota já o entrega.
- Se a tarefa não estiver na tabela → leia `docs/INDEX.md` (só ele) e escolha de lá.
- Se um doc listado referenciar outro em `ler-junto:`, leia **só se precisar de fato**.
- Se um doc estiver com `status: stub`, o conteúdo não existe: **pergunte, não invente**.
- Terminou uma tarefa? Atualize o doc dono do fato que mudou (a tabela diz qual é).
- Antes de mudar de tarefa, rode `/clear`. Contexto de tarefa anterior é desperdício.
- **Sessão nova, antes da primeira tarefa:** leia `claude/estado-do-projeto.md` — onde o
  projeto parou, o que já foi decidido e qual é o próximo passo. Ele **não** entra em rota de
  tarefa nenhuma (`ADR-0008`), então nunca o abra junto com um fluxo.

## Roteamento: tarefa → documentos

| Tarefa | Leia exatamente |
|---|---|
| Novo meio de pagamento | `docs/08-fluxos/novo-meio-de-pagamento.md` |
| Nova integração externa (banco, extrato, canal) | `docs/08-fluxos/nova-integracao-externa.md` |
| Novo endpoint / mudança de contrato de API | `docs/08-fluxos/novo-endpoint.md` |
| Mudança de schema / nova migration | `docs/08-fluxos/nova-migration.md` |
| Papel, convite ou permissão de ambiente | `docs/02-dominio/ambiente-financeiro.md` |
| Perfil, avatar, senha, Telegram do usuário | `docs/02-dominio/usuario.md` |
| Compartilhar conta ou cartão entre ambientes | `docs/02-dominio/compartilhamento.md` |
| **Funcionalidade nova / caso de uso** | `docs/08-fluxos/novo-caso-de-uso.md` |
| Nova regra de negócio ou mudança de invariante | `docs/08-fluxos/nova-regra-de-dominio.md` |
| Corrigir bug | `docs/08-fluxos/correcao-de-bug.md` |
| Mexer no bot do Telegram | `docs/05-integracoes/telegram-bot.md` + `docs/06-interface/bot-conversas.md` |
| Mexer na captura de notificação de compra | `docs/05-integracoes/captura-notificacao.md` + `docs/02-dominio/lancamento.md` |
| Categorização automática | `docs/02-dominio/regras-categorizacao.md` + `docs/02-dominio/categoria.md` |
| Fatura, parcelamento, recorrência | `docs/02-dominio/fatura-cartao.md` + `docs/02-dominio/recorrencia.md` |
| Pagar fatura, rolagem, corrigir fatura paga | `docs/02-dominio/fatura-pagamento.md` |
| Home / relatório do mês | `docs/06-interface/dashboard.md` + `docs/04-api/endpoints-relatorios.md` |
| Painel (histórico, meses, anos, patrimônio no tempo) | `docs/06-interface/painel.md` + `docs/04-api/endpoints-relatorios.md` |
| Deploy, ambiente, incidente | `docs/07-operacao/deploy.md` ou `docs/07-operacao/runbook.md` |
| Montar o homeserverprod / troca de servidores | `docs/07-operacao/passagem-para-homeserver.md` |
| Escrever/ajustar testes | `docs/07-operacao/testes.md` |
| Decisão arquitetural nova | `docs/01-arquitetura/decisoes/README.md` |
| Não sei / é outra coisa | `docs/INDEX.md` |

Os fluxos em `docs/08-fluxos/` já trazem, no topo, a lista fechada de docs a abrir —
é a rota mais barata. Prefira sempre entrar por um fluxo.

## Regras duras do código

1. Regra de negócio vive no domínio. Nunca em controller, nunca em repository.
2. Entidade de domínio ≠ entidade JPA ≠ DTO de API. A conversão é explícita.
3. Nada de dependência nova sem ADR. Nada de serviço pago. Nada que não rode no Pi.
4. Toda mudança de schema é migration versionada — nunca `ddl-auto: update`.
5. Todo valor monetário é inteiro em centavos. **Data de domínio** (`dataEvento`, `dataEfeito`, datas de fatura) é **dia local, sem hora nem fuso**. **Instante** — carimbo de auditoria, hora em que a rotina rodou — é armazenado em UTC. **O dia local é sempre o horário oficial de Brasília**, para todo usuário e em qualquer host: é ele que decide quando o dia virou para as rotinas.
6. Um fato mora em um doc só. Se você precisou repetir, é sinal de que está no doc errado.
7. **Valor informado pelo usuário nunca é extrapolado nem corrigido pelo sistema.** Ele carrega a data em que foi informado, e a tela mostra essa idade. Vale para o valor atual de uma aplicação (`docs/02-dominio/aplicacao-patrimonio.md`) e para o limite do cartão (`docs/02-dominio/meio-de-pagamento.md`).
8. **Um assunto, um pacote** (`ADR-0008`). O pacote tem o nome do doc dono; nenhuma regra dele vive fora dali; não há pasta de topo por camada. Regra que precisa de dois pacotes de domínio é erro de modelagem, não de organização.
9. **Domínio referencia domínio por `id`, nunca pelo objeto** (`ADR-0010`). Quem junta dois assuntos é a camada de aplicação. Um teste no build reprova import entre pacotes de domínio, e ele não tem exceções.
10. **Código não leva comentário.** O *porquê* mora no doc dono — e `ADR-0008` garante que ele
    tem endereço fixo. O código diz *o quê*, e quem carrega a intenção é o nome: da classe, do
    método, da variável, do teste. Nada de Javadoc, nada de comentário de bloco, nada de `//`
    explicando a linha de baixo. É a mesma economia de contexto da regra lá em cima: comentário
    é o doc repetido dentro do arquivo, e as duas cópias divergem. Precisou explicar? O texto
    vai para o doc, e a tabela de roteamento diz qual é. Vale para **código novo**: migration já
    aplicada não se edita (checksum do Flyway), e o que foi escrito antes desta regra só é
    limpo quando alguém encostar no arquivo (`docs/01-arquitetura/padroes-de-codigo.md`).

## Comandos

Build/run/test: `docs/07-operacao/build-e-run.md`. Não os reproduza aqui.
