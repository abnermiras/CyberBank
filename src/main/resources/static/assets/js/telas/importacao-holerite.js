const ImportacaoHolerite = {
  TIPOS_DA_CORRENTE: ['DEBITO', 'PIX', 'TED', 'DESCONTO_EM_FOLHA', 'BOLETO'],
  MENSAGENS: {
    PDF_ILEGIVEL:
      'Este PDF não se deixa ler: está protegido por senha, tem mais de 5 páginas ou é uma imagem escaneada. Baixe o holerite de novo no portal da empresa.',
    DOCUMENTO_DE_OUTRO_TIPO: 'Não é um holerite no layout do Demonstrativo de Pagamento.',
    COMPOSICAO_NAO_CONFERE:
      'A soma das linhas não fecha com os totais do holerite. Nada dele foi lido.',
    LINHA_JA_LANCADA:
      'Alguma destas linhas já tinha sido lançada, talvez em outra aba. Nada deste lote entrou. A lista abaixo já mostra só o que falta.',
    SENTIDO_NAO_CONFERE:
      'As entradas ou as saídas de algum holerite passam dos totais dele. Nada deste lote entrou: confira o sentido dos grupos.',
  },

  FILA: {
    prefixo: 'hol',
    ler: (arquivo) => API.lerHolerite(Contexto.ambiente.id, {
      contaId: ImportacaoHolerite.contaId, arquivo,
    }),
    falha: (erro) => ImportacaoHolerite.falha(erro),
    dados: (documento) => `PAGO ${Formato.dia(documento.dataPagamento)} · ${Formato.dinheiro(documento.liquido)}`,
  },

  contaId: '',
  arquivos: [],
  documentos: [],
  itens: [],
  abertos: new Set(),
  lancado: 0,
  ignorado: 0,
  sentido: '',
  categoriaId: '',
  meioId: '',
  confirmandoLancar: false,
  ocupado: false,
  ligado: false,

  zerar() {
    if (!ImportacaoHolerite.ligado) {
      ImportacaoHolerite.ligarOuvintes();
      ImportacaoHolerite.ligado = true;
    }
    ImportacaoHolerite.recomecar();
  },

  recomecar() {
    ImportacaoHolerite.arquivos = [];
    ImportacaoHolerite.documentos = [];
    ImportacaoHolerite.itens = [];
    ImportacaoHolerite.abertos = new Set();
    ImportacaoHolerite.lancado = 0;
    ImportacaoHolerite.ignorado = 0;
    ImportacaoHolerite.limparBarra();
    ImportacaoHolerite.confirmandoLancar = false;
    document.getElementById('holArquivo').value = '';
    Importacao.desenharFila(ImportacaoHolerite);
  },

  limparBarra() {
    ImportacaoHolerite.sentido = '';
    ImportacaoHolerite.categoriaId = '';
    ImportacaoHolerite.meioId = '';
  },

  esconder() {
    document.getElementById('holCampoConta').classList.add('hidden');
    document.getElementById('holEnvio').classList.add('hidden');
    document.getElementById('holArquivos').classList.add('hidden');
  },

  meiosDaConta(contaId) {
    return Importacao.meios.filter((meio) => String(meio.contaId) === String(contaId)
      && !meio.inativo
      && ImportacaoHolerite.TIPOS_DA_CORRENTE.includes(meio.tipo));
  },

  contasQueRecebem() {
    return Importacao.contas.filter((conta) => conta.tipo === 'CORRENTE'
      && !conta.inativa
      && ImportacaoHolerite.meiosDaConta(conta.id).length > 0);
  },

  conta() {
    return Importacao.contas.find((c) => String(c.id) === ImportacaoHolerite.contaId);
  },

  desenharEtapas() {
    const contas = ImportacaoHolerite.contasQueRecebem();
    if (!contas.some((c) => String(c.id) === ImportacaoHolerite.contaId)) ImportacaoHolerite.contaId = '';
    if (contas.length === 1) ImportacaoHolerite.contaId = String(contas[0].id);

    document.getElementById('holCampoConta').classList.remove('hidden');
    document.getElementById('holArquivos').classList.remove('hidden');
    document.getElementById('holSemConta').classList.toggle('hidden', contas.length > 0);

    const conta = document.getElementById('holConta');
    conta.classList.toggle('hidden', !contas.length);
    conta.innerHTML = (contas.length > 1 ? '<option value="">— escolha a conta —</option>' : '')
      + contas.map((c) => `<option value="${c.id}">${Formato.texto(c.nome)}</option>`).join('');
    conta.value = ImportacaoHolerite.contaId;
    conta.disabled = ImportacaoHolerite.ocupado;

    const pronto = Boolean(ImportacaoHolerite.contaId) && !ImportacaoHolerite.ocupado;
    const envio = document.getElementById('holEnvio');
    envio.classList.remove('hidden');
    envio.classList.toggle('lendo', ImportacaoHolerite.ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('holArquivo').disabled = !pronto;

    const total = ImportacaoHolerite.arquivos.length;
    const lidos = ImportacaoHolerite.arquivos.filter((a) => a.estado !== 'LENDO').length;
    document.getElementById('holEnvioTitulo').textContent = ImportacaoHolerite.ocupado
      ? `Lendo ${Math.min(lidos + 1, total)} de ${total}…`
      : '2 · Solte os PDFs aqui, ou clique para escolher';
    let dica = 'UM OU VÁRIOS · SÓ PDF DIGITAL DO DEMONSTRATIVO DE PAGAMENTO';
    if (ImportacaoHolerite.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!ImportacaoHolerite.contaId) dica = 'ESCOLHA A CONTA ANTES';
    document.getElementById('holEnvioDica').textContent = dica;
  },

  falha(erro) {
    return ImportacaoHolerite.MENSAGENS[erro.codigo] || erro.paraGente();
  },

  async enviar(arquivos) {
    if (!arquivos.length || document.getElementById('holArquivo').disabled) return;
    await Importacao.enviarEmFila(ImportacaoHolerite, arquivos);
  },

  receber(leituras, manter) {
    const decididas = Importacao.decisoesNaTela(ImportacaoHolerite.itens, manter,
      ['descricao', 'sentido', 'categoriaId', 'categoria', 'meioId', 'meio', 'marcado']);
    ImportacaoHolerite.contaId = String(leituras[0].contaId);
    ImportacaoHolerite.documentos = [...leituras].sort((a, b) =>
      a.dataPagamento.localeCompare(b.dataPagamento) || a.liquido - b.liquido);
    ImportacaoHolerite.itens = ImportacaoHolerite.documentos.flatMap((documento) =>
      documento.itens.map((item) => {
        const id = `${documento.documento}-${item.linha}`;
        return {
          ...item,
          id,
          documentoId: documento.documentoId,
          documento: documento.documento,
          dataPagamento: documento.dataPagamento,
          referencia: documento.referencia,
          descricaoOriginal: item.descricao,
          marcado: false,
          sentido: '',
          categoriaId: '',
          categoria: '',
          meioId: '',
          meio: '',
          ...decididas(id),
        };
      }));
    ImportacaoHolerite.lancado = Importacao.resolvidasNaConta(leituras, (linha) => linha.destino !== 'IGNORADA');
    ImportacaoHolerite.ignorado = Importacao.resolvidasNaConta(leituras, (linha) => linha.destino === 'IGNORADA');
    ImportacaoHolerite.desenharLeitura();
  },

  desenharLeitura() {
    const documentos = ImportacaoHolerite.documentos;
    const conta = ImportacaoHolerite.conta();
    const primeiro = documentos[0];
    const ultimo = documentos[documentos.length - 1];
    document.getElementById('holLeitura').classList.remove('hidden');
    document.getElementById('pagResumo').innerHTML = [
      `CONTA <b>${Formato.texto(conta ? conta.nome : '—')}</b>`,
      ...(documentos.length === 1 ? [
        `REFERÊNCIA <b>${Formato.texto(primeiro.referencia)}</b>`,
        `PAGO EM <b>${Formato.dia(primeiro.dataPagamento)}</b>`,
        `VENCIMENTOS <b>${Formato.dinheiro(primeiro.totalVencimentos)}</b>`,
        `DESCONTOS <b>${Formato.dinheiro(primeiro.totalDescontos)}</b>`,
        `LÍQUIDO <b>${Formato.dinheiro(primeiro.liquido)}</b>`,
      ] : [
        `HOLERITES <b>${documentos.length}</b>`,
        `PAGOS DE <b>${Formato.dia(primeiro.dataPagamento)}</b> A <b>${Formato.dia(ultimo.dataPagamento)}</b>`,
        `LÍQUIDO <b>${Formato.dinheiro(documentos.reduce((s, d) => s + d.liquido, 0))}</b>`,
      ]),
    ].join(' · ');

    ImportacaoHolerite.desenharGrid();
    ImportacaoHolerite.desenharBarra();
    ImportacaoHolerite.desenharRodape();
  },

  grupos() {
    const grupos = new Map();
    ImportacaoHolerite.itens.forEach((item) => {
      if (!grupos.has(item.codigo)) {
        grupos.set(item.codigo, { chave: item.codigo, nome: item.descricao, itens: [] });
      }
      grupos.get(item.codigo).itens.push(item);
    });
    return [...grupos.values()];
  },

  desenharGrid() {
    const alvo = document.getElementById('holGrid');
    const itens = ImportacaoHolerite.itens;

    if (!itens.length) {
      alvo.innerHTML = `
        <div class="vazio"><b>Nada pendente.</b> Todas as linhas ${
  ImportacaoHolerite.documentos.length === 1 ? 'deste holerite' : 'destes holerites'} estão resolvidas.</div>`;
      return;
    }

    alvo.innerHTML = `
      <div class="imp-linha cabeca">
        <span></span>
        <input type="checkbox" data-acao="todas" aria-label="Marcar todas as linhas">
        <span class="tele">VERBA <i>— ABRA PARA VER E EDITAR CADA LINHA</i></span>
        <span class="tele col-data">LINHAS</span>
        <span class="tele" style="text-align:right">VALOR</span>
      </div>
      ${ImportacaoHolerite.grupos().map(ImportacaoHolerite.grupo).join('')}`;
    ImportacaoHolerite.refletirMarcas();
  },

  grupo(grupo) {
    const { itens } = grupo;
    const aberto = ImportacaoHolerite.abertos.has(grupo.chave);
    const entrada = itens.every((item) => item.sentido === 'ENTRADA');
    const n = itens.length;
    return `
      <div class="imp-linha imp-cabeca-grupo${entrada ? ' credito' : ''}"
           data-grupo="${Formato.texto(grupo.chave)}">
        ${Importacao.bolinha(Importacao.situacaoDoGrupo(itens))}
        <input type="checkbox" data-acao="marcar-grupo" aria-label="Marcar a verba ${Formato.texto(grupo.chave)} ${Formato.texto(grupo.nome)}">
        <div>
          <button class="imp-abre" type="button" data-acao="abrir" aria-expanded="${aberto}">
            <span class="seta">${aberto ? '▾' : '▸'}</span> <span class="tele">${Formato.texto(grupo.chave)}</span>
            <span class="imp-desc">${Formato.texto(grupo.nome)}</span>
            <span class="tele so-celular">× ${n}</span></button>
          ${ImportacaoHolerite.classeDoGrupo(itens)}
        </div>
        <span class="d">${n} ${n > 1 ? 'linhas' : 'linha'}</span>
        <span class="v${entrada ? ' pos' : ''}">${Formato.dinheiro(Importacao.soma(itens))}</span>
      </div>
      ${aberto ? `<div class="imp-filhas">${itens.map(ImportacaoHolerite.linha).join('')}</div>` : ''}`;
  },

  destino(item) {
    if (!item.categoriaId) return 'SEM CLASSIFICAÇÃO';
    return `${item.sentido === 'ENTRADA' ? 'ENTRADA' : 'SAÍDA'} → ${item.categoria} · ${item.meio}`;
  },

  classeDoGrupo(itens) {
    const destinos = new Map();
    itens.forEach((item) => {
      const destino = ImportacaoHolerite.destino(item);
      if (!destinos.has(destino)) destinos.set(destino, { item, n: 0 });
      destinos.get(destino).n += 1;
    });
    return [...destinos].map(([destino, { item, n }]) =>
      Importacao.classe(item, destinos.size > 1 ? `${n} × ${destino}` : destino)).join('');
  },

  linha(item) {
    const rotulo = `${Formato.texto(item.descricao)} pago em ${Formato.dia(item.dataPagamento)}`;
    return `
      <div class="imp-linha${item.sentido === 'ENTRADA' ? ' credito' : ''}" data-linha="${item.id}">
        ${Importacao.bolinha(Importacao.situacaoDoGrupo([item]))}
        <input type="checkbox" data-acao="marcar" aria-label="Marcar ${rotulo}">
        <div>
          <input type="text" maxlength="200" data-acao="descrever" value="${Formato.texto(item.descricao)}"
                 aria-label="Descrição de ${rotulo}">
          <span class="tele imp-sub so-celular">PAGO ${Formato.dia(item.dataPagamento)}</span>
          ${Importacao.classe(item, ImportacaoHolerite.destino(item))}
        </div>
        <span class="d">${Formato.dia(item.dataPagamento)}</span>
        <span class="v${item.sentido === 'ENTRADA' ? ' pos' : ''}">${Formato.dinheiro(item.valor)}</span>
      </div>`;
  },

  refletirMarcas() {
    const refletir = (caixa, itens) => {
      const marcados = itens.filter((item) => item.marcado).length;
      caixa.checked = marcados > 0 && marcados === itens.length;
      caixa.indeterminate = marcados > 0 && marcados < itens.length;
      caixa.closest('.imp-linha:not(.cabeca)')?.classList.toggle('marcada', marcados > 0);
    };
    const grid = document.getElementById('holGrid');
    const todas = grid.querySelector('[data-acao="todas"]');
    if (!todas) return;
    refletir(todas, ImportacaoHolerite.itens);
    const grupos = ImportacaoHolerite.grupos();
    grid.querySelectorAll('[data-acao="marcar-grupo"]').forEach((caixa) => refletir(caixa,
      grupos.find((g) => g.chave === caixa.closest('[data-grupo]').dataset.grupo).itens));
    grid.querySelectorAll('[data-acao="marcar"]').forEach((caixa) =>
      refletir(caixa, [ImportacaoHolerite.itemDa(caixa)]));
  },

  prontos() {
    return ImportacaoHolerite.itens.filter((item) => item.categoriaId);
  },

  naoFecham() {
    const prontos = ImportacaoHolerite.prontos();
    return ImportacaoHolerite.documentos.map((documento) => {
      const somaDo = (sentido) =>
        Importacao.soma(documento.resolvidas.filter((linha) =>
          linha.lancamentos.some((feito) => feito.sentido === sentido)))
        + Importacao.soma(prontos.filter((item) =>
          item.documento === documento.documento && item.sentido === sentido));
      return { documento, entradas: somaDo('ENTRADA'), saidas: somaDo('SAIDA') };
    }).filter(({ documento, entradas, saidas }) =>
      entradas > documento.totalVencimentos || saidas > documento.totalDescontos);
  },

  desenharRodape() {
    const alvo = document.getElementById('holRodape');
    const prontos = ImportacaoHolerite.prontos();
    const falta = ImportacaoHolerite.itens.filter((item) => !item.categoriaId);
    const total = ImportacaoHolerite.documentos.reduce((soma, documento) =>
      soma + documento.totalVencimentos + documento.totalDescontos, 0);
    const entradas = Importacao.soma(prontos.filter((item) => item.sentido === 'ENTRADA'));
    const saidas = Importacao.soma(prontos.filter((item) => item.sentido === 'SAIDA'));
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    const naoFecham = ImportacaoHolerite.naoFecham();
    const n = prontos.length;
    const semDescricao = prontos.some((item) => !item.descricao.trim());
    const pode = n > 0 && !semDescricao && !naoFecham.length && !ImportacaoHolerite.ocupado;
    const quantos = `${n} LANÇAMENTO${n === 1 ? '' : 'S'}`;
    let dica = 'Só aqui algo vira lançamento. Linha sem classificação continua pendente.';
    if (naoFecham.length) dica = 'Corrija o sentido antes de lançar: algum holerite não fecha.';
    else if (semDescricao) dica = 'Toda linha classificada precisa de descrição.';
    else if (!n) dica = 'Classifique ao menos uma linha.';

    const conferencia = naoFecham.length ? `
      <div class="aviso err mt18">
        <b>${naoFecham.length === 1 ? 'Um holerite não fecha' : `${naoFecham.length} holerites não fecham`}.</b>
        A entrada não pode passar dos vencimentos, nem a saída dos descontos:
        ${naoFecham.map(({ documento, entradas, saidas }) => `
          <span class="tele" style="display:block;margin-top:6px">PAGO ${Formato.dia(documento.dataPagamento)} · REF ${
            Formato.texto(documento.referencia)} · ${
            entradas > documento.totalVencimentos
              ? `ENTRADA ${Formato.dinheiro(entradas)} &gt; VENCIMENTOS ${Formato.dinheiro(documento.totalVencimentos)}`
              : `SAÍDA ${Formato.dinheiro(saidas)} &gt; DESCONTOS ${Formato.dinheiro(documento.totalDescontos)}`}</span>`).join('')}
      </div>` : '';

    const acao = ImportacaoHolerite.confirmandoLancar && pode
      ? `<div class="confirma">
          <span class="tele">${quantos} · ${Formato.dinheiro(entradas)} ENTRADA · ${Formato.dinheiro(saidas)} SAÍDA${
            falta.length ? ` · ${falta.length} SEM CLASSIFICAÇÃO ${falta.length > 1 ? 'CONTINUAM' : 'CONTINUA'} PENDENTE${falta.length > 1 ? 'S' : ''}` : ''}. CONFIRMA?</span>
          <button class="btn sm primary" type="button" data-acao="lancar-confirmado">Confirmar</button>
          <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
        </div>`
      : `<button class="btn primary" type="button" data-acao="lancar" ${pode ? '' : 'disabled'}>${
          ImportacaoHolerite.ocupado ? 'Lançando…' : `Lançar (${n})`}</button>
         <p class="dica">${dica}</p>`;

    alvo.innerHTML = `
      ${conferencia}
      <div class="imp-rodape cinco">
        ${numero('Total das linhas', total, '', 'VENCIMENTOS + DESCONTOS')}
        ${numero('Lançado', ImportacaoHolerite.lancado, 'lm', 'JÁ VIROU LANÇAMENTO')}
        ${numero('Classificado', entradas + saidas, n ? 'cy' : '', n
          ? `${Formato.dinheiro(entradas)} ENTRA · ${Formato.dinheiro(saidas)} SAI` : 'PRONTO PARA LANÇAR')}
        ${numero('Ignorado', ImportacaoHolerite.ignorado, '', 'NÃO SERÁ LANÇADO')}
        ${numero('Falta', Importacao.soma(falta), falta.length ? 'ac' : '', falta.length ? 'SEM CLASSIFICAÇÃO' : 'NADA SEM CLASSIFICAÇÃO')}
      </div>
      ${ImportacaoHolerite.itens.length ? `<div class="imp-barra imp-efetivar">${acao}</div>` : ''}`;
  },

  opcoesDeMeio() {
    const meios = ImportacaoHolerite.meiosDaConta(ImportacaoHolerite.contaId);
    if (!meios.some((m) => String(m.id) === ImportacaoHolerite.meioId)) ImportacaoHolerite.meioId = '';
    if (!ImportacaoHolerite.meioId && meios.length === 1) ImportacaoHolerite.meioId = String(meios[0].id);
    if (!ImportacaoHolerite.meioId && ImportacaoHolerite.sentido === 'SAIDA') {
      const folha = meios.find((m) => m.tipo === 'DESCONTO_EM_FOLHA');
      if (folha) ImportacaoHolerite.meioId = String(folha.id);
    }
    return meios.map((m) => `<option value="${m.id}">${
      Formato.texto(ImportacaoHolerite.nomeDoMeio(m))}</option>`).join('');
  },

  nomeDoMeio(meio) {
    return meio.nome || Contas.ROTULO_DE_MEIO[meio.tipo] || meio.tipo;
  },

  desenharBarra() {
    const alvo = document.getElementById('holBarra');
    const marcados = ImportacaoHolerite.itens.filter((item) => item.marcado);
    const n = marcados.length;

    if (!ImportacaoHolerite.itens.length) {
      alvo.innerHTML = '';
      return;
    }

    const { sentido } = ImportacaoHolerite;
    const opcoes = sentido ? Importacao.opcoesDeCategoria(sentido) : { ids: [], html: '' };
    if (!opcoes.ids.includes(ImportacaoHolerite.categoriaId)) ImportacaoHolerite.categoriaId = '';
    const meios = ImportacaoHolerite.opcoesDeMeio();
    const nomeDoSentido = sentido === 'ENTRADA' ? 'entrada' : 'saída';

    const livre = !ImportacaoHolerite.ocupado;
    const podeClassificar = n > 0 && sentido !== '' && ImportacaoHolerite.categoriaId !== ''
      && ImportacaoHolerite.meioId !== '' && livre;

    let dica = '';
    if (sentido && !opcoes.ids.length) {
      dica = `Nenhuma categoria de <b>${nomeDoSentido}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;
    } else if (!meios) {
      dica = 'A conta deste holerite está inativa ou sem meio ativo: ative em <a href="#/cadastro">Cadastro → Contas e meios</a>.';
    } else if (!n) {
      dica = 'Marque as verbas que têm o mesmo sentido, categoria e meio. Nada é lançado agora.';
    } else if (!sentido) {
      dica = 'Diga se as marcadas são entrada ou saída: o holerite não diz.';
    }

    alvo.innerHTML = `
      <div class="imp-barra">
        <div class="field">
          <label for="holSentido">Sentido <i>— das marcadas</i></label>
          <select id="holSentido" data-acao="sentido">
            <option value="">— entrada ou saída —</option>
            <option value="ENTRADA">Entrada</option>
            <option value="SAIDA">Saída</option>
          </select>
        </div>
        <div class="field">
          <label for="holCategoria">Categoria${sentido ? ` <i>— de ${nomeDoSentido}</i>` : ''}</label>
          <select id="holCategoria" data-acao="categoria" ${opcoes.ids.length ? '' : 'disabled'}>
            <option value="">— escolha a categoria —</option>${opcoes.html}
          </select>
        </div>
        <div class="field">
          <label for="holMeio">Meio</label>
          <select id="holMeio" data-acao="meio">
            <option value="">— escolha o meio —</option>${meios}
          </select>
        </div>
        <button class="btn" type="button" data-acao="classificar" ${podeClassificar ? '' : 'disabled'}>Classificar (${n})</button>
        <button class="btn ghost" type="button" data-acao="ignorar" ${n && livre ? '' : 'disabled'}>Ignorar (${n})</button>
        <button class="btn ghost" type="button" data-acao="desfazer" ${n && livre ? '' : 'disabled'}>Desfazer (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('holSentido').value = sentido;
    document.getElementById('holCategoria').value = ImportacaoHolerite.categoriaId;
    document.getElementById('holMeio').value = ImportacaoHolerite.meioId;
  },

  itemDa(elemento) {
    const { linha } = elemento.closest('[data-linha]').dataset;
    return ImportacaoHolerite.itens.find((item) => item.id === linha);
  },

  decidir(decisao) {
    ImportacaoHolerite.itens.filter((item) => item.marcado).forEach((item) => {
      Object.assign(item, {
        sentido: '', categoriaId: '', categoria: '', meioId: '', meio: '', ...decisao,
      });
      item.marcado = false;
    });
    ImportacaoHolerite.limparBarra();
    ImportacaoHolerite.confirmandoLancar = false;
    Importacao.avisar('');
    ImportacaoHolerite.desenharLeitura();
  },

  classificar() {
    const meio = Importacao.meios.find((m) => String(m.id) === ImportacaoHolerite.meioId);
    ImportacaoHolerite.decidir({
      sentido: ImportacaoHolerite.sentido,
      categoriaId: ImportacaoHolerite.categoriaId,
      categoria: Importacao.nomeDaCategoria(ImportacaoHolerite.categoriaId),
      meioId: ImportacaoHolerite.meioId,
      meio: meio ? ImportacaoHolerite.nomeDoMeio(meio) : '',
    });
  },

  async lancar() {
    const prontos = ImportacaoHolerite.prontos();
    if (!prontos.length || ImportacaoHolerite.naoFecham().length) return;

    ImportacaoHolerite.confirmandoLancar = false;
    ImportacaoHolerite.ocupado = true;
    Importacao.avisar('');
    ImportacaoHolerite.desenharBarra();
    ImportacaoHolerite.desenharRodape();

    let recado;
    try {
      await API.lancarItensDeHolerite(Contexto.ambiente.id, {
        itens: prontos.map((item) => ({
          documento: item.documento,
          linha: item.linha,
          descricao: item.descricao.trim(),
          valor: item.valor,
          sentido: item.sentido,
          categoriaId: Number(item.categoriaId),
          meioId: Number(item.meioId),
        })),
      });
      const n = prontos.length;
      const holerites = new Set(prontos.map((item) => item.documento)).size;
      recado = [`${n} lançamento${n > 1 ? 's' : ''} de ${holerites} holerite${holerites > 1 ? 's' : ''}.`, 'ok'];
    } catch (erro) {
      if (tratarFalha(erro)) return;
      recado = [ImportacaoHolerite.falha(erro)];
    } finally {
      ImportacaoHolerite.ocupado = false;
    }
    await Importacao.atualizar();
    Importacao.avisar(...recado);
  },

  marcar(itens, marcado) {
    itens.forEach((item) => { item.marcado = marcado; });
    ImportacaoHolerite.refletirMarcas();
    ImportacaoHolerite.desenharBarra();
  },

  ligarOuvintes() {
    document.getElementById('holConta').addEventListener('change', (evento) => {
      ImportacaoHolerite.contaId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('holArquivo').addEventListener('change', (evento) => {
      ImportacaoHolerite.enviar([...evento.target.files]);
    });

    const envio = document.getElementById('holEnvio');
    envio.addEventListener('dragover', (evento) => {
      evento.preventDefault();
      if (!document.getElementById('holArquivo').disabled) envio.classList.add('sobre');
    });
    envio.addEventListener('dragleave', () => envio.classList.remove('sobre'));
    envio.addEventListener('drop', (evento) => {
      evento.preventDefault();
      envio.classList.remove('sobre');
      ImportacaoHolerite.enviar([...evento.dataTransfer.files]);
    });

    const leitura = document.getElementById('holLeitura');

    leitura.addEventListener('change', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'todas') {
        ImportacaoHolerite.marcar(ImportacaoHolerite.itens, evento.target.checked);
      } else if (acao === 'marcar-grupo') {
        const { grupo } = evento.target.closest('[data-grupo]').dataset;
        ImportacaoHolerite.marcar(ImportacaoHolerite.grupos().find((g) => g.chave === grupo).itens,
          evento.target.checked);
      } else if (acao === 'marcar') {
        ImportacaoHolerite.marcar([ImportacaoHolerite.itemDa(evento.target)], evento.target.checked);
      } else if (acao === 'sentido' || acao === 'categoria' || acao === 'meio') {
        const campo = { sentido: 'sentido', categoria: 'categoriaId', meio: 'meioId' }[acao];
        ImportacaoHolerite[campo] = evento.target.value;
        if (acao === 'sentido') ImportacaoHolerite.meioId = '';
        const { id } = evento.target;
        ImportacaoHolerite.desenharBarra();
        document.getElementById(id).focus();
      }
    });

    leitura.addEventListener('input', (evento) => {
      if (evento.target.dataset.acao !== 'descrever') return;
      ImportacaoHolerite.itemDa(evento.target).descricao = evento.target.value;
      ImportacaoHolerite.desenharRodape();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled) return;
      const acao = botao.dataset.acao;
      if (acao === 'abrir') {
        const { grupo } = botao.closest('[data-grupo]').dataset;
        if (!ImportacaoHolerite.abertos.delete(grupo)) ImportacaoHolerite.abertos.add(grupo);
        ImportacaoHolerite.desenharGrid();
        [...document.querySelectorAll('#holGrid [data-grupo]')]
          .find((linha) => linha.dataset.grupo === grupo).querySelector('.imp-abre').focus();
      } else if (acao === 'classificar') {
        ImportacaoHolerite.classificar();
      } else if (acao === 'ignorar') {
        await Importacao.ignorarMarcadas(ImportacaoHolerite);
      } else if (acao === 'desfazer') {
        ImportacaoHolerite.decidir({});
      } else if (acao === 'lancar') {
        ImportacaoHolerite.confirmandoLancar = true;
        ImportacaoHolerite.desenharRodape();
      } else if (acao === 'lancar-confirmado') {
        await ImportacaoHolerite.lancar();
      } else if (acao === 'cancelar') {
        ImportacaoHolerite.confirmandoLancar = false;
        ImportacaoHolerite.desenharRodape();
      }
    });
  },
};
