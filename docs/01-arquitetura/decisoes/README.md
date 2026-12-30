---
id: 01-arquitetura/decisoes/README
titulo: Registro de decisões arquiteturais
dono: índice das ADRs e regra de quando escrever uma
ler-junto: []
status: ativo
---

# Registro de decisões (ADR)

Uma ADR responde **"por que assim e não de outro jeito"**. É o doc que evita a pergunta
mais cara de todas: reabrir uma decisão já tomada porque ninguém lembra do motivo.

## Quando escrever uma ADR

Escreva quando: entra dependência ou tecnologia nova · muda a estrutura de módulos ·
troca-se um padrão já estabelecido · escolhe-se entre duas opções defensáveis ·
aceita-se um trade-off que vai incomodar depois.

**Não** escreva para: escolha óbvia sem alternativa real, detalhe de implementação,
nome de variável, ou coisa que cabe no doc do módulo.

## Regras

- Numeração sequencial, **nunca reaproveitada**. Arquivo: `ADR-NNNN-titulo-curto.md`.
- Uma página. Se passou disso, a decisão não está madura.
- ADR **não se edita** depois de aceita. Mudou de ideia? Escreva uma nova com
  `Substitui: ADR-NNNN` e marque a antiga como `Substituída por: ADR-MMMM`.
- Registre a alternativa **descartada** e o motivo. É a parte que mais vale depois.

## Índice

| # | Decisão | Status | Data |
|---|---|---|---|
| 0000 | Template | — | — |
| 0001 | [Manter o nome "ambiente financeiro"](ADR-0001-nome-ambiente-financeiro.md) | aceita | 2026-08-27 |
| 0002 | [Isolamento por ambiente em duas camadas](ADR-0002-isolamento-por-ambiente.md) | aceita | 2026-08-27 |
| 0003 | [O contrato de cartão de crédito é uma conta](ADR-0003-cartao-de-credito-e-conta.md) | aceita | 2026-08-28 |
| 0004 | [Conta e cartão podem ser compartilhados entre ambientes](ADR-0004-compartilhamento-entre-ambientes.md) | aceita | 2026-08-28 |
| 0005 | [O que vence sem ser pago rola para a fatura seguinte](ADR-0005-rolagem-entre-faturas.md) | aceita · substitui uma consequência da 0003 | 2026-08-28 |
| 0006 | [`PROVISIONADO`, a situação entre o fato e a liquidação](ADR-0006-situacao-provisionado.md) | aceita | 2026-08-28 |
| 0007 | [O sistema envia e-mail, e só para recuperar senha](ADR-0007-email-so-para-recuperar-senha.md) | aceita | 2026-09-01 |

| 0008 | [O roteador vale para o código, e o pacote espelha o doc](ADR-0008-roteador-vale-para-o-codigo.md) | aceita | 2026-09-07 |

| 0009 | [Sessão no servidor, não JWT](ADR-0009-sessao-no-servidor.md) | aceita | 2026-09-07 |

| 0010 | [A fronteira entre assuntos é imposta por teste, e domínio referencia domínio por id](ADR-0010-fronteira-imposta-por-teste.md) | aceita | 2026-09-07 |

| 0011 | [Teste de integração roda contra Postgres real](ADR-0011-teste-contra-postgres-real.md) | aceita | 2026-09-07 |

| 0012 | [O front é estático e o próprio Spring Boot o serve](ADR-0012-front-estatico-servido-pelo-spring.md) | aceita | 2026-09-15 |

| 0013 | [A rotina diária enxerga os ambientes por função `SECURITY DEFINER`](ADR-0013-rotina-enxerga-ambientes-por-funcao.md) | aceita · política do papel dono substituída pela 0015 · exceção estreita na 0016 | 2026-09-17 |

| 0014 | [O usuário é um assunto próprio, e sai de dentro de `ambiente`](ADR-0014-usuario-e-um-assunto.md) | aceita | 2026-09-17 |

| 0015 | [Quem tem acesso a um ambiente se lê e se remove por função `SECURITY DEFINER`](ADR-0015-gestao-de-acesso-por-funcao.md) | aceita · substitui a política estreita da 0013 | 2026-10-03 |

| 0016 | [O agregado do contrato de cartão atravessa por função, a linha não](ADR-0016-agregado-do-contrato-atravessa-por-funcao.md) | aceita · exceção estreita na 0013 | 2026-10-04 |

| 0017 | [O texto do PDF se extrai com Apache PDFBox, só em memória](ADR-0017-pdfbox-para-ler-pdf.md) | aceita | 2026-12-04 |

| 0018 | [O HTTPS termina num nginx na frente da aplicação, com certificado Let's Encrypt por DNS-01](ADR-0018-https-por-proxy-reverso.md) | aceita | 2026-12-06 |

| 0019 | [A importação da fatura escreve no passado do cartão](ADR-0019-importacao-escreve-no-passado-do-cartao.md) | aceita | 2026-12-07 |
| 0020 | [O pagamento da fatura importada é o que entrou, não o total do arquivo](ADR-0020-pagamento-da-importacao-e-o-que-entrou.md) | aceita · substitui parte da decisão 2 da 0019 | 2026-12-08 |
| 0021 | [A linha do extrato se vincula a lançamentos, e o arquivo redefine a abertura](ADR-0021-linha-do-extrato-se-vincula-e-o-arquivo-redefine-a-abertura.md) | aceita | 2026-12-13 |
| 0022 | [A importação guarda as linhas lidas, e nunca o arquivo](ADR-0022-a-importacao-guarda-as-linhas-lidas.md) | aceita | 2026-12-30 |

_(adicione uma linha por ADR)_
