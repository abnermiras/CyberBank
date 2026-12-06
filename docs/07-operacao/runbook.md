---
id: 07-operacao/runbook
titulo: Runbook de incidentes
dono: sintomas conhecidos e o procedimento de resposta
ler-junto: [01-arquitetura/observabilidade, 07-operacao/backup-restore]
status: ativo
---

# Runbook de incidentes

> **PARCIAL** — só os sintomas abaixo estão escritos. O que não está aqui não tem
> procedimento: **pergunte, não deduza**.

## Perguntas que este documento precisa responder

- [x] Um bloco por sintoma: como identificar, como diagnosticar, como corrigir
- [ ] Como reprocessar capturas perdidas
- [ ] Como parar a ingestao sem derrubar o resto
- [ ] Contatos/alertas e o que o bot de monitoramento envia

## Conteudo

### O login aceita, e a tela volta para o login

**Como identificar:** cadastro e login não dão erro, mas o terminal não abre, ou a tela diz
que e-mail ou senha estão errados mesmo com a senha certa.

**Diagnóstico:** o endereço na barra do navegador. Se é `http://`, o cookie de sessão
(`Secure`) é descartado pelo navegador e a requisição seguinte chega sem sessão. Se é
`https://` e mesmo assim falha, teste a senha direto na API:
`curl -i -X POST https://<nome>/api/v1/sessoes -H 'Content-Type: application/json' -d '{"email":"...","senha":"..."}'`
— `204` com `Set-Cookie` é login certo; `401` é senha que não confere com a cadastrada.

**Correção:** entre por `https://<nome>`. A aplicação não responde mais pela rede em
`http://<ip>:8080` (`ADR-0018`); se responder, alguém tirou o `server.address` do
`application.yml`.

### O certificado venceu, ou vai vencer

**Como identificar:** o navegador recusa o site com aviso de certificado; ou, antes disso,
`docker logs cyberbank-certbot` mostra `RENOVACAO FALHOU`. O certificado dura 90 dias e a
renovação começa com 30 de antecedência: uma falha isolada não vence nada, uma semana delas é
o alerta.

**Diagnóstico:** `docker compose run --rm certbot testar`. Erro de autenticação na Cloudflare
é o token (revogado, ou trocado sem atualizar o `.env`); erro de DNS ou de rede é a saída do
host para a internet.

**Correção:** token novo, criado como em *Instalar num host novo*
(`docs/07-operacao/deploy.md`), no `.env`; depois `docker compose up -d certbot` para o
contêiner recriar a credencial, e `docker compose run --rm certbot emitir` se o certificado já
venceu. O nginx pega o novo em até 6 h, ou na hora com
`docker exec cyberbank-nginx nginx -s reload`.
