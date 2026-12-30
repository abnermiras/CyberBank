---
id: 01-arquitetura/decisoes/ADR-0022-a-importacao-guarda-as-linhas-lidas
titulo: "ADR-0022: a importação guarda as linhas lidas, e nunca o arquivo"
dono: por que o servidor passou a guardar as linhas de cada documento importado, e o que continua sem ser guardado
ler-junto: [02-dominio/importacao-conciliacao, 03-dados/catalogo-tabelas-da-importacao, 05-integracoes/boleto-condominio]
status: ativo
---

# ADR-0022: a importação guarda as linhas lidas, e nunca o arquivo

- **Status:** aceita
- **Data:** 2026-12-30
- **Afeta:** `02-dominio/importacao-conciliacao`, `03-dados/catalogo-tabelas-da-importacao`,
  `04-api/endpoints-importacoes-documentos`, `06-interface/importacao`

## Contexto

O servidor não guardava nada da leitura: nem arquivo, nem importação, nem item. Ao sair da tela, o
usuário não tinha como saber que documentos já importou nem o que ficou por resolver em cada um. A
única forma era enviar tudo de novo.

## Decisão

**1. O servidor guarda o documento e as linhas lidas dele**: descrição, data, valor e o que a tela
precisa para reabrir. O arquivo continua existindo só durante a requisição.

**2. Resolvida ou pendente é calculado, nunca gravado.** Sai da origem e do vínculo. Excluir o
lançamento devolve a linha a pendente sem código novo.

**3. Só o ignorar do boleto e do holerite é gravado na linha.** A fatura e o extrato já gravavam o
deles ao efetivar.

**4. Reenviar atualiza o mesmo documento**, e vale o último arquivo.

## O que não é guardado

O arquivo, o nome dele, o nosso número do boleto e o texto bruto do OFX. Do extrato fica a
descrição já limpa, sem CPF nem conta de terceiros.

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **Guardar o arquivo** | O boleto traz CPF e a senha do portal da administradora |
| **Guardar só as contagens** | O quadrado diria "1 pendente" sem poder mostrar qual |
| **Gravar o estado da linha** | Duas verdades: excluir o lançamento deixaria a linha "resolvida" |
| **Guardar no navegador** | Some ao trocar de aparelho |

## Consequências

- **Ganhamos:** ver o que já foi importado, reabrir sem reenviar, e o pagamento de fatura deixado
  para depois casa ao reabrir o extrato.
- **Perdemos:** o banco passa a ter o texto das linhas ainda não lançadas, inclusive as do
  holerite. Remover o documento da lista apaga essas linhas.
- **Passa a ser proibido:** gravar estado de linha que já se deduz da origem ou do vínculo.
- **Revisitar se:** a lista crescer a ponto de precisar de página.
