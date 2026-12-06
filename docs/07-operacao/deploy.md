---
id: 07-operacao/deploy
titulo: Deploy
dono: como uma versao chega em producao, os parametros do Argon2id calibrados por host, e o HTTPS na pratica
ler-junto: [01-arquitetura/ambientes-de-execucao, 07-operacao/runbook, 01-arquitetura/seguranca]
status: rascunho
---

# Deploy

> **PARCIAL** — só a calibração do Argon2id e o HTTPS estão escritos. O passo a passo do
> deploy, o rollback e o checklist de promoção continuam sem conteúdo: **pergunte, não deduza**.

## Perguntas que este documento ainda precisa responder

- [ ] Passo a passo do deploy e o script responsavel
- [ ] Como e feito o rollback
- [ ] O que precisa acontecer antes de promover (checklist)
- [ ] Como as migrations sao aplicadas no deploy
- [ ] Em produção a aplicação roda em contêiner: como ela fica alcançável pelo nginx sem
      escutar na rede (o `127.0.0.1` fixo do `application.yml` é o desenho de desenvolvimento)

## Argon2id: os parâmetros por host

*Por que Argon2id e não bcrypt está em `docs/01-arquitetura/seguranca.md`; os nomes das
variáveis de ambiente, em `docs/07-operacao/build-e-run.md`. Aqui vivem **os números**.*

**O alvo é ~250 ms por hash, e o ajuste é na memória antes das iterações.** 250 ms é o teto
do que não se percebe num login e o piso do que dói em quem tenta força bruta. Subir memória
é o que encarece GPU; subir iteração encarece o servidor na mesma proporção que o atacante.
Por isso a ordem: escolha a maior memória que o host aguenta, e só então ajuste a iteração
até bater o alvo.

| Host | `ARGON2_MEMORIA` (KB) | `ARGON2_ITERACOES` | `ARGON2_PARALELISMO` | Medido |
|---|---|---|---|---|
| Desenvolvimento (`homeserverdev`: VM Hyper-V, Ryzen 5 3500X, 4 núcleos, 4 GB fixos) | 65536 | 3 | 1 | 148–169 ms · 06/12/2026 |
| Produção (Raspberry Pi) | — | — | — | **não medido** |

**O número novo alcança quem já tem conta pelo login, um a um.** O hash guarda os próprios
`m`, `t` e `p`; quem entra com hash abaixo do parâmetro atual tem a senha regravada ali mesmo
(`docs/01-arquitetura/seguranca.md`). Recalibrar, portanto, não é só editar a variável: a base
converge no ritmo em que as pessoas entram, e quem não voltar fica no número antigo.

A linha de desenvolvimento é `t=3` porque é o que os hashes existentes já traziam quando a
regravação passou a existir. O intervalo é a mediana de duas rodadas de cinco. No mesmo host,
`t=4` mediu 180–207 ms, `t=5` 228–256 ms e `m=131072, t=2` 233–250 ms: qualquer um deles está
mais perto do alvo e é uma troca defensável — só não é de graça, e a tabela é o lugar onde ela
se registra.

**A linha do Pi está vazia porque ninguém mediu ainda, e número copiado da linha de cima é
exatamente o erro que esta tabela existe para impedir.** Medir é passo de instalação, antes
do primeiro usuário: o hash dos que já existem carrega os parâmetros antigos e só é
reescrito no login seguinte.

**`ARGON2_PARALELISMO` é 1, e não o número de núcleos.** A paralelização é por hash: com `p`
alto, um login sozinho ocupa `p` núcleos e o host atende menos logins simultâneos pelo mesmo
custo de resistência. O paralelismo útil aqui vem de atender vários logins ao mesmo tempo,
não de acelerar um.

**A memória é por hash em voo, não por processo.** `ARGON2_MEMORIA` × logins simultâneos é
o que o host precisa ter sobrando — e o login que falha custa igual ao que acerta, porque o
sistema confere contra um hash de mentira quando o usuário não existe
(`docs/01-arquitetura/seguranca.md`). No Pi é esse produto que limita a memória, não o que a
máquina tem livre em repouso.

### Como medir

Contra o `Argon2PasswordEncoder` com os mesmos tamanhos de sal e hash do
`SenhasArgon2` — parâmetro medido com outro encoder não vale:

```java
var e = new Argon2PasswordEncoder(16, 32, paralelismo, memoria, iteracoes);
e.encode("aquecimento");
long ini = System.nanoTime();
e.encode("senha-de-calibracao-123");
long ms = (System.nanoTime() - ini) / 1_000_000;
```

Descarte a primeira execução (JIT), tome a **mediana de cinco**, e meça no host de destino
com a aplicação parada. O classpath sai de `./mvnw dependency:build-classpath`.

**Recalibre quando o host mudar** — troca de Pi, mudança de memória, atualização de JDK. O
parâmetro que protegia num host é decoração em outro.

## HTTPS na prática

*Por que um proxy, e por que Let's Encrypt por DNS-01 sem porta aberta: `ADR-0018`. Aqui vive
o **como**.*

| Peça | O que faz |
|---|---|
| `nginx` (`compose.yml`) | Escuta na 80 e na 443 do host. A 80 só redireciona para HTTPS; a 443 repassa para `127.0.0.1:8080`. Pedido por IP ou por nome desconhecido é recusado |
| `certbot` (`compose.yml`) | Tenta renovar a cada 12 h; o certbot só renova quando faltam menos de 30 dias |
| Certificado | Wildcard `*.piratanet.com.br` e `piratanet.com.br`, no volume `certificados` |
| Nome | `cyberbank-dev.piratanet.com.br` e, em produção, `cyberbank.piratanet.com.br` |
| DNS | Só no roteador (EdgeRouter X), que também atende a VPN. O DNS público não tem esses nomes |

O nginx relê o certificado a cada 6 h (`docker/nginx/recarregar-certificado.sh`), então o
certificado renovado entra em uso sozinho, sem reiniciar nada.

### Instalar num host novo

1. **Nome no roteador**, apontando para o IP do host. No EdgeOS, por ssh:
   `configure` → `set service dns forwarding options address=/<nome>/<ip>` → `commit` →
   `save` → `exit`. Confira de outro aparelho da rede com `nslookup <nome>`.
2. **Token da Cloudflare**, em *My Profile → API Tokens → Create Token*, modelo *Edit zone
   DNS*: `Zone · DNS · Edit` só na zona `piratanet.com.br`, sem filtro de IP (o IP externo
   muda) e sem validade. É **um token por propósito**: o do DDNS é outro.
3. **`.env`:** `CLOUDFLARE_API_TOKEN`, `CYBERBANK_HOST`, `DOMINIO_DO_CERTIFICADO`, e o
   `CYBERBANK_URL_BASE` com `https://` e o nome.
4. `docker compose run --rm certbot testar` — emissão simulada no ambiente de teste do Let's
   Encrypt. Erro de token ou de DNS aparece aqui sem gastar o limite de emissões de produção.
5. `docker compose run --rm certbot emitir` — o certificado de verdade.
6. `docker compose up -d` — **só depois do passo 5**: sem certificado no volume o nginx não
   sobe.

O token **não fica no volume**: a configuração de renovação guarda só o caminho
`/run/segredos/cloudflare.ini`, que o contêiner recria em memória a cada subida a partir da
variável.

### Conferir

`curl -sv -o /dev/null https://<nome>/login.html 2>&1 | grep -E 'expire date|verify'` mostra o
vencimento e se a cadeia é aceita. O resultado da última tentativa de renovação está em
`docker logs cyberbank-certbot`.

## Fronteiras com outros docs

| Pergunta | Doc dono |
|---|---|
| Por que Argon2id, e o que mais protege a senha | `01-arquitetura/seguranca` |
| Os nomes das variáveis e como carregá-las | `07-operacao/build-e-run` |
| Quais ambientes existem e o que muda entre eles | `01-arquitetura/ambientes-de-execucao` |
| Por que proxy reverso e Let's Encrypt por DNS-01 | `ADR-0018` |
| O que fazer quando quebra em produção | `07-operacao/runbook` |
