class ErroDaApi extends Error {
  constructor(status, corpo) {
    super((corpo && corpo.codigo) || 'ERRO_INTERNO');
    this.status = status;
    this.codigo = (corpo && corpo.codigo) || 'ERRO_INTERNO';
    this.erros = (corpo && corpo.erros) || [];
  }

  paraGente() {
    if (this.codigo === 'VALIDACAO' && this.erros.length) {
      return this.erros.map((e) => e.mensagem).join(' ');
    }
    return API.MENSAGENS[this.codigo] || 'Falha inesperada. Tente de novo.';
  }
}

const API = {
  MENSAGENS: {
    NAO_AUTENTICADO: 'Sua sessão expirou. Entre de novo.',
    CREDENCIAIS_INVALIDAS: 'E-mail ou senha inválidos.',
    MUITAS_TENTATIVAS: 'Tentativas demais. Espere um pouco.',
    SEM_PERMISSAO: 'Seu papel neste ambiente não permite isso.',
    NAO_ENCONTRADO: 'Não encontrado.',
    EMAIL_JA_CADASTRADO: 'Este e-mail já está cadastrado.',
    CATEGORIA_DE_SISTEMA_PROTEGIDA:
      'Categoria de sistema não se renomeia, não se inativa e não se exclui.',
    CATEGORIA_PAI_INVALIDO: 'A árvore tem só dois níveis: subcategoria não tem filhas.',
    CATEGORIA_COM_SUBCATEGORIA:
      'Esta raiz ainda tem subcategorias. Esvazie a árvore antes, ou inative a raiz.',
    CATEGORIA_COM_LANCAMENTO: 'Esta categoria já tem lançamento. O caminho é inativar.',
    CATEGORIA_SEM_COR_PROPRIA: 'Subcategoria herda a cor da raiz e não tem cor própria.',
    CATEGORIA_NAO_ESCOLHIVEL:
      'Esta categoria não é destino de lançamento: ou está inativa, ou tem subcategoria ativa.',
    CONTA_INATIVA: 'Esta conta está inativa e não recebe lançamento novo.',
    CONTA_NAO_E_APLICACAO:
      'Só uma aplicação tem valor informado: o saldo das outras é a soma do que se movimentou.',
    CONTA_COM_LANCAMENTO: 'Esta conta já tem lançamento. O caminho é inativar.',
    CARTAO_SEM_SALDO_INICIAL:
      'Cartão de crédito não tem saldo de abertura: a dívida é o conjunto das faturas.',
    MEIO_INCOMPATIVEL_COM_CONTA: 'Este meio de pagamento não serve para esta conta.',
    MEIO_COM_LANCAMENTO: 'Este meio já tem lançamento. O caminho é inativar.',
    MEIO_INATIVO: 'Este meio está inativo e não recebe lançamento novo.',
    MEIO_NAO_PARCELA: 'Só o cartão de crédito parcela uma compra.',
    MEIO_NAO_RECORRE:
      'Só o cartão de crédito tem cobrança recorrente hoje: quem dispara a ocorrência é o fechamento da fatura.',
    LANCAMENTO_DO_CICLO:
      'Este lançamento foi criado pelo sistema. Do saldo de abertura, só o valor e o dia se corrigem.',
    LANCAMENTO_COM_ESTORNO: 'Exclua primeiro o estorno, senão ele fica órfão.',
    TRANSFERENCIA_MESMA_CONTA: 'Origem e destino são a mesma conta.',
    BENEFICIO_NAO_TRANSFERE:
      'O saldo de um benefício não é fungível: entra por receita e sai por gasto no meio dele.',
    SENHA_ATUAL_INVALIDA: 'A senha atual não confere.',
    TELEGRAM_JA_VINCULADO: 'Este chat do Telegram já está vinculado a outro usuário.',
    AMBIENTE_DESTINO_INVALIDO:
      'Este ambiente não pode receber: escolha outro em que você tenha autorização completa.',
    COMPARTILHAMENTO_JA_EXISTE: 'Este ambiente já recebeu isso.',
    SO_CARTAO_SE_COMPARTILHA:
      'Só o cartão de crédito se compartilha sozinho. Os outros meios vão junto com a conta.',
    OFERTA_JA_PENDENTE:
      'Este e-mail já tem uma oferta deste cartão esperando resposta. Cancele a pendente para oferecer de novo.',
    OFERTA_NAO_PENDENTE: 'Esta oferta já foi respondida ou cancelada.',
    OFERTA_PARA_SI_MESMO:
      'Este é o seu e-mail. Para os seus ambientes, compartilhe direto, sem oferta.',
    CONVITE_JA_PENDENTE:
      'Este e-mail já tem um convite esperando neste ambiente. Para trocar a autorização, cancele o pendente e convide de novo.',
    JA_TEM_ACESSO: 'Este e-mail já tem acesso a este ambiente.',
    CONVITE_NAO_PENDENTE: 'Este convite já foi respondido ou cancelado.',
    DONO_NAO_SAI: 'O dono não sai do ambiente: o ambiente não fica sem dono.',
    ARQUIVO_INVALIDO: 'Envie um PDF de até 2 MB.',
    OFX_INVALIDO: 'Envie o arquivo OFX da fatura, de até 1 MB.',
    CONTA_NAO_E_CARTAO: 'Esta conta não é um cartão de crédito.',
    CONTA_NAO_E_CORRENTE: 'Só conta corrente importa extrato.',
    PDF_ILEGIVEL:
      'Este PDF não se deixa ler: está protegido por senha, tem mais de 5 páginas ou é uma imagem escaneada. Baixe o boleto de novo no site ou no app da administradora.',
    DOCUMENTO_DE_OUTRO_TIPO: 'Este arquivo não é do assunto desta aba.',
    COMPOSICAO_NAO_CONFERE:
      'A soma das linhas deste boleto não fecha com o valor dele. Nada foi lido, e nada foi lançado.',
    MEIO_NAO_E_BOLETO: 'Esta conta não tem o meio Boleto. Escolha outra.',
    MEIO_FORA_DA_CONTA_CORRENTE: 'Este meio não é de conta corrente. Escolha outro.',
    LINHA_JA_LANCADA:
      'Alguma destas linhas já tinha sido lançada, talvez em outra aba. Nada deste lote entrou. A lista abaixo já mostra só o que falta.',
    CATEGORIA_DE_OUTRO_SENTIDO: 'Esta categoria é do outro sentido.',
    CORPO_INVALIDO: 'Requisição malformada.',
    ERRO_INTERNO: 'Falha nossa. Tente de novo.',
  },

  async requisitar(metodo, caminho, corpo) {
    const resposta = await fetch(caminho, {
      method: metodo,
      credentials: 'same-origin',
      headers: corpo === undefined ? {} : { 'Content-Type': 'application/json' },
      body: corpo === undefined ? undefined : JSON.stringify(corpo),
    });

    if (resposta.status === 204) return null;

    const texto = await resposta.text();
    const dados = texto ? JSON.parse(texto) : null;
    if (!resposta.ok) throw new ErroDaApi(resposta.status, dados);
    return dados;
  },

  async enviarFormulario(caminho, formulario) {
    const resposta = await fetch(caminho, {
      method: 'POST',
      credentials: 'same-origin',
      body: formulario,
    });
    const texto = await resposta.text();
    const dados = texto ? JSON.parse(texto) : null;
    if (!resposta.ok) throw new ErroDaApi(resposta.status, dados);
    return dados;
  },

  get: (caminho) => API.requisitar('GET', caminho),
  post: (caminho, corpo) => API.requisitar('POST', caminho, corpo),
  patch: (caminho, corpo) => API.requisitar('PATCH', caminho, corpo),
  put: (caminho, corpo) => API.requisitar('PUT', caminho, corpo),
  remover: (caminho) => API.requisitar('DELETE', caminho),

  doAmbiente: (ambienteId, sufixo) => `/api/v1/ambientes/${ambienteId}${sufixo}`,

  cadastrarUsuario: (nome, email, senha) => API.post('/api/v1/usuarios', { nome, email, senha }),
  entrar: (email, senha) => API.post('/api/v1/sessoes', { email, senha }),
  sair: () => API.remover('/api/v1/sessoes/atual'),
  listarSessoes: () => API.get('/api/v1/sessoes'),
  encerrarSessao: (id) => API.remover(`/api/v1/sessoes/${id}`),
  encerrarTodasAsSessoes: () => API.remover('/api/v1/sessoes'),
  listarAmbientes: () => API.get('/api/v1/ambientes'),
  criarAmbiente: (nome) => API.post('/api/v1/ambientes', { nome }),
  renomearAmbiente: (id, nome) => API.patch(`/api/v1/ambientes/${id}`, { nome }),

  convitesRecebidos: () => API.get('/api/v1/convites'),
  aceitarConvite: (id) => API.post(`/api/v1/convites/${id}/aceite`),
  recusarConvite: (id) => API.post(`/api/v1/convites/${id}/recusa`),

  convitesDoAmbiente: (ambienteId) => API.get(API.doAmbiente(ambienteId, '/convites')),
  convidar: (ambienteId, email, papel) =>
    API.post(API.doAmbiente(ambienteId, '/convites'), { email, papel }),
  cancelarConvite: (ambienteId, id) =>
    API.remover(API.doAmbiente(ambienteId, `/convites/${id}`)),

  membros: (ambienteId) => API.get(API.doAmbiente(ambienteId, '/membros')),
  removerMembro: (ambienteId, usuarioId) =>
    API.remover(API.doAmbiente(ambienteId, `/membros/${usuarioId}`)),

  verPerfil: () => API.get('/api/v1/usuarios/atual'),
  alterarPerfil: (corpo) => API.patch('/api/v1/usuarios/atual', corpo),
  vincularTelegram: (chatId) => API.put('/api/v1/usuarios/atual/telegram', { chatId }),
  desvincularTelegram: () => API.remover('/api/v1/usuarios/atual/telegram'),
  trocarSenha: (senhaAtual, novaSenha) =>
    API.put('/api/v1/usuarios/atual/senha', { senhaAtual, novaSenha }),

  arvoreDeCategorias: (ambienteId) =>
    API.get(API.doAmbiente(ambienteId, '/categorias?inativas=true')),

  categoriasDeSistema: (ambienteId) =>
    API.get(API.doAmbiente(ambienteId, '/categorias?sistema=true')),

  criarCategoria: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/categorias'), corpo),

  alterarCategoria: (ambienteId, id, corpo) =>
    API.patch(API.doAmbiente(ambienteId, `/categorias/${id}`), corpo),

  excluirCategoria: (ambienteId, id) =>
    API.remover(API.doAmbiente(ambienteId, `/categorias/${id}`)),

  listarContas: (ambienteId) => API.get(API.doAmbiente(ambienteId, '/contas?inativas=true')),

  abrirConta: (ambienteId, corpo) => API.post(API.doAmbiente(ambienteId, '/contas'), corpo),

  alterarConta: (ambienteId, id, corpo) =>
    API.patch(API.doAmbiente(ambienteId, `/contas/${id}`), corpo),

  excluirConta: (ambienteId, id) => API.remover(API.doAmbiente(ambienteId, `/contas/${id}`)),

  listarCompartilhamentos: (ambienteId, contaId) =>
    API.get(API.doAmbiente(ambienteId, `/contas/${contaId}/compartilhamentos`)),

  compartilharConta: (ambienteId, contaId, ambienteDestinoId) =>
    API.post(API.doAmbiente(ambienteId, `/contas/${contaId}/compartilhamentos`),
      { ambienteDestinoId }),

  revogarCompartilhamento: (ambienteId, contaId, ambienteDestinoId) =>
    API.remover(API.doAmbiente(ambienteId,
      `/contas/${contaId}/compartilhamentos/${ambienteDestinoId}`)),

  listarCompartilhamentosDoCartao: (ambienteId, meioId) =>
    API.get(API.doAmbiente(ambienteId, `/meios-de-pagamento/${meioId}/compartilhamentos`)),

  compartilharCartao: (ambienteId, meioId, ambienteDestinoId) =>
    API.post(API.doAmbiente(ambienteId, `/meios-de-pagamento/${meioId}/compartilhamentos`),
      { ambienteDestinoId }),

  revogarCompartilhamentoDoCartao: (ambienteId, meioId, ambienteDestinoId) =>
    API.remover(API.doAmbiente(ambienteId,
      `/meios-de-pagamento/${meioId}/compartilhamentos/${ambienteDestinoId}`)),

  ofertasDoCartao: (ambienteId, meioId) =>
    API.get(API.doAmbiente(ambienteId, `/meios-de-pagamento/${meioId}/ofertas`)),

  oferecerCartao: (ambienteId, meioId, email) =>
    API.post(API.doAmbiente(ambienteId, `/meios-de-pagamento/${meioId}/ofertas`), { email }),

  cancelarOfertaDeCartao: (ambienteId, meioId, ofertaId) =>
    API.remover(API.doAmbiente(ambienteId, `/meios-de-pagamento/${meioId}/ofertas/${ofertaId}`)),

  ofertasDeCartaoRecebidas: () => API.get('/api/v1/ofertas-de-cartao'),
  aceitarOfertaDeCartao: (id, ambienteDestinoId) =>
    API.post(`/api/v1/ofertas-de-cartao/${id}/aceite`, { ambienteDestinoId }),
  recusarOfertaDeCartao: (id) => API.post(`/api/v1/ofertas-de-cartao/${id}/recusa`),

  informarLimite: (ambienteId, contaId, limite) =>
    API.put(API.doAmbiente(ambienteId, `/contas/${contaId}/limite`), { limite }),

  parcelar: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/parcelamentos'), corpo),

  criarRecorrencia: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/recorrencias'), corpo),

  series: (ambienteId) => API.get(API.doAmbiente(ambienteId, '/series')),

  excluirParcelamento: (ambienteId, id) =>
    API.remover(API.doAmbiente(ambienteId, `/parcelamentos/${id}`)),

  editarParcelamento: (ambienteId, id, corpo) =>
    API.patch(API.doAmbiente(ambienteId, `/parcelamentos/${id}`), corpo),

  previaDoParcelamento: (ambienteId, id, valor) =>
    API.get(API.doAmbiente(ambienteId, `/parcelamentos/${id}/previa?valor=${valor}`)),

  listarFaturas: (ambienteId, contaId) =>
    API.get(API.doAmbiente(ambienteId, `/faturas?contaId=${contaId}`)),

  lancamentosDaFatura: (ambienteId, faturaId) =>
    API.get(API.doAmbiente(ambienteId, `/faturas/${faturaId}/lancamentos`)),

  pagarFatura: (ambienteId, faturaId, corpo) =>
    API.post(API.doAmbiente(ambienteId, `/faturas/${faturaId}/pagamentos`), corpo),

  fecharFatura: (ambienteId, faturaId) =>
    API.post(API.doAmbiente(ambienteId, `/faturas/${faturaId}/fechamento`), {}),

  abrirFatura: (ambienteId, faturaId) =>
    API.post(API.doAmbiente(ambienteId, `/faturas/${faturaId}/abertura`), {}),

  listarMeios: (ambienteId) =>
    API.get(API.doAmbiente(ambienteId, '/meios-de-pagamento?inativos=true')),

  cadastrarMeio: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/meios-de-pagamento'), corpo),

  alterarMeio: (ambienteId, id, corpo) =>
    API.patch(API.doAmbiente(ambienteId, `/meios-de-pagamento/${id}`), corpo),

  excluirMeio: (ambienteId, id) =>
    API.remover(API.doAmbiente(ambienteId, `/meios-de-pagamento/${id}`)),

  reserva: (ambienteId) => API.get(API.doAmbiente(ambienteId, '/contas/reserva')),

  informarValorDaAplicacao: (ambienteId, contaId, corpo) =>
    API.put(API.doAmbiente(ambienteId, `/contas/${contaId}/valor-atual`), corpo),

  resumoDoMes: (ambienteId, mes) =>
    API.get(API.doAmbiente(ambienteId, '/relatorios/resumo' + (mes ? `?mes=${mes}` : ''))),

  painel: (ambienteId, parametros) =>
    API.get(API.doAmbiente(ambienteId, `/relatorios/painel?${new URLSearchParams(parametros)}`)),

  extrato: (ambienteId, parametros) =>
    API.get(API.doAmbiente(ambienteId, `/lancamentos?${new URLSearchParams(parametros)}`)),

  lancar: (ambienteId, corpo) => API.post(API.doAmbiente(ambienteId, '/lancamentos'), corpo),

  transferir: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/lancamentos/transferencias'), corpo),

  editarLancamento: (ambienteId, id, corpo) =>
    API.patch(API.doAmbiente(ambienteId, `/lancamentos/${id}`), corpo),

  verLancamento: (ambienteId, id) =>
    API.get(API.doAmbiente(ambienteId, `/lancamentos/${id}`)),

  excluirLancamento: (ambienteId, id) =>
    API.remover(API.doAmbiente(ambienteId, `/lancamentos/${id}`)),

  estornarLancamento: (ambienteId, id, corpo) =>
    API.post(API.doAmbiente(ambienteId, `/lancamentos/${id}/estorno`), corpo),

  LEITURAS: {
    boleto: '/importacoes/leituras',
    holerite: '/importacoes/holerites/leituras',
    fatura: '/importacoes/faturas-ofx/leituras',
    extrato: '/importacoes/extratos-ofx/leituras',
  },

  documentosImportados: (ambienteId) =>
    API.get(API.doAmbiente(ambienteId, '/importacoes/documentos')),

  reabrirLeitura: (ambienteId, aba, documentoId) =>
    API.get(API.doAmbiente(ambienteId, `${API.LEITURAS[aba]}/${documentoId}`)),

  ignorarLinhasImportadas: (ambienteId, documentoId, linhas, ignorada) =>
    API.put(API.doAmbiente(ambienteId, `/importacoes/documentos/${documentoId}/ignoradas`),
      { linhas, ignorada }),

  removerDocumentoImportado: (ambienteId, documentoId) =>
    API.remover(API.doAmbiente(ambienteId, `/importacoes/documentos/${documentoId}`)),

  lerDocumento(ambienteId, { tipo, contaId, arquivo }) {
    const formulario = new FormData();
    formulario.append('tipo', tipo);
    formulario.append('contaId', contaId);
    formulario.append('arquivo', arquivo);
    return API.enviarFormulario(API.doAmbiente(ambienteId, API.LEITURAS.boleto), formulario);
  },

  lancarItensImportados: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/importacoes/lancamentos'), corpo),

  lerHolerite(ambienteId, { contaId, arquivo }) {
    const formulario = new FormData();
    formulario.append('contaId', contaId);
    formulario.append('arquivo', arquivo);
    return API.enviarFormulario(API.doAmbiente(ambienteId, API.LEITURAS.holerite), formulario);
  },

  lancarItensDeHolerite: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/importacoes/holerites/lancamentos'), corpo),

  lerFaturaOfx(ambienteId, { arquivo, contaId, perfil, totalDaFatura }) {
    const formulario = new FormData();
    formulario.append('arquivo', arquivo);
    formulario.append('contaId', contaId);
    formulario.append('perfil', perfil);
    if (totalDaFatura) formulario.append('totalDaFatura', totalDaFatura);
    return API.enviarFormulario(API.doAmbiente(ambienteId, API.LEITURAS.fatura), formulario);
  },

  lancarItensDeFaturaOfx: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/importacoes/faturas-ofx/lancamentos'), corpo),

  classificarLinhasOfx: (ambienteId, corpo) =>
    API.put(API.doAmbiente(ambienteId, '/importacoes/faturas-ofx/rascunho'), corpo),

  lerExtratoOfx(ambienteId, { arquivo, contaId, perfil }) {
    const formulario = new FormData();
    formulario.append('arquivo', arquivo);
    formulario.append('contaId', contaId);
    formulario.append('perfil', perfil);
    return API.enviarFormulario(API.doAmbiente(ambienteId, API.LEITURAS.extrato), formulario);
  },

  classificarLinhasDeExtrato: (ambienteId, corpo) =>
    API.put(API.doAmbiente(ambienteId, '/importacoes/extratos-ofx/rascunho'), corpo),

  efetivarExtratoOfx: (ambienteId, corpo) =>
    API.post(API.doAmbiente(ambienteId, '/importacoes/extratos-ofx/lancamentos'), corpo),

  diario: (ambienteId, dia) => API.get(API.doAmbiente(ambienteId, `/eventos?dia=${dia}`)),

  historicoDoAlvo: (ambienteId, tipo, alvoId) =>
    API.get(API.doAmbiente(ambienteId, `/eventos?alvo=${tipo}&alvoId=${alvoId}`)),
};
