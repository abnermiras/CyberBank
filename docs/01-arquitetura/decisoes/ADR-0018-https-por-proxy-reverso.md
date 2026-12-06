---
id: 01-arquitetura/decisoes/ADR-0018-https-por-proxy-reverso
titulo: "ADR-0018: o HTTPS termina num nginx na frente da aplicação, com certificado Let's Encrypt por DNS-01"
dono: por que um proxy reverso e nao TLS na aplicacao, e por que o certificado sai do Let's Encrypt sem abrir porta
ler-junto: [01-arquitetura/seguranca, 01-arquitetura/ambientes-de-execucao, 07-operacao/deploy]
status: ativo
---

# ADR-0018: o HTTPS termina num nginx na frente da aplicação, com certificado Let's Encrypt por DNS-01

- **Status:** aceita
- **Data:** 2026-12-06
- **Afeta:** `compose.yml`, `application.yml`, `01-arquitetura/seguranca`,
  `01-arquitetura/ambientes-de-execucao`, `07-operacao/deploy`

## Contexto

O cookie de sessão é `Secure` (`seguranca`), e o navegador o descarta em `http://` fora de
`localhost`: com a aplicação servida em HTTP na rede local, o login dá certo e a sessão some
na requisição seguinte. HTTPS em todos os ambientes já era regra, mas ninguém tinha decidido
como. A restrição da casa: **nenhuma conexão de fora entra** — não há porta aberta no modem
nem no roteador. Saída para a internet é aceita, e a casa já sai para a Cloudflare, que é
onde está o DNS do domínio `piratanet.com.br`.

## Decisão

**Um nginx em contêiner termina o HTTPS e repassa para a aplicação.** Ele é o único processo
que escuta na rede; a aplicação só é alcançável por ele, e o Postgres continua sem ser
publicado. O nginx só repassa: o front continua servido pelo Spring (`ADR-0012`).

**O certificado é Let's Encrypt, wildcard `*.piratanet.com.br`, validado por DNS-01.** Um
contêiner de certbot com o plugin da Cloudflare prova a posse do domínio criando um registro
TXT pela API da Cloudflare, emite e renova. Nenhuma conexão entra: o host só sai para a
Cloudflare e para o Let's Encrypt, na emissão e na renovação.

**O nome resolve só dentro de casa, no DNS local do roteador.** O DNS público não carrega
registro para os hosts internos.

O desenho é o mesmo no `homeserverdev` e no `homeserverprod`: a imagem do nginx e a do certbot
existem em ARM64, e o que muda entre os dois é valor de variável (`ambientes-de-execucao`).

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **TLS dentro do Spring (`server.ssl.*`)** | Cada serviço do host cuidaria do próprio certificado, e a aplicação continuaria escutando direto na rede. O proxy concentra o TLS de tudo o que o host vier a servir |
| **Caddy no lugar do nginx** | Renova sozinho, mas o DNS-01 da Cloudflare exige uma imagem montada com módulo extra; o nginx é a peça mais conhecida e com mais material para quem mantém sozinho |
| **Validação HTTP-01** | Exige que o Let's Encrypt alcance o host pela internet, ou seja, porta aberta |
| **CA local (`mkcert`)** | Zero saída, mas a CA precisa ser instalada em cada aparelho, e o celular pela VPN é um deles. Com saída aceita, não compensa |
| **Registro do host interno no DNS público da Cloudflare** | Publica o IP interno, e roteador com proteção contra *DNS rebinding* descarta a resposta. O roteador da casa aceita nomes locais |
| **Continuar em HTTP na rede local** | Quebra o cookie `Secure`, e "dentro de casa" não é fronteira de segurança (`seguranca`) |

## Consequências

- **Ganhamos:** HTTPS válido em qualquer aparelho da casa e pela VPN, sem instalar CA nem abrir
  porta; um ponto só para o TLS de todo serviço do host; e a aplicação fora da rede.
- **Perdemos:** dois contêineres a mais para manter, e um segredo novo — o token da Cloudflare,
  restrito a editar DNS da zona `piratanet.com.br` e separado do token do DDNS. O certbot lê o
  token de arquivo: ele é gerado a partir da variável de ambiente, fora do repositório, legível
  só pelo dono. A chave privada do certificado vive num volume, também fora do repositório.
  Se a renovação parar, o certificado vence em 90 dias e o login para junto.
- **Passa a ser proibido:** publicar a porta da aplicação ou do Postgres na rede; servir a
  aplicação por HTTP fora de `localhost`; versionar token, certificado ou chave privada.
- **Revisitar se:** o sistema precisar ser alcançado de fora de casa sem VPN; o host passar a
  servir algo que o nginx não atenda; ou a Cloudflare deixar de ser o DNS do domínio.
