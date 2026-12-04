---
id: 01-arquitetura/decisoes/ADR-0017-pdfbox-para-ler-pdf
titulo: "ADR-0017: o texto do PDF se extrai com Apache PDFBox, só em memória"
dono: por que o PDFBox e nao outra biblioteca, e as condicoes em que ele pode abrir um arquivo
ler-junto: [05-integracoes/boleto-condominio, 01-arquitetura/seguranca]
status: ativo
---

# ADR-0017: o texto do PDF se extrai com Apache PDFBox, só em memória

- **Status:** proposta
- **Data:** 2026-12-04
- **Afeta:** `pom.xml`, `05-integracoes/boleto-condominio`, `01-arquitetura/seguranca`

## Contexto

A importação do boleto de condomínio precisa extrair o texto de um PDF digital, e o Java não
lê PDF sozinho. A biblioteca tem de rodar no Pi, custar zero e aceitar duas condições do
`boleto-condominio`: o arquivo **não pode tocar o disco**, e ele é **dado externo
desconfiado** — vem de fora e entra num parser de formato complexo.

## Decisão

**Usamos Apache PDFBox (`org.apache.pdfbox:pdfbox`), versão 3.0.8, só para extrair texto.**
A versão fica fixa numa propriedade do `pom.xml`, como as outras dependências fora do BOM do
Spring.

E ele só abre um arquivo nestas condições:

| Condição | Como |
|---|---|
| Só em memória | O documento é aberto a partir dos bytes do upload, com o cache de stream **só em memória** passado explicitamente ao `Loader` — sem depender do padrão da versão |
| Tamanho limitado antes | O endpoint recusa acima de 2 MB **antes** de o PDFBox ver o arquivo |
| Páginas limitadas | Documento com mais de 5 páginas é recusado antes da extração. O boleto tem uma ou duas |
| Sem senha | PDF criptografado é recusado; o sistema não tenta senha nenhuma |
| Só texto | Extração de texto e nada mais: não renderiza página, não lê formulário, não segue anexo |
| Falha é recusa | Qualquer exceção do PDFBox vira recusa com motivo, e o log segue a regra do `boleto-condominio` |

O PDFBox mora **só no pacote da integração** (`ADR-0008`). O domínio recebe linhas de texto já
extraídas e nunca importa classe dele.

Nos testes, o mesmo PDFBox **gera** o PDF sintético do teste de endpoint
(`boleto-condominio`, *Como se testa*). Gerar PDF em produção não faz parte desta decisão.

## Alternativas descartadas

| Alternativa | Por que não |
|---|---|
| **iText 7+** | AGPL ou licença comercial. A AGPL obriga a abrir o código de quem o serve em rede, e a comercial é custo |
| **OpenPDF** | Licença livre (LGPL/MPL), mas é feita para **gerar** PDF; a extração de texto é rudimentar perto da do PDFBox |
| **Apache Tika** | Usa o próprio PDFBox por baixo e acrescenta dezenas de parsers que não usamos: mais jar, mais superfície, nenhuma leitura melhor |
| **`pdftotext` (Poppler) por processo externo** | Binário instalado na imagem e no Pi, processo filho por requisição, e na prática o arquivo vai para disco para o processo ler |
| **Escrever o leitor de PDF** | O formato tem compressão, fontes e codificações de texto. É um projeto, não uma tarefa |
| **Serviço externo de extração ou OCR** | Custo, e o boleto — com CPF e senha do portal — sairia de casa |

## Consequências

- **Ganhamos:** extração de texto em Java puro, no mesmo processo, no Pi, sem arquivo em disco
  e sem custo; e a mesma biblioteca gera o PDF sintético dos testes.
- **Perdemos:** alguns MB a mais no jar, e um parser de formato complexo exposto a arquivo
  enviado pelo usuário. Os limites acima reduzem a superfície, não a eliminam: correção de
  segurança do PDFBox passa a ser atualização obrigatória.
- **Passa a ser proibido:** importar PDFBox fora do pacote da integração; abrir PDF a partir
  de arquivo em disco ou com cache em arquivo; renderizar página; abrir documento sem passar
  pelos limites de tamanho e de páginas.
- **Revisitar se:** chegar PDF escaneado que precise de OCR (outra biblioteca, outra ADR); uma
  falha de segurança do PDFBox ficar sem correção; ou aparecer a necessidade de **gerar** PDF
  em produção.
