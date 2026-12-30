---
id: INDEX
titulo: Mapa completo da documentacao
dono: o indice de todos os documentos
ler-junto: []
status: ativo
---

# Mapa da documentacao

> Gerado por `docs/_tools/docs.py index`. Nao edite a mao.

Leia este arquivo **so quando a tabela de roteamento do `CLAUDE.md` nao resolver**.
Regras de escrita: `docs/CONVENTIONS.md`.

## Raiz

| Documento | Dono do fato | Status |
|---|---|---|
| [`CONVENTIONS.md`](CONVENTIONS.md) | regras de escrita, nomeação, front-matter e manutenção dos docs | ativo |

## Produto — o que estamos construindo e por que

| Documento | Dono do fato | Status |
|---|---|---|
| [`glossario.md`](00-produto/glossario.md) | o significado canônico de cada termo do domínio e onde vivem as regras de cada um | ativo |
| [`jornadas.md`](00-produto/jornadas.md) | o passo a passo das jornadas principais e onde o sistema perde o usuario | stub |
| [`roadmap.md`](00-produto/roadmap.md) | ordem de construcao, criterio de pronto de cada fase e o que fica congelado | ativo |
| [`visao.md`](00-produto/visao.md) | problema, aposta central, público e restrições | ativo |

## Arquitetura — como o sistema e organizado

| Documento | Dono do fato | Status |
|---|---|---|
| [`ambientes-de-execucao.md`](01-arquitetura/ambientes-de-execucao.md) | quais ambientes existem, em que maquina cada um roda e o que muda entre eles | ativo |
| [`decisoes/ADR-0000-template.md`](01-arquitetura/decisoes/ADR-0000-template.md) | formato padrão de uma ADR | ativo |
| [`decisoes/ADR-0001-nome-ambiente-financeiro.md`](01-arquitetura/decisoes/ADR-0001-nome-ambiente-financeiro.md) | a decisão sobre a colisão do termo ambiente | ativo |
| [`decisoes/ADR-0002-isolamento-por-ambiente.md`](01-arquitetura/decisoes/ADR-0002-isolamento-por-ambiente.md) | como o isolamento entre ambientes financeiros e imposto | ativo |
| [`decisoes/ADR-0003-cartao-de-credito-e-conta.md`](01-arquitetura/decisoes/ADR-0003-cartao-de-credito-e-conta.md) | como a dívida de cartão é representada e o que isso faz com o pagamento de fatura | ativo |
| [`decisoes/ADR-0004-compartilhamento-entre-ambientes.md`](01-arquitetura/decisoes/ADR-0004-compartilhamento-entre-ambientes.md) | o que o compartilhamento faz com a regra de isolamento do ADR-0002 | ativo |
| [`decisoes/ADR-0005-rolagem-entre-faturas.md`](01-arquitetura/decisoes/ADR-0005-rolagem-entre-faturas.md) | como o saldo nao pago de uma fatura chega na fatura seguinte | ativo |
| [`decisoes/ADR-0006-situacao-provisionado.md`](01-arquitetura/decisoes/ADR-0006-situacao-provisionado.md) | por que a situacao do lancamento tem tres valores e nao dois | ativo |
| [`decisoes/ADR-0007-email-so-para-recuperar-senha.md`](01-arquitetura/decisoes/ADR-0007-email-so-para-recuperar-senha.md) | a dependencia de SMTP, e o escopo fechado de para que ela serve | ativo |
| [`decisoes/ADR-0008-roteador-vale-para-o-codigo.md`](01-arquitetura/decisoes/ADR-0008-roteador-vale-para-o-codigo.md) | a regra que mantem uma tarefa barata depois que houver codigo, e o orcamento por rota | ativo |
| [`decisoes/ADR-0009-sessao-no-servidor.md`](01-arquitetura/decisoes/ADR-0009-sessao-no-servidor.md) | como a sessao autenticada viaja e por que ela tem estado | ativo |
| [`decisoes/ADR-0010-fronteira-imposta-por-teste.md`](01-arquitetura/decisoes/ADR-0010-fronteira-imposta-por-teste.md) | quem impede a violacao do "um assunto, um pacote", e por que o grafo entre dominios e vazio | ativo |
| [`decisoes/ADR-0011-teste-contra-postgres-real.md`](01-arquitetura/decisoes/ADR-0011-teste-contra-postgres-real.md) | por que nao ha banco em memoria nos testes, e o que isso custa | ativo |
| [`decisoes/ADR-0012-front-estatico-servido-pelo-spring.md`](01-arquitetura/decisoes/ADR-0012-front-estatico-servido-pelo-spring.md) | como o front é construído, onde ele mora e quem o entrega | ativo |
| [`decisoes/ADR-0013-rotina-enxerga-ambientes-por-funcao.md`](01-arquitetura/decisoes/ADR-0013-rotina-enxerga-ambientes-por-funcao.md) | como uma rotina sem sessao atravessa o RLS sem virar bypass | ativo |
| [`decisoes/ADR-0014-usuario-e-um-assunto.md`](01-arquitetura/decisoes/ADR-0014-usuario-e-um-assunto.md) | por que usuario, sessao e senha deixam de morar no pacote do ambiente | ativo |
| [`decisoes/ADR-0015-gestao-de-acesso-por-funcao.md`](01-arquitetura/decisoes/ADR-0015-gestao-de-acesso-por-funcao.md) | como o dono le e remove o acesso de outra pessoa sem que a politica de acesso leia a propria tabela | ativo |
| [`decisoes/ADR-0016-agregado-do-contrato-atravessa-por-funcao.md`](01-arquitetura/decisoes/ADR-0016-agregado-do-contrato-atravessa-por-funcao.md) | como quem recebe um cartão emprestado ve os numeros do contrato inteiro e liquida a fatura sem enxergar nem alterar o lancamento dos outros | ativo |
| [`decisoes/ADR-0017-pdfbox-para-ler-pdf.md`](01-arquitetura/decisoes/ADR-0017-pdfbox-para-ler-pdf.md) | por que o PDFBox e nao outra biblioteca, e as condicoes em que ele pode abrir um arquivo | ativo |
| [`decisoes/ADR-0018-https-por-proxy-reverso.md`](01-arquitetura/decisoes/ADR-0018-https-por-proxy-reverso.md) | por que um proxy reverso e nao TLS na aplicacao, e por que o certificado sai do Let's Encrypt sem abrir porta | ativo |
| [`decisoes/ADR-0019-importacao-escreve-no-passado-do-cartao.md`](01-arquitetura/decisoes/ADR-0019-importacao-escreve-no-passado-do-cartao.md) | por que o lancamento importado nasce na fatura escolhida, por que a fatura passada nasce paga e de tras para frente, e por que o parcelamento pode comecar antes do historico | ativo |
| [`decisoes/ADR-0020-pagamento-da-importacao-e-o-que-entrou.md`](01-arquitetura/decisoes/ADR-0020-pagamento-da-importacao-e-o-que-entrou.md) | por que a importacao da fatura classifica antes de lancar, por que o pagamento da fatura criada e calculado e por que a reimportacao paga o complemento | ativo |
| [`decisoes/ADR-0021-linha-do-extrato-se-vincula-e-o-arquivo-redefine-a-abertura.md`](01-arquitetura/decisoes/ADR-0021-linha-do-extrato-se-vincula-e-o-arquivo-redefine-a-abertura.md) | por que a linha do extrato tem tabela propria com varios lancamentos, e por que importar o passado muda a abertura da conta | ativo |
| [`decisoes/ADR-0022-a-importacao-guarda-as-linhas-lidas.md`](01-arquitetura/decisoes/ADR-0022-a-importacao-guarda-as-linhas-lidas.md) | por que o servidor passou a guardar as linhas de cada documento importado, e o que continua sem ser guardado | ativo |
| [`decisoes/README.md`](01-arquitetura/decisoes/README.md) | índice das ADRs e regra de quando escrever uma | ativo |
| [`estrutura-de-pastas.md`](01-arquitetura/estrutura-de-pastas.md) | a arvore do projeto, a convencao de pacotes, onde criar cada arquivo novo e o que nao se versiona | ativo |
| [`modulos.md`](01-arquitetura/modulos.md) | quais assuntos existem, quem pode depender de quem, e como dois assuntos conversam | ativo |
| [`observabilidade.md`](01-arquitetura/observabilidade.md) | logs, metricas, health checks e alertas | stub |
| [`padroes-de-codigo.md`](01-arquitetura/padroes-de-codigo.md) | nomes de classe por camada, a conversao entre DTO, dominio e JPA, validacao, excecoes e o que e proibido | ativo |
| [`seguranca.md`](01-arquitetura/seguranca.md) | autenticacao, sessao, defesa do login, superficie exposta, segredos e dado sensivel em log | ativo |
| [`visao-geral.md`](01-arquitetura/visao-geral.md) | o estilo, as camadas, a regra de importacao e o caminho de um caso de uso ponta a ponta | ativo |

## Dominio — as regras de negocio

| Documento | Dono do fato | Status |
|---|---|---|
| [`ambiente-financeiro.md`](02-dominio/ambiente-financeiro.md) | o ambiente como agregado dono do dado: papeis, acesso, convite, ciclo de vida e a regra de isolamento | rascunho |
| [`aplicacao-patrimonio.md`](02-dominio/aplicacao-patrimonio.md) | aplicacao como conta, aporte e resgate, atualizacao do valor atual e o calculo do patrimonio | rascunho |
| [`categoria.md`](02-dominio/categoria.md) | a arvore de categorias, o sentido, e o que acontece ao renomear, inativar ou excluir | rascunho |
| [`compartilhamento.md`](02-dominio/compartilhamento.md) | o vinculo que da uso de uma conta ou cartao a outro ambiente, a oferta de cartao por e-mail, o mascaramento de categoria e as partes da fatura | ativo |
| [`conta.md`](02-dominio/conta.md) | tipos de conta, saldo, a separacao entre fluxo de caixa e patrimonio, e o ciclo de vida | rascunho |
| [`evento.md`](02-dominio/evento.md) | o registro do que aconteceu num dia — o que o sistema fez sozinho e o que a pessoa fez | ativo |
| [`fatura-cartao.md`](02-dominio/fatura-cartao.md) | ciclo e datas da fatura, estados, a que fatura um lancamento pertence, fechamento e abertura | ativo |
| [`fatura-pagamento.md`](02-dominio/fatura-pagamento.md) | como a fatura e paga, a rolagem do que venceu sem ser pago e a correcao de fatura ja paga | ativo |
| [`importacao-conciliacao.md`](02-dominio/importacao-conciliacao.md) | como fontes externas viram lancamentos sem duplicar | rascunho |
| [`lancamento.md`](02-dominio/lancamento.md) | campos, as duas datas, situacao, transferencia, correcao versus estorno e invariantes do lancamento | rascunho |
| [`meio-de-pagamento.md`](02-dominio/meio-de-pagamento.md) | tipos de meio, a regra da dataEfeito, os cartoes de um contrato e o limite | rascunho |
| [`orcamento.md`](02-dominio/orcamento.md) | limites por categoria/periodo e calculo de consumo | stub |
| [`recorrencia.md`](02-dominio/recorrencia.md) | as duas series de lancamentos: como nascem, como sao editadas e como sao canceladas | rascunho |
| [`regras-categorizacao.md`](02-dominio/regras-categorizacao.md) | como um lancamento recebe categoria automaticamente | stub |
| [`usuario.md`](02-dominio/usuario.md) | o usuario como assunto: identidade de login, nome, avatar, o chat do Telegram e a troca de senha | ativo |

## Dados — schema e persistencia

| Documento | Dono do fato | Status |
|---|---|---|
| [`catalogo-tabelas-da-importacao.md`](03-dados/catalogo-tabelas-da-importacao.md) | definicao coluna a coluna do documento importado e das linhas dele, de origem_de_importacao, dos rascunhos e da linha de extrato, com constraints, indices e politicas | ativo |
| [`catalogo-tabelas-do-ambiente.md`](03-dados/catalogo-tabelas-do-ambiente.md) | definicao coluna a coluna das tabelas com ambiente_id, com constraints, indices e politicas | ativo |
| [`catalogo-tabelas-do-cartao.md`](03-dados/catalogo-tabelas-do-cartao.md) | definicao coluna a coluna de fatura, parcelamento e recorrencia, com constraints, indices e politicas | ativo |
| [`catalogo-tabelas.md`](03-dados/catalogo-tabelas.md) | indice das tabelas e definicao coluna a coluna das familias do usuario e de ligacao | ativo |
| [`migrations.md`](03-dados/migrations.md) | ferramenta, numeracao e nomes, o que nunca muda depois de aplicado, e como fazer mudanca destrutiva | ativo |
| [`modelo-de-dados.md`](03-dados/modelo-de-dados.md) | entidades, relacionamentos, estrategia de chaves, como valor e data sao guardados, e o padrao de RLS | ativo |

## API — contratos expostos

| Documento | Dono do fato | Status |
|---|---|---|
| [`convencoes.md`](04-api/convencoes.md) | forma da URL, versionamento, nomes, formatos no JSON, paginacao e compatibilidade | ativo |
| [`endpoints-ambientes.md`](04-api/endpoints-ambientes.md) | a lista de ambientes do usuario, criar e renomear ambiente, convite, pessoas com acesso, e a regra do {ambienteId} nas outras rotas | ativo |
| [`endpoints-categorias.md`](04-api/endpoints-categorias.md) | contrato dos endpoints de categoria e regras de categorizacao | ativo |
| [`endpoints-compartilhamentos.md`](04-api/endpoints-compartilhamentos.md) | contrato dos endpoints que compartilham e revogam o uso de uma conta ou de um cartao com outro ambiente, e da oferta de cartao por e-mail | ativo |
| [`endpoints-contas.md`](04-api/endpoints-contas.md) | contrato dos endpoints de conta e saldo | ativo |
| [`endpoints-eventos.md`](04-api/endpoints-eventos.md) | contrato do Diario — os eventos de um dia de um ambiente | ativo |
| [`endpoints-faturas.md`](04-api/endpoints-faturas.md) | contrato dos endpoints de fatura de cartao | ativo |
| [`endpoints-importacoes-documentos.md`](04-api/endpoints-importacoes-documentos.md) | contrato da lista de documentos importados, de reabrir uma leitura, de ignorar linha e de remover da lista | ativo |
| [`endpoints-importacoes-extrato.md`](04-api/endpoints-importacoes-extrato.md) | contrato dos endpoints de leitura, rascunho e efetivacao do extrato de conta em OFX | ativo |
| [`endpoints-importacoes.md`](04-api/endpoints-importacoes.md) | contrato dos endpoints de leitura de documento e de lancamento dos itens lidos | ativo |
| [`endpoints-lancamentos.md`](04-api/endpoints-lancamentos.md) | contrato dos endpoints de lancamento, extrato, transferencia e estorno | ativo |
| [`endpoints-meios-pagamento.md`](04-api/endpoints-meios-pagamento.md) | contrato dos endpoints de meio de pagamento | ativo |
| [`endpoints-relatorios.md`](04-api/endpoints-relatorios.md) | contrato dos endpoints de agregacao e relatorio | ativo |
| [`endpoints-series.md`](04-api/endpoints-series.md) | contrato dos endpoints de parcelamento, de recorrencia e da lista de series | ativo |
| [`endpoints-usuario.md`](04-api/endpoints-usuario.md) | cadastro, login, logout e o proprio perfil — rota, payload e erros | ativo |
| [`erros.md`](04-api/erros.md) | o corpo de resposta de erro, o catalogo de codigos e a regra do que o erro nao conta | ativo |

## Integracoes — bordas com o mundo externo

| Documento | Dono do fato | Status |
|---|---|---|
| [`boleto-condominio.md`](05-integracoes/boleto-condominio.md) | como o PDF do boleto de condominio entra, como e lido sem ser guardado e o mapeamento das linhas para item importado | rascunho |
| [`captura-notificacao.md`](05-integracoes/captura-notificacao.md) | o caminho da notificacao do banco ate virar lancamento pendente | stub |
| [`holerite.md`](05-integracoes/holerite.md) | como o PDF do holerite entra, como e lido sem ser guardado e o mapeamento das linhas para item importado | rascunho |
| [`ofx-conta.md`](05-integracoes/ofx-conta.md) | como o OFX de extrato de conta entra, os perfis de extrato, a limpeza da descricao, o meio deduzido, o rendimento, o saldo inicial calculado e a chave de cada linha | ativo |
| [`ofx.md`](05-integracoes/ofx.md) | como o OFX de fatura de cartao entra, o leitor generico, os perfis por banco, a conferencia, a identidade de cada linha e o mapeamento para item importado | ativo |
| [`open-finance.md`](05-integracoes/open-finance.md) | avaliacao e eventual uso do Open Finance Brasil | stub |
| [`telegram-bot.md`](05-integracoes/telegram-bot.md) | comandos, fluxo de conversa e integracao tecnica com a API do Telegram | stub |
| [`vault-segredos.md`](05-integracoes/vault-segredos.md) | onde e como segredos sao guardados e lidos | stub |
| [`visao-geral.md`](05-integracoes/visao-geral.md) | lista de integracoes externas, status e o contrato comum (porta) que todas implementam | stub |
| [`voz-whisper.md`](05-integracoes/voz-whisper.md) | transcricao local de audio para lancamento | stub |

## Interface — o que o usuario ve

| Documento | Dono do fato | Status |
|---|---|---|
| [`bot-conversas.md`](06-interface/bot-conversas.md) | roteiro das conversas: texto exato, opcoes e caminhos alternativos | stub |
| [`dashboard.md`](06-interface/dashboard.md) | o que a Home mostra, em que ordem e por que — o cockpit de decidir | ativo |
| [`direcao-visual.md`](06-interface/direcao-visual.md) | a linguagem visual do Cyberbank: paleta, tipografia, forma e o limite do efeito | rascunho |
| [`extrato.md`](06-interface/extrato.md) | a lista de movimento, a linha resumida e o modal que abre um lancamento inteiro | ativo |
| [`fatura.md`](06-interface/fatura.md) | a tela do ciclo do cartao: os tres numeros de cada fatura, a janela que importa e as acoes de pagar, fechar e abrir | ativo |
| [`importacao-extrato.md`](06-interface/importacao-extrato.md) | a tela do extrato de conta em OFX: os grupos do grid, as barras, o aviso de abertura e o rodape de saldos | ativo |
| [`importacao.md`](06-interface/importacao.md) | a tela de importar arquivo: as abas, o envio, os quadrados, a página do documento e o grid em que se escolhe o que vira lançamento | ativo |
| [`navegacao.md`](06-interface/navegacao.md) | estrutura de navegacao, onde o ambiente vive na tela e como se lanca | rascunho |
| [`painel.md`](06-interface/painel.md) | o que o Painel mostra, em que ordem e por que — o mapa inteiro, para decidir com historico | ativo |
| [`perfil.md`](06-interface/perfil.md) | a tela do proprio usuario: onde se entra, as secoes, o seletor de avatar, os convites, as ofertas de cartao e as pessoas de cada ambiente | ativo |
| [`reserva.md`](06-interface/reserva.md) | a tela do patrimonio: as aplicacoes, a idade do valor informado e a distincao entre fluxo de caixa e patrimonio | ativo |
| [`series.md`](06-interface/series.md) | a tela das duas series e o lugar onde se diz, ao lancar no credito, que a cobranca e recorrente e nao parcelada | ativo |

## Operacao — build, deploy e incidentes

| Documento | Dono do fato | Status |
|---|---|---|
| [`backup-restore.md`](07-operacao/backup-restore.md) | o que e salvo, com que frequencia e como restaurar | stub |
| [`build-e-run.md`](07-operacao/build-e-run.md) | pre-requisitos, comandos exatos, como subir o banco local e as variaveis de ambiente | ativo |
| [`deploy.md`](07-operacao/deploy.md) | como uma versao chega em producao, os parametros do Argon2id calibrados por host, e o HTTPS na pratica | rascunho |
| [`passagem-para-homeserver.md`](07-operacao/passagem-para-homeserver.md) | a troca da maquina de desenvolvimento e do Pi antigo pelos hosts homeserverdev e homeserverprod, o que ja foi feito e o roteiro do que falta | ativo |
| [`runbook.md`](07-operacao/runbook.md) | sintomas conhecidos e o procedimento de resposta | ativo |
| [`testes.md`](07-operacao/testes.md) | as quatro suites, o que e obrigatorio testar, e como rodar cada uma | ativo |

## Fluxos — roteiros de tarefa (entre por aqui)

| Documento | Dono do fato | Status |
|---|---|---|
| [`correcao-de-bug.md`](08-fluxos/correcao-de-bug.md) | roteiro de diagnóstico e correção de defeito | ativo |
| [`nova-integracao-externa.md`](08-fluxos/nova-integracao-externa.md) | roteiro de implementação de integração com sistema externo | ativo |
| [`nova-migration.md`](08-fluxos/nova-migration.md) | roteiro de alteração de banco de dados | ativo |
| [`nova-regra-de-dominio.md`](08-fluxos/nova-regra-de-dominio.md) | roteiro de alteração de regra ou invariante de domínio | ativo |
| [`novo-caso-de-uso.md`](08-fluxos/novo-caso-de-uso.md) | roteiro de escrever uma funcionalidade nova ponta a ponta | ativo |
| [`novo-endpoint.md`](08-fluxos/novo-endpoint.md) | roteiro de criação/alteração de endpoint REST | ativo |
| [`novo-meio-de-pagamento.md`](08-fluxos/novo-meio-de-pagamento.md) | roteiro de implementação de um novo meio de pagamento | ativo |

---

**108 documentos · 12 ainda em stub.**
Stub = conteudo inexistente: pergunte, nao deduza.
