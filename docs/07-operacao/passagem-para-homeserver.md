---
id: 07-operacao/passagem-para-homeserver
titulo: Passagem para os hosts homeserver
dono: a troca da maquina de desenvolvimento e do Pi antigo pelos hosts homeserverdev e homeserverprod, o que ja foi feito e o roteiro do que falta
ler-junto: [01-arquitetura/ambientes-de-execucao, 07-operacao/deploy, 07-operacao/build-e-run]
status: ativo
---

# Passagem para os hosts homeserver

Os dois ambientes (`docs/01-arquitetura/ambientes-de-execucao.md`) trocam de máquina, e a troca
é uma obra com começo e fim: **este doc existe enquanto ela durar.** Quando o `homeserverprod`
estiver servindo o Cyberbank, o que aqui for regra permanente já terá ido para o doc dono, e
este doc vira `obsoleto`.

| Host | Antes | Depois | Situação |
|---|---|---|---|
| Desenvolvimento | Windows com WSL | `homeserverdev` | **Pronto** desde 06/12/2026 |
| Produção | Pi do RaspyBank (`raspybank.lan`) | `homeserverprod`, o mesmo Raspberry Pi 4 formatado | **Não começou.** Começa quando o `homeserverdev` estiver estável |

**O `homeserverprod` é reinstalado do zero, montado como o `homeserverdev`.** Não é migração do
sistema que está no Pi: o cartão de memória é formatado, e o que estiver nele e não constar
deste roteiro se perde.

## O que já foi feito no homeserverdev

Cada item tem um doc dono. Este doc não repete o *como*, só diz que foi feito:

- [x] Argon2id calibrado no host (`docs/07-operacao/deploy.md`, *Argon2id: os parâmetros por host*)
- [x] HTTPS pelo nginx, com certificado wildcard por DNS-01 (`ADR-0018`; o *como* em
      `docs/07-operacao/deploy.md`, *HTTPS na prática*)
- [x] Nome `cyberbank-dev.piratanet.com.br` no DNS do roteador
- [x] O push para o GitHub sai deste host (`docs/01-arquitetura/ambientes-de-execucao.md`)
- [x] Maven trabalha com o `~/.m2` local, e `./mvnw -o` dispensa a rede

## O que roda hoje no Pi e não pode se perder

| O quê | Por que importa | O que fazer |
|---|---|---|
| **RaspyBank** em produção | É o sistema em uso até o fim da Fase 1 (`docs/00-produto/roadmap.md`) | Ver a pergunta aberta 1: formatar o Pi desliga o RaspyBank |
| **Atualizador do DDNS** na Cloudflare | Mantém o IP externo da casa no DNS, e é por ele que a OpenVPN do celular acha a casa | Anotar **antes** de formatar: qual registro ele atualiza, como roda e onde está o token. Reinstalar no `homeserverprod` com token próprio, separado do token do certbot |
| Entrada `raspybank.lan` no DNS do roteador | Aponta para `192.168.15.176` | Sai quando o RaspyBank sair. No EdgeOS: `delete service dns forwarding options address=/raspybank.lan/192.168.15.176` |

A OpenVPN **não roda no Pi**: ela é do próprio EdgeRouter, e formatar o Pi não a derruba. O
que a derruba é o DDNS parar de atualizar o IP.

## Roteiro do homeserverprod

1. **Antes de formatar:** resolver as perguntas abertas 1 e 2, e anotar o DDNS (tabela acima).
2. Instalar o sistema e o Docker, como no `homeserverdev`, em ARM64. Nome do host:
   `homeserverprod`.
3. Reinstalar o atualizador do DDNS e conferir que a OpenVPN do celular conecta.
4. Calibrar o Argon2id no Pi e preencher a linha dele (`docs/07-operacao/deploy.md`). Antes do
   primeiro usuário.
5. HTTPS: *Instalar num host novo* (`docs/07-operacao/deploy.md`), com o nome
   `cyberbank.piratanet.com.br` e um token da Cloudflare próprio deste host.
6. Resolver como a aplicação, em contêiner, fica alcançável pelo nginx sem escutar na rede
   (pendência registrada no `docs/07-operacao/deploy.md`).
7. No DNS do roteador: `cyberbank.piratanet.com.br` aponta para o IP do `homeserverprod`, e
   `raspybank.lan` sai.
8. Atualizar a linha de produção do `docs/01-arquitetura/ambientes-de-execucao.md` e marcar
   este doc como `obsoleto`.

## Perguntas em aberto

1. **Quando o RaspyBank sai do ar, e o que se guarda dele antes.** Formatar o Pi é desligá-lo.
   Os parcelamentos vivos são recadastrados no Cyberbank, mas para isso alguém precisa
   enxergar os dados — exportação ou backup do banco dele antes da formatação. Não decidido.
2. **Qual IP o `homeserverprod` recebe**, e se é fixo por reserva no roteador. O nome no DNS
   local depende disso.
3. **Backup do Cyberbank em produção** (`docs/07-operacao/backup-restore.md`, stub): precisa
   existir antes do primeiro dado real, e ninguém decidiu como.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Quais ambientes existem e o que muda entre eles | `01-arquitetura/ambientes-de-execucao` |
| Argon2id por host, HTTPS na prática, deploy | `07-operacao/deploy` |
| Comandos, `.env` e a ordem numa máquina limpa | `07-operacao/build-e-run` |
| Quando o RaspyBank é desligado | `00-produto/roadmap` |
| Por que proxy reverso e certificado por DNS-01 | `ADR-0018` |
