const ImportacaoFaturaOfx = {
  TAMANHO_MAXIMO: 1024 * 1024,
  BANCOS: { NUBANK: 'Nubank', GENERICO: 'Outro banco' },
  GRUPOS: [
    { chave: 'novos', titulo: 'Novos', estados: ['NOVO', 'PARCELA_NOVA', 'PARCELA_ANTERIOR'] },
    { chave: 'manuais', titulo: 'Já lançados à mão', estados: ['LANCADO_A_MAO'] },
    { chave: 'parcelas', titulo: 'Parcelas já lançadas', estados: ['PARCELA_EXISTENTE'] },
  ],
  MENSAGENS: {
    LINHA_JA_LANCADA:
      'Alguma destas linhas já tinha sido efetivada, talvez em outra aba. Nada entrou. A lista abaixo já mostra só o que falta.',
    CASAMENTO_INVALIDO:
      'Um lançamento sugerido mudou desde que você abriu. Nada entrou. A lista abaixo está atualizada: confira e efetive de novo.',
    FATURA_NAO_IMPORTAVEL:
      'Esta fatura não recebe importação. O histórico entra do mais novo para o mais antigo: importe antes a fatura seguinte.',
  },

  meioId: '',
  perfil: '',
  arquivo: null,
  total: '',
  leitura: null,
  competencia: '',
  itens: [],
  importado: 0,
  ignoradoAntes: 0,
  categoriaId: '',
  pagamento: { contaId: '', data: '' },
  sugeridos: {},
  confirmandoEfetivar: false,
  ocupado: false,
  ligado: false,

  zerar() {
    if (!ImportacaoFaturaOfx.ligado) {
      ImportacaoFaturaOfx.ligarOuvintes();
      ImportacaoFaturaOfx.ligado = true;
    }
    ImportacaoFaturaOfx.recomecar();
  },

  recomecar() {
    ImportacaoFaturaOfx.arquivo = null;
    ImportacaoFaturaOfx.total = '';
    ImportacaoFaturaOfx.leitura = null;
    ImportacaoFaturaOfx.competencia = '';
    ImportacaoFaturaOfx.itens = [];
    ImportacaoFaturaOfx.importado = 0;
    ImportacaoFaturaOfx.ignoradoAntes = 0;
    ImportacaoFaturaOfx.categoriaId = '';
    ImportacaoFaturaOfx.sugeridos = {};
    ImportacaoFaturaOfx.confirmandoEfetivar = false;
    document.getElementById('ofxArquivo').value = '';
    document.getElementById('ofxConferencia').classList.add('hidden');
  },

  travado() {
    return ImportacaoFaturaOfx.ocupado || ImportacaoFaturaOfx.arquivo !== null;
  },

  esconder() {
    document.getElementById('ofxCampos').classList.add('hidden');
    document.getElementById('ofxEnvio').classList.add('hidden');
    document.getElementById('ofxConferencia').classList.add('hidden');
  },

  cartoes() {
    return Importacao.meios
      .filter((meio) => meio.tipo === 'CREDITO' && !meio.inativo)
      .filter((meio) => {
        const conta = Importacao.contas.find((c) => c.id === meio.contaId);
        return conta && !conta.inativa && conta.tipo === 'CARTAO';
      });
  },

  meio() {
    return Importacao.meios.find((m) => String(m.id) === ImportacaoFaturaOfx.meioId);
  },

  conta() {
    const { leitura } = ImportacaoFaturaOfx;
    const meio = ImportacaoFaturaOfx.meio();
    const contaId = leitura ? leitura.contaId : meio && meio.contaId;
    return Importacao.contas.find((c) => c.id === contaId) || null;
  },

  cartoesDaConta() {
    return ImportacaoFaturaOfx.cartoes().filter((meio) =>
      meio.contaId === ImportacaoFaturaOfx.leitura.contaId);
  },

  desenharEtapas() {
    const travado = ImportacaoFaturaOfx.travado();
    const cartoes = ImportacaoFaturaOfx.cartoes();
    if (!cartoes.some((m) => String(m.id) === ImportacaoFaturaOfx.meioId)) ImportacaoFaturaOfx.meioId = '';
    if (cartoes.length === 1) ImportacaoFaturaOfx.meioId = String(cartoes[0].id);

    document.getElementById('ofxCampos').classList.remove('hidden');
    document.getElementById('ofxSemCartao').classList.toggle('hidden', cartoes.length > 0);

    const cartao = document.getElementById('ofxCartao');
    cartao.classList.toggle('hidden', !cartoes.length);
    cartao.innerHTML = (cartoes.length > 1 ? '<option value="">— escolha o cartão —</option>' : '')
      + cartoes.map((m) => `<option value="${m.id}">${
        Formato.texto(Contas.identidadeDoMeio(m, Importacao.contas))}</option>`).join('');
    cartao.value = ImportacaoFaturaOfx.meioId;
    cartao.disabled = travado;

    const banco = document.getElementById('ofxBanco');
    banco.value = ImportacaoFaturaOfx.perfil;
    banco.disabled = travado;

    const pronto = Boolean(ImportacaoFaturaOfx.meioId && ImportacaoFaturaOfx.perfil) && !travado;
    const envio = document.getElementById('ofxEnvio');
    envio.classList.toggle('hidden', ImportacaoFaturaOfx.arquivo !== null && !ImportacaoFaturaOfx.ocupado);
    envio.classList.toggle('lendo', ImportacaoFaturaOfx.ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('ofxArquivo').disabled = !pronto;

    document.getElementById('ofxEnvioTitulo').textContent = ImportacaoFaturaOfx.ocupado
      ? 'Lendo a fatura…'
      : '2 · Solte o OFX aqui, ou clique para escolher';
    let dica = 'O OFX DA FATURA, BAIXADO DO APP OU DO SITE DO BANCO';
    if (ImportacaoFaturaOfx.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!ImportacaoFaturaOfx.meioId || !ImportacaoFaturaOfx.perfil) dica = 'ESCOLHA O CARTÃO E O BANCO ANTES';
    document.getElementById('ofxEnvioDica').textContent = dica;
  },

  falha(erro) {
    return ImportacaoFaturaOfx.MENSAGENS[erro.codigo] || erro.paraGente();
  },

  async enviar(arquivo) {
    if (!arquivo || document.getElementById('ofxArquivo').disabled) return;
    if (arquivo.size === 0 || arquivo.size > ImportacaoFaturaOfx.TAMANHO_MAXIMO) {
      Importacao.avisar(API.MENSAGENS.OFX_INVALIDO);
      document.getElementById('ofxArquivo').value = '';
      return;
    }
    ImportacaoFaturaOfx.arquivo = arquivo;
    ImportacaoFaturaOfx.total = '';
    await ImportacaoFaturaOfx.ler(null);
  },

  async ler(total) {
    const { vez } = Importacao;
    const conta = ImportacaoFaturaOfx.conta();
    ImportacaoFaturaOfx.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharEtapas();
    try {
      const leitura = await API.lerFaturaOfx(Contexto.ambiente.id, {
        arquivo: ImportacaoFaturaOfx.arquivo,
        contaId: conta.id,
        perfil: ImportacaoFaturaOfx.perfil,
        totalDaFatura: total,
      });
      if (vez !== Importacao.vez) {
        await Importacao.atualizar();
      } else if (leitura.conferencia.situacao === 'CONFERIDA') {
        document.getElementById('ofxConferencia').classList.add('hidden');
        Importacao.abrirDocumento(leitura.documentoId);
      } else {
        ImportacaoFaturaOfx.desenharConferencia(leitura.conferencia);
      }
    } catch (erro) {
      ImportacaoFaturaOfx.arquivo = null;
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoFaturaOfx.falha(erro));
    } finally {
      ImportacaoFaturaOfx.ocupado = false;
      document.getElementById('ofxArquivo').value = '';
      Importacao.desenharEtapas();
    }
  },

  async receber([leitura], manter) {
    const marcadas = new Set(manter ? ImportacaoFaturaOfx.marcados().map((item) => item.chave) : []);
    const { competencia, pagamento } = ImportacaoFaturaOfx;
    ImportacaoFaturaOfx.leitura = leitura;
    ImportacaoFaturaOfx.perfil = leitura.perfil;
    const cartoes = ImportacaoFaturaOfx.cartoesDaConta();
    if (!cartoes.some((meio) => String(meio.id) === ImportacaoFaturaOfx.meioId)) {
      ImportacaoFaturaOfx.meioId = cartoes.length === 1 ? String(cartoes[0].id) : '';
    }
    const mesmaFatura = manter && leitura.faturas.some((f) => f.competencia === competencia);
    ImportacaoFaturaOfx.competencia = mesmaFatura ? competencia : leitura.faturaSugerida || '';
    ImportacaoFaturaOfx.importado = -Importacao.soma(
      leitura.itens.filter((item) => item.estado === 'JA_IMPORTADO'));
    ImportacaoFaturaOfx.ignoradoAntes = -Importacao.soma(
      leitura.itens.filter((item) => item.estado === 'IGNORADO'));
    ImportacaoFaturaOfx.categoriaId = '';
    ImportacaoFaturaOfx.confirmandoEfetivar = false;
    ImportacaoFaturaOfx.itens = leitura.itens
      .filter((item) => !ImportacaoFaturaOfx.resolvido(item))
      .map((item) => {
        const original = item.parcela && item.parcela.textoBase ? item.parcela.textoBase : item.descricao;
        const novo = { ...item, descricaoOriginal: original, marcado: marcadas.has(item.chave) };
        ImportacaoFaturaOfx.aplicarRascunho(novo, item.rascunho);
        return novo;
      });
    if (mesmaFatura) ImportacaoFaturaOfx.pagamento = pagamento;
    else ImportacaoFaturaOfx.prepararPagamento();
    await ImportacaoFaturaOfx.buscarSugeridos();
    ImportacaoFaturaOfx.desenharLeitura();
  },

  resolvido(item) {
    return item.estado === 'JA_IMPORTADO' || item.estado === 'IGNORADO';
  },

  linhaTravada(item) {
    return item.estado === 'PARCELA_ANTERIOR';
  },

  aplicarRascunho(item, rascunho) {
    if (ImportacaoFaturaOfx.linhaTravada(item)) {
      item.categoriaId = item.categoriaDoParcelamento ? String(item.categoriaDoParcelamento) : '';
      item.ignorada = false;
      item.descricao = item.descricaoOriginal;
      item.comoNovo = false;
      return;
    }
    item.categoriaId = rascunho && rascunho.categoriaId ? String(rascunho.categoriaId) : '';
    item.ignorada = Boolean(rascunho && rascunho.ignorada);
    item.descricao = rascunho && rascunho.descricao ? rascunho.descricao : item.descricaoOriginal;
    item.comoNovo = Boolean(rascunho && rascunho.lancarComoNovo);
  },

  async buscarSugeridos() {
    const ids = ImportacaoFaturaOfx.itens
      .filter((item) => item.lancamentoId)
      .map((item) => item.lancamentoId);
    const achados = await Promise.all(ids.map((id) =>
      API.verLancamento(Contexto.ambiente.id, id).catch(() => null)));
    ImportacaoFaturaOfx.sugeridos = {};
    achados.forEach((lancamento, i) => {
      if (lancamento) ImportacaoFaturaOfx.sugeridos[ids[i]] = lancamento;
    });
  },

  desenharConferencia(conferencia) {
    const alvo = document.getElementById('ofxConferencia');
    alvo.classList.remove('hidden');
    const naoConfere = conferencia.situacao === 'NAO_CONFERE';
    const diferenca = naoConfere && conferencia.total !== null
      ? ` A diferença é de <b>${Formato.dinheiro(Math.abs(conferencia.somaLida - conferencia.total))}</b>.` : '';
    alvo.innerHTML = `
      <div class="aviso ${naoConfere ? 'err' : 'info'}">
        ${naoConfere
    ? `A soma das linhas, <b>${Formato.dinheiro(conferencia.somaLida)}</b>, não bate com o total de <b>${Formato.dinheiro(conferencia.total)}</b>.${diferenca} Nada foi lido.`
    : `O arquivo não traz um total em que dê para confiar. A soma das linhas é <b>${Formato.dinheiro(conferencia.somaLida)}</b>.`}
        Digite o total da fatura como o app do banco mostra.
      </div>
      <div class="row mt10">
        <div class="field">
          <label for="ofxTotal">Total da fatura</label>
          <input id="ofxTotal" type="text" inputmode="decimal" placeholder="0,00"
                 value="${Formato.texto(ImportacaoFaturaOfx.total)}">
        </div>
        <div class="hstack gap10" style="align-items:flex-end">
          <button class="btn primary" type="button" data-acao="conferir">Conferir</button>
          <button class="btn ghost" type="button" data-acao="desistir">Enviar outro</button>
        </div>
      </div>`;
  },

  faturaEscolhida() {
    return (ImportacaoFaturaOfx.leitura.faturas || [])
      .find((f) => f.competencia === ImportacaoFaturaOfx.competencia) || null;
  },

  prepararPagamento() {
    const fatura = ImportacaoFaturaOfx.faturaEscolhida();
    const conta = ImportacaoFaturaOfx.conta();
    ImportacaoFaturaOfx.pagamento = {
      contaId: conta && conta.contaPagadoraPadraoId ? String(conta.contaPagadoraPadraoId) : '',
      data: fatura ? fatura.dataVencimento : '',
    };
  },

  desenharLeitura() {
    const leitura = ImportacaoFaturaOfx.leitura;
    const conta = ImportacaoFaturaOfx.conta();
    document.getElementById('ofxLeitura').classList.remove('hidden');
    const pagamentos = leitura.pagamentos.length
      ? ` · PAGAMENTO DA ANTERIOR ${leitura.pagamentos.map((p) =>
        `<b>${Formato.dinheiro(p.valor)}</b> EM ${Formato.dia(p.data)}`).join(', ')}`
      : '';
    document.getElementById('pagResumo').innerHTML = [
      `CARTÃO <b>${Formato.texto(conta ? conta.nome : '—')}</b>`,
      `BANCO <b>${Formato.texto(ImportacaoFaturaOfx.BANCOS[leitura.perfil] || leitura.perfil)}</b>`,
      `PERÍODO <b>${Formato.dia(leitura.periodo.de)} – ${Formato.dia(leitura.periodo.ate)}</b>`,
      `TOTAL <b>${Formato.dinheiro(leitura.conferencia.total)}</b> ${
        leitura.conferencia.por === 'USUARIO' ? 'DIGITADO' : 'DO ARQUIVO'}`,
    ].join(' · ') + pagamentos;

    ImportacaoFaturaOfx.desenharFatura();
    ImportacaoFaturaOfx.desenharGrid();
    ImportacaoFaturaOfx.desenharBarra();
    ImportacaoFaturaOfx.desenharRodape();
  },

  rotuloDaFatura(fatura) {
    if (fatura.status === 'CRIAR') return `Criar a fatura de ${Formato.mes(fatura.competencia)}`;
    return `${Formato.mes(fatura.competencia)} · ${fatura.status} · fecha ${
      Formato.dia(fatura.dataFechamento)} · vence ${Formato.dia(fatura.dataVencimento)}`;
  },

  desenharFatura() {
    const leitura = ImportacaoFaturaOfx.leitura;
    const fatura = ImportacaoFaturaOfx.faturaEscolhida();
    const outra = ImportacaoFaturaOfx.competencia !== leitura.faturaSugerida;
    const aCriar = fatura && fatura.status === 'CRIAR';
    const correntes = Importacao.contas.filter((c) => c.tipo !== 'CARTAO' && !c.inativa);
    const p = ImportacaoFaturaOfx.pagamento;
    const cartoes = ImportacaoFaturaOfx.cartoesDaConta();

    if (!ImportacaoFaturaOfx.itens.length) {
      document.getElementById('ofxFatura').innerHTML = '';
      return;
    }

    document.getElementById('ofxFatura').innerHTML = `
      <div class="row">
        <div class="field">
          <label for="ofxCompetencia">Fatura de destino <i>— sugerida pelas datas</i></label>
          <select id="ofxCompetencia" data-acao="competencia" ${ImportacaoFaturaOfx.ocupado ? 'disabled' : ''}>
            ${ImportacaoFaturaOfx.competencia ? '' : '<option value="">— escolha a fatura —</option>'}
            ${leitura.faturas.map((f) => `<option value="${f.competencia}">${
              Formato.texto(ImportacaoFaturaOfx.rotuloDaFatura(f))}</option>`).join('')}
          </select>
          ${outra && fatura ? `<p class="dica mt10">O banco fechou esta fatura em <b>${
            Formato.dia(leitura.periodo.ate)}</b>; o ciclo do cartão no sistema está diferente.</p>` : ''}
        </div>
        ${cartoes.length > 1 ? `
        <div class="field">
          <label for="ofxMeio">Cartão usado <i>— o arquivo não diz qual foi</i></label>
          <select id="ofxMeio" data-acao="cartao">
            <option value="">— escolha o cartão —</option>
            ${cartoes.map((m) => `<option value="${m.id}">${
    Formato.texto(Contas.identidadeDoMeio(m, Importacao.contas))}</option>`).join('')}
          </select>
        </div>` : ''}
      </div>
      ${aCriar ? `
      <div class="row mt10">
        <div class="field">
          <label for="ofxPagaConta">Pago com <i>— a fatura do passado nasce paga</i></label>
          <select id="ofxPagaConta" data-acao="paga-conta">
            <option value="">— escolha a conta —</option>
            ${correntes.map((c) => `<option value="${c.id}">${Formato.texto(c.nome)}</option>`).join('')}
          </select>
        </div>
        <div class="field">
          <label for="ofxPagaData">Dia do pagamento</label>
          <input id="ofxPagaData" type="date" data-acao="paga-data" value="${p.data}">
        </div>
        <div class="field">
          <label>Valor pago <i>— o que entrar na fatura</i></label>
          <p class="tele mt10" id="ofxPagaValor"></p>
        </div>
      </div>` : ''}`;
    document.getElementById('ofxCompetencia').value = ImportacaoFaturaOfx.competencia;
    if (cartoes.length > 1) document.getElementById('ofxMeio').value = ImportacaoFaturaOfx.meioId;
    if (aCriar) {
      document.getElementById('ofxPagaConta').value = p.contaId;
      ImportacaoFaturaOfx.desenharValorDoPagamento();
    }
  },

  desenharValorDoPagamento() {
    const alvo = document.getElementById('ofxPagaValor');
    if (!alvo) return;
    const valor = -Importacao.soma(ImportacaoFaturaOfx.itens.filter((item) => ImportacaoFaturaOfx.nasce(item)));
    alvo.innerHTML = `<b>${Formato.dinheiro(Math.max(0, valor))}</b> · CALCULADO`;
  },

  grupoDe(item) {
    if (item.comoNovo) return 'novos';
    return ImportacaoFaturaOfx.GRUPOS.find((g) => g.estados.includes(item.estado)).chave;
  },

  desenharGrid() {
    const alvo = document.getElementById('ofxGrid');
    const itens = ImportacaoFaturaOfx.itens;

    if (!itens.length) {
      alvo.innerHTML = `
        <div class="vazio"><b>Nada pendente.</b> Todas as linhas desta fatura estão resolvidas.
          <div class="hstack gap10 mt18" style="justify-content:center">
            <a class="btn sm ghost" href="#/fatura/${ImportacaoFaturaOfx.leitura.contaId}">Ver a fatura</a>
          </div>
        </div>`;
      return;
    }

    const todas = ImportacaoFaturaOfx.marcaveis().every((item) => item.marcado);
    alvo.innerHTML = `
      <div class="imp-linha cabeca">
        <span></span>
        <input type="checkbox" data-acao="todas" aria-label="Marcar todas as linhas" ${todas ? 'checked' : ''}>
        <span class="tele">DESCRIÇÃO <i>— EDITÁVEL NOS NOVOS</i></span>
        <span class="tele col-data">DATA</span>
        <span class="tele" style="text-align:right">VALOR</span>
      </div>
      ${ImportacaoFaturaOfx.GRUPOS.map((grupo) => {
    const doGrupo = itens.filter((item) => ImportacaoFaturaOfx.grupoDe(item) === grupo.chave);
    if (!doGrupo.length) return '';
    return `<div class="imp-grupo tele">${grupo.titulo.toUpperCase()} · <b>${doGrupo.length}</b></div>`
          + doGrupo.map((item) => ImportacaoFaturaOfx.linha(item, grupo.chave)).join('');
  }).join('')}`;
  },

  nomeDaCategoria(categoriaId) {
    for (const raiz of Importacao.arvore) {
      if (String(raiz.id) === categoriaId) return raiz.nome;
      const filha = (raiz.filhas || []).find((f) => String(f.id) === categoriaId);
      if (filha) return `${raiz.nome} › ${filha.nome}`;
    }
    return 'categoria';
  },

  marcaDaParcela(item) {
    if (!item.parcela) return '';
    const { numero, de } = item.parcela;
    let complemento = '';
    if (item.estado === 'PARCELA_NOVA') complemento = numero === de ? ' · ÚLTIMA' : ` · CRIA ${numero} A ${de}`;
    else if (item.estado === 'PARCELA_ANTERIOR') complemento = ' · ESTENDE';
    return `<span class="tele imp-sub">PARCELA ${numero}/${de}${complemento}</span>`;
  },

  situacao(item) {
    if (item.ignorada) return 'IGNORADA';
    return ImportacaoFaturaOfx.casa(item) || item.categoriaId ? 'CLASSIFICADA' : 'PENDENTE';
  },

  classificacao(item, grupo) {
    if (item.ignorada) {
      return '<span class="tele imp-sub imp-ignorada">IGNORADA · NÃO SERÁ LANÇADA</span>';
    }
    if (ImportacaoFaturaOfx.casa(item)) {
      const sugerido = ImportacaoFaturaOfx.sugeridos[item.lancamentoId];
      if (!sugerido) return '';
      return `<span class="tele imp-sub">CASA COM: ${Formato.texto(sugerido.descricao)} · ${
        Formato.dia(sugerido.dataEvento)}${sugerido.categoria ? ` · ${Formato.texto(sugerido.categoria.nome)}` : ''}${
        grupo === 'manuais' ? ' · <button class="link" type="button" data-acao="como-novo">lançar como novo</button>' : ''}</span>`;
    }
    const voltar = item.comoNovo && item.lancamentoId
      ? ' · <button class="link" type="button" data-acao="casar">voltar a casar</button>' : '';
    if (ImportacaoFaturaOfx.linhaTravada(item)) {
      return item.categoriaId
        ? `<span class="tele imp-sub imp-classe">ENTRA NO PARCELAMENTO QUE JÁ EXISTE · → ${
          Formato.texto(ImportacaoFaturaOfx.nomeDaCategoria(item.categoriaId)).toUpperCase()}</span>`
        : '<span class="tele imp-sub">ENTRA NO PARCELAMENTO QUE JÁ EXISTE · SEM CATEGORIA · VAI PARA PENDÊNCIAS</span>';
    }
    return item.categoriaId
      ? `<span class="tele imp-sub imp-classe">→ ${Formato.texto(ImportacaoFaturaOfx.nomeDaCategoria(item.categoriaId)).toUpperCase()}${voltar}</span>`
      : `<span class="tele imp-sub">SEM CLASSIFICAÇÃO · VAI PARA PENDÊNCIAS${voltar}</span>`;
  },

  linha(item, grupo) {
    const credito = item.valor > 0;
    const travado = ImportacaoFaturaOfx.linhaTravada(item);
    const editavel = grupo === 'novos' && !item.ignorada && !travado;
    const classes = `${item.marcado ? ' marcada' : ''}${credito ? ' credito' : ''}${
      item.ignorada ? ' ignorada' : ''}${travado ? ' travada' : ''}`;
    return `
      <div class="imp-linha${classes}" data-chave="${item.chave}">
        ${Importacao.bolinha(ImportacaoFaturaOfx.situacao(item))}
        <input type="checkbox" data-acao="marcar" aria-label="Marcar ${Formato.texto(item.descricao)}"
               ${travado ? 'checked disabled title="Já classificada pelo parcelamento"' : (item.marcado ? 'checked' : '')}>
        <span>
          ${editavel
    ? `<input type="text" maxlength="200" data-acao="descrever" value="${Formato.texto(item.descricao)}"
                    aria-label="Descrição de ${Formato.texto(item.descricao)}">`
    : `<span class="imp-desc">${Formato.texto(item.descricao)}</span>`}
          ${ImportacaoFaturaOfx.marcaDaParcela(item)}${ImportacaoFaturaOfx.classificacao(item, grupo)}
        </span>
        <span class="d">${Formato.dia(item.data)}</span>
        <span class="v${credito ? ' pos' : ''}">${Formato.dinheiro(-item.valor)}${
          credito ? '<span class="tele" style="display:block">VIRA ENTRADA</span>' : ''}</span>
      </div>`;
  },

  casa(item) {
    return !item.comoNovo && Boolean(item.lancamentoId);
  },

  nasce(item) {
    return !item.ignorada && !ImportacaoFaturaOfx.casa(item);
  },

  numeros() {
    const itens = ImportacaoFaturaOfx.itens;
    const entram = itens.filter((item) => !item.ignorada);
    const nascem = entram.filter((item) => ImportacaoFaturaOfx.nasce(item));
    const semClasse = nascem.filter((item) => !item.categoriaId);
    return {
      entram,
      nascem,
      semClasse,
      ignoradas: itens.filter((item) => item.ignorada),
      classificado: -Importacao.soma(entram) + Importacao.soma(semClasse),
      semClassificacao: -Importacao.soma(semClasse),
      ignorado: ImportacaoFaturaOfx.ignoradoAntes - Importacao.soma(itens.filter((item) => item.ignorada)),
      totalDaFatura: ImportacaoFaturaOfx.importado - Importacao.soma(entram),
    };
  },

  desenharRodape() {
    const alvo = document.getElementById('ofxRodape');
    if (!ImportacaoFaturaOfx.itens.length) {
      alvo.innerHTML = '';
      return;
    }
    const n = ImportacaoFaturaOfx.numeros();
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    const fatura = ImportacaoFaturaOfx.faturaEscolhida();
    const aCriar = fatura && fatura.status === 'CRIAR';
    const p = ImportacaoFaturaOfx.pagamento;
    const precisaPagamento = aCriar && n.entram.length > 0;
    const pagamentoOk = !precisaPagamento || (p.contaId && p.data);
    const semDescricao = n.nascem.some((item) => !item.descricao.trim());
    const pode = fatura && pagamentoOk && !semDescricao && ImportacaoFaturaOfx.meioId !== ''
      && !ImportacaoFaturaOfx.ocupado;

    let dica = '';
    if (!ImportacaoFaturaOfx.cartoesDaConta().length) dica = 'Este cartão está inativo: ative em Cadastro → Contas e meios.';
    else if (!ImportacaoFaturaOfx.meioId) dica = 'Escolha qual cartão foi usado.';
    else if (!fatura) dica = 'Escolha a fatura de destino.';
    else if (semDescricao) dica = 'Toda linha nova precisa de descrição.';
    else if (!pagamentoOk) dica = 'A fatura do passado nasce paga: diga a conta e o dia do pagamento.';

    const resumo = `${n.entram.length} LINHA${n.entram.length === 1 ? '' : 'S'} ENTRA${n.entram.length === 1 ? '' : 'M'}`
      + `${n.semClasse.length ? ` (${n.semClasse.length} SEM CLASSIFICAÇÃO, VÃO PARA PENDÊNCIAS)` : ''}`
      + ` · ${n.ignoradas.length} IGNORADA${n.ignoradas.length === 1 ? '' : 'S'}`
      + ` · TOTAL DA FATURA ${Formato.dinheiro(n.totalDaFatura)}`;

    const acao = ImportacaoFaturaOfx.confirmandoEfetivar && pode
      ? `<div class="confirma">
          <span class="tele">${resumo}. CONFIRMA?</span>
          <button class="btn sm primary" type="button" data-acao="efetivar-confirmado">${
            ImportacaoFaturaOfx.ocupado ? 'Efetivando…' : 'Confirmar'}</button>
          <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
        </div>`
      : `<button class="btn primary" type="button" data-acao="efetivar" ${pode ? '' : 'disabled'}>Efetivar importação</button>
         <p class="dica">${dica || 'Só aqui algo vira lançamento. O que você classificou fica guardado até lá, mesmo se fechar a página.'}</p>`;

    alvo.innerHTML = `
      <div class="imp-rodape cinco">
        ${numero('Total do arquivo', ImportacaoFaturaOfx.leitura.conferencia.total, '', 'CONFERIDO')}
        ${numero('Classificado', n.classificado, 'lm', 'COM CATEGORIA OU CASADO')}
        ${numero('Sem classificação', n.semClassificacao, n.semClassificacao ? 'ac' : '', 'VAI PARA PENDÊNCIAS')}
        ${numero('Ignorado', n.ignorado, '', 'NÃO SERÁ LANÇADO')}
        ${numero('Total da fatura', n.totalDaFatura, 'cy', 'NO SISTEMA, COM O JÁ IMPORTADO')}
      </div>
      <div class="imp-barra imp-efetivar">${acao}</div>`;
    ImportacaoFaturaOfx.desenharValorDoPagamento();
  },

  desenharBarra() {
    const alvo = document.getElementById('ofxBarra');
    const marcados = ImportacaoFaturaOfx.itens.filter((item) => item.marcado);
    const classificaveis = marcados.filter((item) => !ImportacaoFaturaOfx.casa(item)
      && item.estado !== 'PARCELA_ANTERIOR');
    const n = marcados.length;

    if (!ImportacaoFaturaOfx.itens.length) {
      alvo.innerHTML = '';
      return;
    }

    const sentidos = new Set(classificaveis.map((item) => (item.valor > 0 ? 'ENTRADA' : 'SAIDA')));
    const misturado = sentidos.size > 1;
    const sentido = sentidos.size === 1 ? [...sentidos][0] : 'SAIDA';
    const opcoes = Importacao.opcoesDeCategoria(sentido);
    if (!opcoes.ids.includes(ImportacaoFaturaOfx.categoriaId)) ImportacaoFaturaOfx.categoriaId = '';
    const livre = !ImportacaoFaturaOfx.ocupado;
    const podeClassificar = classificaveis.length > 0 && !misturado
      && ImportacaoFaturaOfx.categoriaId !== '' && livre;

    let dica = '';
    if (misturado) dica = 'Você marcou compra e crédito juntos. A categoria é de um sentido só: classifique cada sentido de uma vez.';
    else if (classificaveis.length && !opcoes.ids.length) dica = `Nenhuma categoria de <b>${sentido === 'SAIDA' ? 'saída' : 'entrada'}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;
    else if (!n) dica = 'Marque as linhas parecidas e dê a mesma categoria a todas de uma vez. Nada é lançado agora.';
    else if (n > classificaveis.length) dica = 'As linhas que casam com um lançamento já existente não levam categoria.';

    alvo.innerHTML = `
      <div class="imp-barra">
        <div class="field">
          <label for="ofxCategoria">Categoria <i>— de ${sentido === 'SAIDA' ? 'saída' : 'entrada'}, para as marcadas</i></label>
          <select id="ofxCategoria" data-acao="categoria" ${misturado || !classificaveis.length || !opcoes.ids.length ? 'disabled' : ''}>
            <option value="">— escolha a categoria —</option>${opcoes.html}
          </select>
        </div>
        <button class="btn" type="button" data-acao="classificar" ${podeClassificar ? '' : 'disabled'}>Classificar (${classificaveis.length})</button>
        <button class="btn ghost" type="button" data-acao="ignorar" ${n && livre ? '' : 'disabled'}>Ignorar (${n})</button>
        <button class="btn ghost" type="button" data-acao="limpar" ${n && livre ? '' : 'disabled'}>Desfazer (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('ofxCategoria').value = ImportacaoFaturaOfx.categoriaId;
  },

  itemDa(elemento) {
    const chave = elemento.closest('[data-chave]').dataset.chave;
    return ImportacaoFaturaOfx.itens.find((item) => item.chave === chave);
  },

  async guardar(acao, itens, extra = {}) {
    if (!itens.length) return;
    ImportacaoFaturaOfx.ocupado = true;
    Importacao.avisar('');
    try {
      const resposta = await API.classificarLinhasOfx(Contexto.ambiente.id, {
        contaId: ImportacaoFaturaOfx.conta().id,
        chaves: itens.map((item) => item.chave),
        acao,
        ...extra,
      });
      resposta.itens.forEach((rascunho) => {
        const item = ImportacaoFaturaOfx.itens.find((i) => i.chave === rascunho.chave);
        if (item) ImportacaoFaturaOfx.aplicarRascunho(item, rascunho);
      });
      if (acao !== 'DESCREVER') itens.forEach((item) => { item.marcado = false; });
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoFaturaOfx.falha(erro));
    } finally {
      ImportacaoFaturaOfx.ocupado = false;
      ImportacaoFaturaOfx.confirmandoEfetivar = false;
      if (acao !== 'DESCREVER') ImportacaoFaturaOfx.desenharGrid();
      ImportacaoFaturaOfx.desenharBarra();
      ImportacaoFaturaOfx.desenharRodape();
    }
  },

  marcaveis() {
    return ImportacaoFaturaOfx.itens.filter((item) => !ImportacaoFaturaOfx.linhaTravada(item));
  },

  marcados() {
    return ImportacaoFaturaOfx.itens.filter((item) => item.marcado);
  },

  async classificar() {
    const alvo = ImportacaoFaturaOfx.marcados().filter((item) => !ImportacaoFaturaOfx.casa(item)
      && item.estado !== 'PARCELA_ANTERIOR');
    await ImportacaoFaturaOfx.guardar('CLASSIFICAR', alvo,
      { categoriaId: Number(ImportacaoFaturaOfx.categoriaId) });
  },

  async efetivar() {
    const fatura = ImportacaoFaturaOfx.faturaEscolhida();
    if (!fatura) return;
    const n = ImportacaoFaturaOfx.numeros();
    const aCriar = fatura.status === 'CRIAR';
    const p = ImportacaoFaturaOfx.pagamento;

    ImportacaoFaturaOfx.ocupado = true;
    Importacao.avisar('');
    ImportacaoFaturaOfx.desenharRodape();
    let recado;
    try {
      const resposta = await API.lancarItensDeFaturaOfx(Contexto.ambiente.id, {
        contaId: ImportacaoFaturaOfx.conta().id,
        meioId: Number(ImportacaoFaturaOfx.meioId),
        competencia: fatura.competencia,
        pagamento: aCriar && n.entram.length ? { contaId: Number(p.contaId), data: p.data } : null,
        itens: n.entram.map((item) => {
          const casa = ImportacaoFaturaOfx.casa(item);
          return {
            chave: item.chave,
            data: item.data,
            descricao: casa ? item.descricao : item.descricao.trim(),
            valor: item.valor,
            parcela: item.parcela
              ? { numero: item.parcela.numero, de: item.parcela.de, compra: item.parcela.compra }
              : null,
            casarCom: casa ? item.lancamentoId : null,
            categoriaId: !casa && !ImportacaoFaturaOfx.linhaTravada(item) && item.categoriaId
              ? Number(item.categoriaId) : null,
          };
        }),
        ignorados: n.ignoradas.map((item) => item.chave),
      });
      recado = [ImportacaoFaturaOfx.relato(fatura, n, resposta), 'ok'];
    } catch (erro) {
      if (tratarFalha(erro)) return;
      recado = [ImportacaoFaturaOfx.falha(erro)];
    } finally {
      ImportacaoFaturaOfx.ocupado = false;
      ImportacaoFaturaOfx.confirmandoEfetivar = false;
    }
    await Importacao.atualizar();
    Importacao.avisar(...recado);
  },

  relato(fatura, n, resposta) {
    const partes = [];
    if (n.entram.length) {
      partes.push(`${n.entram.length} linha${n.entram.length > 1 ? 's' : ''} na fatura de ${
        Formato.mes(fatura.competencia)}${resposta.faturaCriada ? ', criada já paga' : ''}`);
    }
    if (n.semClasse.length) partes.push(`${n.semClasse.length} em Pendências`);
    if (n.ignoradas.length) partes.push(`${n.ignoradas.length} ignorada${n.ignoradas.length > 1 ? 's' : ''}`);
    const pago = resposta.pagamento;
    if (pago) {
      const conta = Importacao.contas.find((c) => c.id === pago.contaPagadoraId);
      partes.push(`pagamento${pago.complementar ? ' complementar' : ''} de ${
        Formato.dinheiro(pago.valorCentavos)} em ${Formato.texto(conta ? conta.nome : 'conta')} no dia ${Formato.dia(pago.dia)}`);
    }
    return `${partes.join(' · ')}.`;
  },

  ligarOuvintes() {
    document.getElementById('ofxCartao').addEventListener('change', (evento) => {
      ImportacaoFaturaOfx.meioId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('ofxBanco').addEventListener('change', (evento) => {
      ImportacaoFaturaOfx.perfil = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('ofxArquivo').addEventListener('change', (evento) => {
      ImportacaoFaturaOfx.enviar(evento.target.files[0]);
    });

    const envio = document.getElementById('ofxEnvio');
    envio.addEventListener('dragover', (evento) => {
      evento.preventDefault();
      if (!document.getElementById('ofxArquivo').disabled) envio.classList.add('sobre');
    });
    envio.addEventListener('dragleave', () => envio.classList.remove('sobre'));
    envio.addEventListener('drop', (evento) => {
      evento.preventDefault();
      envio.classList.remove('sobre');
      const arquivos = evento.dataTransfer.files;
      if (arquivos.length !== 1) {
        Importacao.avisar('Solte um arquivo só: uma fatura por envio.');
        return;
      }
      ImportacaoFaturaOfx.enviar(arquivos[0]);
    });


    const conferencia = document.getElementById('ofxConferencia');
    conferencia.addEventListener('input', (evento) => {
      if (evento.target.id === 'ofxTotal') ImportacaoFaturaOfx.total = evento.target.value;
    });
    conferencia.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || ImportacaoFaturaOfx.ocupado) return;
      if (botao.dataset.acao === 'desistir') {
        ImportacaoFaturaOfx.recomecar();
        Importacao.avisar('');
        Importacao.desenharEtapas();
        return;
      }
      const total = Formato.centavos(ImportacaoFaturaOfx.total);
      if (!total || total <= 0) {
        Importacao.avisar('Digite o total da fatura, maior que zero.');
        return;
      }
      await ImportacaoFaturaOfx.ler(total);
    });

    const leitura = document.getElementById('ofxLeitura');

    leitura.addEventListener('change', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'todas') {
        ImportacaoFaturaOfx.marcaveis().forEach((item) => { item.marcado = evento.target.checked; });
        ImportacaoFaturaOfx.desenharGrid();
        ImportacaoFaturaOfx.desenharBarra();
      } else if (acao === 'marcar') {
        const item = ImportacaoFaturaOfx.itemDa(evento.target);
        item.marcado = evento.target.checked;
        evento.target.closest('[data-chave]').classList.toggle('marcada', item.marcado);
        document.querySelector('#ofxGrid [data-acao="todas"]').checked =
          ImportacaoFaturaOfx.marcaveis().every((i) => i.marcado);
        ImportacaoFaturaOfx.desenharBarra();
      } else if (acao === 'categoria') {
        ImportacaoFaturaOfx.categoriaId = evento.target.value;
        ImportacaoFaturaOfx.desenharBarra();
        document.getElementById('ofxCategoria').focus();
      } else if (acao === 'competencia') {
        ImportacaoFaturaOfx.competencia = evento.target.value;
        ImportacaoFaturaOfx.prepararPagamento();
        ImportacaoFaturaOfx.desenharFatura();
        ImportacaoFaturaOfx.desenharRodape();
      } else if (acao === 'cartao') {
        ImportacaoFaturaOfx.meioId = evento.target.value;
        ImportacaoFaturaOfx.desenharRodape();
      } else if (acao === 'paga-conta') {
        ImportacaoFaturaOfx.pagamento.contaId = evento.target.value;
        ImportacaoFaturaOfx.desenharRodape();
      } else if (acao === 'descrever') {
        const item = ImportacaoFaturaOfx.itemDa(evento.target);
        const texto = evento.target.value.trim();
        ImportacaoFaturaOfx.guardar('DESCREVER', [item],
          { descricao: texto === item.descricaoOriginal ? '' : texto });
      }
    });

    leitura.addEventListener('input', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'descrever') {
        ImportacaoFaturaOfx.itemDa(evento.target).descricao = evento.target.value;
      } else if (acao === 'paga-data') {
        ImportacaoFaturaOfx.pagamento.data = evento.target.value;
      } else {
        return;
      }
      ImportacaoFaturaOfx.desenharRodape();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled) return;
      const acao = botao.dataset.acao;
      if (acao === 'classificar') {
        await ImportacaoFaturaOfx.classificar();
      } else if (acao === 'ignorar') {
        await ImportacaoFaturaOfx.guardar('IGNORAR', ImportacaoFaturaOfx.marcados());
      } else if (acao === 'limpar') {
        await ImportacaoFaturaOfx.guardar('LIMPAR', ImportacaoFaturaOfx.marcados());
      } else if (acao === 'como-novo') {
        await ImportacaoFaturaOfx.guardar('LANCAR_COMO_NOVO', [ImportacaoFaturaOfx.itemDa(botao)]);
      } else if (acao === 'casar') {
        await ImportacaoFaturaOfx.guardar('CASAR', [ImportacaoFaturaOfx.itemDa(botao)]);
      } else if (acao === 'efetivar') {
        ImportacaoFaturaOfx.confirmandoEfetivar = true;
        ImportacaoFaturaOfx.desenharRodape();
      } else if (acao === 'efetivar-confirmado') {
        await ImportacaoFaturaOfx.efetivar();
      } else if (acao === 'cancelar') {
        ImportacaoFaturaOfx.confirmandoEfetivar = false;
        ImportacaoFaturaOfx.desenharRodape();
      }
    });
  },
};
