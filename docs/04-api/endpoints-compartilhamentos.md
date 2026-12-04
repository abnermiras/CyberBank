---
id: 04-api/endpoints-compartilhamentos
titulo: Endpoints de compartilhamento
dono: contrato dos endpoints que compartilham e revogam o uso de uma conta ou de um cartao com outro ambiente, e da oferta de cartao por e-mail
ler-junto: [02-dominio/compartilhamento, 04-api/convencoes]
status: ativo
---

# Endpoints de compartilhamento

Três famílias, e a regra das três é de `docs/02-dominio/compartilhamento.md`:

| Família | Caminho | `{ambienteId}` |
|---|---|---|
| Conta | `/api/v1/ambientes/{ambienteId}/contas/{contaId}/compartilhamentos` | O **de origem**; no `DELETE`, também o de destino |
| Cartão | `/api/v1/ambientes/{ambienteId}/meios-de-pagamento/{meioId}/compartilhamentos` e `.../ofertas` | Idem |
| Oferta recebida | `/api/v1/ofertas-de-cartao` | **Nenhum**: é do usuário, como o convite. O ambiente que recebe vai no corpo do aceite |

Como o que foi compartilhado aparece no **destino** — `compartilhadaDe` na lista de contas, o
extrato completo por `contaId`, a fatura do cartão emprestado — está em
`docs/04-api/endpoints-contas.md`, `docs/04-api/endpoints-lancamentos.md` e
`docs/04-api/endpoints-faturas.md`.

## Conta e cartão: compartilhar, listar, revogar

Sub-recurso do objeto, sem verbo no caminho (`docs/04-api/convencoes.md`). Só o **dono** do
ambiente de origem cria, e o objeto tem de ser **dele**. Revogar é do dono de **qualquer uma das
duas pontas**.

| Método e caminho | O que faz |
|---|---|
| `GET .../compartilhamentos` | Com quem o objeto está dividido: `{ "itens": [ { "ambienteDestinoId", "ambienteDestinoNome", "recebidoPor"?, "criadoEm" } ] }`. `recebidoPor` é o nome de quem **aceitou** uma oferta — ausente no compartilhamento direto |
| `POST .../compartilhamentos` | Corpo `{ "ambienteDestinoId": 9 }`. `201`, com o mesmo formato de um item. Destino é um ambiente em que **quem compartilha** é dono ou editor |
| `DELETE .../compartilhamentos/{ambienteDestinoId}` | `204`. **Revogar não apaga, move nem recategoriza lançamento nenhum**. Com `{ambienteId}` igual ao `{ambienteDestinoId}`, é o destino **devolvendo**: `DELETE /ambientes/9/meios-de-pagamento/12/compartilhamentos/9` |

| Erro | Quando |
|---|---|
| `SEM_PERMISSAO` (403) | O papel no ambiente do caminho não é `DONO` — na origem para criar ou revogar, no destino para devolver |
| `NAO_ENCONTRADO` (404) | Objeto inexistente, **de outro ambiente ou emprestado** (quem recebeu não repassa), ou vínculo inexistente ao revogar |
| `CONTA_CARTAO_NAO_SE_COMPARTILHA` (409) | Conta `CARTAO` pelo caminho da conta. O cartão vai pelo caminho do meio |
| `SO_CARTAO_SE_COMPARTILHA` (409) | Meio que não é `CREDITO` pelo caminho do meio |
| `COMPARTILHAMENTO_JA_EXISTE` (409) | Já há vínculo daquele objeto para aquele destino |
| `AMBIENTE_DESTINO_INVALIDO` (422) | O destino é o próprio ambiente de origem, ou é um ambiente em que o usuário **não altera o dado** — sem acesso, ou com somente leitura |
| `VALIDACAO` (422) | `ambienteDestinoId` ausente |

**Criar e revogar gravam evento** no ambiente **do caminho** — o de quem agiu (`VINCULO_CRIADO`,
`VINCULO_REVOGADO`), com a conta ou o meio como alvo. A devolução leva `devolvida` e `origem` em
`dados`.

## Cartão: oferecer a outra pessoa

| Método e caminho | O que faz |
|---|---|
| `POST .../meios-de-pagamento/{meioId}/ofertas` | Corpo `{ "email": "bia@exemplo.com" }`. `201` com `{ "id", "email", "criadaEm" }`. **A resposta é a mesma com ou sem cadastro daquele e-mail**: oferecer não serve para descobrir quem usa o sistema |
| `GET .../meios-de-pagamento/{meioId}/ofertas` | As **pendentes** daquele cartão, para o dono da origem |
| `DELETE .../meios-de-pagamento/{meioId}/ofertas/{ofertaId}` | O dono cancela uma pendente. `204` |

| Erro | Quando |
|---|---|
| `SEM_PERMISSAO` (403) | Quem oferece, lista ou cancela não é `DONO` da origem |
| `NAO_ENCONTRADO` (404) | Cartão inexistente, de outro ambiente ou emprestado; oferta de outro cartão |
| `SO_CARTAO_SE_COMPARTILHA` (409) | O meio não é `CREDITO` |
| `OFERTA_JA_PENDENTE` (409) | Aquele cartão já espera resposta daquele e-mail |
| `OFERTA_NAO_PENDENTE` (409) | Cancelar o que já foi respondido |
| `OFERTA_PARA_SI_MESMO` (422) | O e-mail é o de quem oferece |
| `VALIDACAO` (422) | E-mail ausente ou malformado |

**Oferecer e cancelar não gravam evento**, como convidar e cancelar convite: o que entra no Diário
é o vínculo, quando ele nasce.

## Oferta recebida: listar, aceitar, recusar

| Método e caminho | O que faz |
|---|---|
| `GET /api/v1/ofertas-de-cartao` | As pendentes para o e-mail do usuário: `{ "itens": [ { "id", "cartao", "ambienteOrigemId", "ambienteOrigemNome", "oferecidaPor", "criadaEm" } ] }`. `cartao` é o nome do cartão **como estava na hora da oferta** |
| `POST /api/v1/ofertas-de-cartao/{id}/aceite` | Corpo `{ "ambienteDestinoId": 30 }` — **o ambiente que quem recebe escolheu**. `200` com o vínculo criado, no formato de um item de `GET .../compartilhamentos`. Grava `VINCULO_CRIADO` no ambiente escolhido, com `aceito`, `cartao` e `origem` em `dados` |
| `POST /api/v1/ofertas-de-cartao/{id}/recusa` | `204` |

| Erro | Quando |
|---|---|
| `NAO_ENCONTRADO` (404) | A oferta não existe, ou é para **outro** e-mail — os dois respondem igual |
| `OFERTA_NAO_PENDENTE` (409) | Já respondida ou cancelada |
| `AMBIENTE_DESTINO_INVALIDO` (422) | O ambiente escolhido não é um em que quem aceita é dono ou editor, ou é o próprio ambiente de origem |
| `COMPARTILHAMENTO_JA_EXISTE` (409) | O ambiente escolhido já recebeu aquele cartão |
| `VALIDACAO` (422) | `ambienteDestinoId` ausente |
