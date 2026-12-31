const Importacao = {
  TAMANHO_MAXIMO: 2 * 1024 * 1024,
  ABAS: {
    holerite: { nome: 'Holerite', titulo: 'Enviar holerite', quantos: 'VÁRIOS HOLERITES DE UMA VEZ' },
    boleto: { nome: 'Boleto', titulo: 'Enviar boleto de condomínio · Neon', quantos: 'VÁRIOS BOLETOS DE UMA VEZ' },
    fatura: { nome: 'Fatura', titulo: 'Enviar fatura de cartão · OFX', quantos: 'UM ARQUIVO POR ENVIO' },
    extrato: { nome: 'Extrato', titulo: 'Enviar extrato de conta · OFX', quantos: 'UM ARQUIVO POR ENVIO' },
  },
  ESTADOS_DO_ARQUIVO: {
    LENDO: () => ['', 'NA FILA'],
    LIDO: ({ documento }) => ['ok', `LIDO · ${documento.itens.length} PENDENTE${documento.itens.length > 1 ? 'S' : ''}`],
    RESOLVIDO: () => ['', 'JÁ RESOLVIDO POR INTEIRO'],
    REPETIDO: () => ['', 'REPETIDO NESTE ENVIO · CONTA UMA VEZ SÓ'],
    RECUSADO: (arquivo) => ['ruim', arquivo.motivo],
  },
  FILA: {
    prefixo: 'imp',
    ler: (arquivo) => API.lerDocumento(Contexto.ambiente.id, {
      tipo: 'BOLETO_CONDOMINIO_NEON', contaId: Importacao.meio().contaId, arquivo,
    }),
    falha: (erro) => erro.paraGente(),
    dados: (documento) => `VENCE ${Formato.dia(documento.vencimento)} · ${Formato.dinheiro(documento.valor)}`,
  },

  contas: [],
  meios: [],
  arvore: [],
  aba: 'holerite',
  pagina: null,
  recado: null,
  saida: '',
  vez: 0,
  meioId: '',
  arquivos: [],
  documentos: [],
  itens: [],
  abertos: new Set(),
  lancado: 0,
  ignorado: 0,
  categoriaId: '',
  confirmandoLancar: false,
  ocupado: false,
  ligado: false,

  async montar(aba, consulta) {
    if (!consulta) {
      await Importacao.atualizar();
      return;
    }
    if (!Importacao.ligado) {
      Importacao.ligarOuvintes();
      ImportacaoQuadros.ligarOuvintes();
      Importacao.ligado = true;
    }
    Importacao.vez += 1;
    const { vez } = Importacao;
    Importacao.aba = Importacao.ABAS[aba] ? aba : 'holerite';
    Importacao.pagina = null;
    Importacao.saida = '';
    ImportacaoQuadros.confirmandoRemover = false;
    document.querySelectorAll('#abasImportacao .aba').forEach((botao) =>
      botao.classList.toggle('on', botao.dataset.aba === Importacao.aba));
    Importacao.desenharSaida();
    Importacao.recomecar();
    ImportacaoHolerite.zerar();
    ImportacaoFaturaOfx.zerar();
    ImportacaoExtratoOfx.zerar();

    const soLeitura = Contexto.ambiente.papel === 'LEITOR';
    document.getElementById('impSoLeitura').classList.toggle('hidden', !soLeitura);
    document.getElementById('abasImportacao').classList.toggle('hidden', soLeitura);
    Importacao.mostrar(!soLeitura && !Importacao.pedePagina(consulta), false);
    if (soLeitura) return;

    try {
      const [contas, meios, arvore] = await Promise.all([
        API.listarContas(Contexto.ambiente.id),
        API.listarMeios(Contexto.ambiente.id),
        API.arvoreDeCategorias(Contexto.ambiente.id),
        ImportacaoQuadros.carregar(),
      ]);
      Importacao.contas = contas.itens;
      Importacao.meios = meios.itens;
      Importacao.arvore = arvore.itens.filter((raiz) => !raiz.sistema);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
      return;
    }
    if (vez !== Importacao.vez) return;

    Importacao.pagina = Importacao.lerPagina(consulta);
    if (Importacao.pagina) await Importacao.abrirPagina(false);
    else Importacao.desenharInicio();
    if (Importacao.recado && vez === Importacao.vez) {
      Importacao.avisar(Importacao.recado.mensagem, Importacao.recado.tom);
      Importacao.recado = null;
    }
  },

  pedePagina(consulta) {
    return consulta.has('documento') || consulta.has('pendentes');
  },

  lerPagina(consulta) {
    const { aba } = Importacao;
    if (consulta.has('documento')) {
      const id = Number(consulta.get('documento'));
      if (ImportacaoQuadros.daAba(aba).some((documento) => documento.id === id)) {
        return { ids: [id], juntos: false };
      }
      Importacao.recado = { mensagem: 'Este arquivo não está mais na lista.', tom: 'info' };
    } else if (consulta.has('pendentes') && ImportacaoQuadros.juntaPendentes(aba)) {
      const ids = ImportacaoQuadros.pendentesDaConta(aba, Number(consulta.get('pendentes')))
        .map((documento) => documento.id);
      if (ids.length) return { ids, juntos: ids.length > 1 };
    }
    return null;
  },

  telaDaAba() {
    return {
      holerite: ImportacaoHolerite,
      boleto: Importacao,
      fatura: ImportacaoFaturaOfx,
      extrato: ImportacaoExtratoOfx,
    }[Importacao.aba];
  },

  mostrar(inicio, pagina) {
    document.getElementById('impDocumento').classList.toggle('hidden', !inicio);
    document.getElementById('impQuadros').classList.toggle('hidden', !inicio);
    document.getElementById('impPagina').classList.toggle('hidden', !pagina);
    if (!pagina) {
      ['impLeitura', 'holLeitura', 'ofxLeitura', 'extLeitura', 'impResolvidas'].forEach((id) =>
        document.getElementById(id).classList.add('hidden'));
    }
  },

  desenharInicio() {
    Importacao.mostrar(true, false);
    Importacao.desenharEtapas();
    ImportacaoQuadros.desenhar();
  },

  async abrirPagina(manter) {
    const { aba, pagina, vez } = Importacao;
    let leituras;
    try {
      leituras = await Promise.all(pagina.ids.map((id) =>
        API.reabrirLeitura(Contexto.ambiente.id, aba, id)));
      if (vez !== Importacao.vez) return;
      await Importacao.telaDaAba().receber(leituras, manter);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      if (vez !== Importacao.vez) return;
      Importacao.pagina = null;
      Importacao.desenharInicio();
      Importacao.avisar(erro.paraGente());
      return;
    }
    if (vez !== Importacao.vez) return;
    Importacao.mostrar(false, true);
    ImportacaoQuadros.desenharPagina(leituras);
  },

  async atualizar() {
    if (Contexto.ambiente.papel === 'LEITOR') return;
    const { vez } = Importacao;
    try {
      await ImportacaoQuadros.carregar();
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
      return;
    }
    if (vez !== Importacao.vez) return;
    Importacao.saida = '';
    Importacao.desenharSaida();
    if (Importacao.pagina) await Importacao.abrirPagina(true);
    else ImportacaoQuadros.desenhar();
  },

  abrirDocumento(documentoId) {
    window.location.hash = `#/importacao/${Importacao.aba}?documento=${documentoId}`;
  },

  recomecar() {
    Importacao.arquivos = [];
    Importacao.documentos = [];
    Importacao.itens = [];
    Importacao.abertos = new Set();
    Importacao.lancado = 0;
    Importacao.ignorado = 0;
    Importacao.categoriaId = '';
    Importacao.confirmandoLancar = false;
    document.getElementById('impArquivo').value = '';
    Importacao.desenharFila(Importacao);
    Importacao.avisar('');
  },

  ocupada() {
    return Importacao.ocupado || ImportacaoHolerite.ocupado
      || ImportacaoFaturaOfx.ocupado || ImportacaoExtratoOfx.ocupado;
  },

  naoLancadas() {
    return [...Importacao.itens, ...ImportacaoHolerite.itens].filter((item) =>
      item.categoriaId || item.descricao !== item.descricaoOriginal).length;
  },

  seguraSaida(rota) {
    if (Importacao.ocupada()) {
      Importacao.avisar('Espere este passo terminar para sair daqui.', 'info');
      return true;
    }
    if (!Importacao.naoLancadas()) return false;
    Importacao.saida = rota;
    Importacao.desenharSaida();
    document.getElementById('impSaida').scrollIntoView({ block: 'center' });
    document.querySelector('#impSaida [data-acao="ficar"]').focus();
    return true;
  },

  desenharSaida() {
    const n = Importacao.naoLancadas();
    document.getElementById('impSaida').innerHTML = Importacao.saida ? `
      <div class="aviso err imp-pergunta">
        <span><b>${n > 1 ? `${n} linhas alteradas ainda não foram lançadas` : '1 linha alterada ainda não foi lançada'}.</b>
          Se você sair, a classificação feita aqui se perde e ${n > 1 ? 'elas continuam pendentes' : 'ela continua pendente'}.</span>
        <button class="btn sm" type="button" data-acao="ficar">Ficar</button>
        <button class="btn sm danger" type="button" data-acao="sair">Sair sem lançar</button>
      </div>` : '';
  },

  meio() {
    return Importacao.meios.find((m) => String(m.id) === Importacao.meioId);
  },

  contasComBoleto() {
    return Importacao.meios
      .filter((meio) => meio.tipo === 'BOLETO' && !meio.inativo)
      .filter((meio) => {
        const conta = Importacao.contas.find((c) => c.id === meio.contaId);
        return conta && !conta.inativa;
      });
  },

  desenharEtapas() {
    const proprias = {
      holerite: ImportacaoHolerite,
      fatura: ImportacaoFaturaOfx,
      extrato: ImportacaoExtratoOfx,
    };
    const propria = proprias[Importacao.aba];
    const { titulo, quantos } = Importacao.ABAS[Importacao.aba];
    document.getElementById('impEnvioDe').textContent = titulo;
    document.getElementById('impQuantos').textContent = quantos;
    Object.values(proprias).filter((tela) => tela !== propria).forEach((tela) => tela.esconder());
    if (propria) {
      document.getElementById('impCampoConta').classList.add('hidden');
      document.getElementById('impEnvio').classList.add('hidden');
      propria.desenharEtapas();
      return;
    }

    const boletos = Importacao.contasComBoleto();
    if (!boletos.some((m) => String(m.id) === Importacao.meioId)) Importacao.meioId = '';
    if (boletos.length === 1) Importacao.meioId = String(boletos[0].id);

    document.getElementById('impCampoConta').classList.remove('hidden');
    document.getElementById('impSemConta').classList.toggle('hidden', boletos.length > 0);

    const conta = document.getElementById('impConta');
    conta.classList.toggle('hidden', !boletos.length);
    conta.innerHTML = (boletos.length > 1 ? '<option value="">— escolha a conta —</option>' : '')
      + boletos.map((m) => `<option value="${m.id}">${
        Formato.texto(Contas.identidadeDoMeio(m, Importacao.contas))}</option>`).join('');
    conta.value = Importacao.meioId;
    conta.disabled = Importacao.ocupado;

    const pronto = Boolean(Importacao.meioId) && !Importacao.ocupado;
    const envio = document.getElementById('impEnvio');
    envio.classList.remove('hidden');
    envio.classList.toggle('lendo', Importacao.ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('impArquivo').disabled = !pronto;

    const lidos = Importacao.arquivos.filter((a) => a.estado !== 'LENDO').length;
    document.getElementById('impEnvioTitulo').textContent = Importacao.ocupado
      ? `Lendo ${Math.min(lidos + 1, Importacao.arquivos.length)} de ${Importacao.arquivos.length}…`
      : '2 · Solte os PDFs aqui, ou clique para escolher';
    let dica = 'UM OU VÁRIOS · SÓ PDF DIGITAL, BAIXADO DO SITE OU DO APP DA ADMINISTRADORA';
    if (Importacao.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!Importacao.meioId) dica = 'ESCOLHA A CONTA ANTES';
    document.getElementById('impEnvioDica').textContent = dica;
  },

  async enviar(arquivos) {
    if (!arquivos.length || document.getElementById('impArquivo').disabled) return;
    await Importacao.enviarEmFila(Importacao, arquivos);
  },

  async enviarEmFila(tela, arquivos) {
    const { vez } = Importacao;
    const fila = arquivos.map((arquivo) => ({
      arquivo, nome: arquivo.name, estado: 'LENDO', motivo: '', documento: null,
    }));
    tela.arquivos = fila;
    tela.ocupado = true;
    Importacao.avisar('');

    const lidos = [];
    for (const entrada of fila) {
      if (vez !== Importacao.vez) break;
      Importacao.desenharEtapas();
      Importacao.desenharFila(tela);
      try {
        await Importacao.lerDaFila(tela, entrada, lidos);
      } catch (erro) {
        if (tratarFalha(erro)) {
          tela.ocupado = false;
          return;
        }
        entrada.estado = 'RECUSADO';
        entrada.motivo = tela.FILA.falha(erro);
      }
    }

    tela.ocupado = false;
    document.getElementById(`${tela.FILA.prefixo}Arquivo`).value = '';
    Importacao.desenharEtapas();
    if (vez === Importacao.vez && fila.length === 1 && lidos.length === 1) {
      Importacao.abrirDocumento(lidos[0].documentoId);
      return;
    }
    Importacao.desenharFila(tela);
    await Importacao.atualizar();
  },

  async lerDaFila(tela, entrada, lidos) {
    const { arquivo } = entrada;
    if (arquivo.size === 0 || arquivo.size > Importacao.TAMANHO_MAXIMO) {
      entrada.estado = 'RECUSADO';
      entrada.motivo = API.MENSAGENS.ARQUIVO_INVALIDO;
      return;
    }
    const leitura = await tela.FILA.ler(arquivo);
    entrada.documento = leitura;
    if (lidos.some((lido) => lido.documentoId === leitura.documentoId)) {
      entrada.estado = 'REPETIDO';
      return;
    }
    entrada.estado = leitura.itens.length ? 'LIDO' : 'RESOLVIDO';
    lidos.push(leitura);
  },

  desenharFila(tela) {
    const { arquivos } = tela;
    const recusados = arquivos.filter((a) => a.estado === 'RECUSADO').length;
    const n = arquivos.length;
    document.getElementById(`${tela.FILA.prefixo}Arquivos`).innerHTML = n ? `
      <details class="imp-arquivos mt18" ${recusados || tela.ocupado ? 'open' : ''}>
        <summary class="tele"><b>${n}</b> ARQUIVO${n > 1 ? 'S' : ''} NESTE ENVIO${
          recusados ? ` · <b class="ruim">${recusados} RECUSADO${recusados > 1 ? 'S' : ''}</b>` : ''}</summary>
        ${arquivos.map((a) => {
          const [tom, frase] = Importacao.ESTADOS_DO_ARQUIVO[a.estado](a);
          return `
            <div class="imp-arquivo">
              <span class="nome">${Formato.texto(a.nome)}</span>
              <span class="tele">${a.documento ? tela.FILA.dados(a.documento) : ''}</span>
              <span class="${a.estado === 'RECUSADO' ? '' : 'tele'} ${tom}">${Formato.texto(frase)}</span>
            </div>`;
        }).join('')}
      </details>` : '';
  },

  resolvidasNaConta(leituras, daConta) {
    return Importacao.soma(leituras.flatMap((leitura) => leitura.resolvidas).filter(daConta));
  },

  decisoesNaTela(itens, manter, campos) {
    const antes = new Map(manter ? itens.map((item) => [item.id, item]) : []);
    return (id) => {
      const item = antes.get(id);
      return item ? Object.fromEntries(campos.map((campo) => [campo, item[campo]])) : {};
    };
  },

  receber(leituras, manter) {
    const decididas = Importacao.decisoesNaTela(Importacao.itens, manter,
      ['descricao', 'categoriaId', 'categoria', 'marcado']);
    const { contaId } = leituras[0];
    const daConta = Importacao.contasComBoleto().filter((meio) => meio.contaId === contaId);
    if (!daConta.some((meio) => String(meio.id) === Importacao.meioId)) {
      Importacao.meioId = daConta.length ? String(daConta[0].id) : '';
    }
    Importacao.documentos = [...leituras].sort((a, b) => a.vencimento.localeCompare(b.vencimento));
    Importacao.itens = Importacao.documentos.flatMap((documento) => documento.itens.map((item) => {
      const id = `${documento.documento}-${item.linha}`;
      return {
        ...item,
        id,
        documentoId: documento.documentoId,
        documento: documento.documento,
        vencimento: documento.vencimento,
        competencia: documento.competencia,
        descricaoOriginal: item.descricao,
        marcado: false,
        categoriaId: '',
        categoria: '',
        ...decididas(id),
      };
    }));
    Importacao.lancado = Importacao.resolvidasNaConta(leituras, (linha) => linha.destino !== 'IGNORADA');
    Importacao.ignorado = Importacao.resolvidasNaConta(leituras, (linha) => linha.destino === 'IGNORADA');
    Importacao.desenharLeitura();
  },

  desenharLeitura() {
    const documentos = Importacao.documentos;
    document.getElementById('impLeitura').classList.remove('hidden');

    const conta = Importacao.contas.find((c) => c.id === documentos[0].contaId);
    const primeiro = documentos[0];
    const ultimo = documentos[documentos.length - 1];
    document.getElementById('pagResumo').innerHTML = [
      `CONTA <b>${Formato.texto(conta ? conta.nome : '—')}</b>`,
      ...(documentos.length === 1 ? [
        `VENCE <b>${Formato.dia(primeiro.vencimento)}</b>`,
        `COMPETÊNCIA <b>${Formato.texto(primeiro.competencia)}</b>`,
        `VALOR <b>${Formato.dinheiro(primeiro.valor)}</b>`,
      ] : [
        `BOLETOS <b>${documentos.length}</b>`,
        `COMPETÊNCIA <b>${Formato.texto(primeiro.competencia)}</b> A <b>${Formato.texto(ultimo.competencia)}</b>`,
      ]),
    ].join(' · ');

    Importacao.desenharGrid();
    Importacao.desenharBarra();
    Importacao.desenharRodape();
  },

  grupos() {
    const grupos = new Map();
    Importacao.itens.forEach((item) => {
      const chave = `${item.valor < 0 ? 'ENTRADA' : 'SAIDA'} ${item.grupo}`;
      if (!grupos.has(chave)) grupos.set(chave, { chave, nome: item.grupo, itens: [] });
      grupos.get(chave).itens.push(item);
    });
    return [...grupos.values()];
  },

  desenharGrid() {
    const alvo = document.getElementById('impGrid');
    const itens = Importacao.itens;

    if (!itens.length) {
      alvo.innerHTML = `
        <div class="vazio"><b>Nada pendente.</b> Todas as linhas ${
  Importacao.documentos.length === 1 ? 'deste boleto' : 'destes boletos'} estão resolvidas.</div>`;
      return;
    }

    alvo.innerHTML = `
      <div class="imp-linha cabeca">
        <span></span>
        <input type="checkbox" data-acao="todas" aria-label="Marcar todas as linhas">
        <span class="tele">GRUPO <i>— ABRA PARA VER E EDITAR CADA LINHA</i></span>
        <span class="tele col-data">LINHAS</span>
        <span class="tele" style="text-align:right">VALOR</span>
      </div>
      ${Importacao.grupos().map(Importacao.grupo).join('')}`;
    Importacao.refletirMarcas();
  },

  grupo(grupo) {
    const { itens } = grupo;
    const aberto = Importacao.abertos.has(grupo.chave);
    const credito = itens[0].valor < 0;
    const n = itens.length;
    return `
      <div class="imp-linha imp-cabeca-grupo${credito ? ' credito' : ''}"
           data-grupo="${Formato.texto(grupo.chave)}">
        ${Importacao.bolinha(Importacao.situacaoDoGrupo(itens))}
        <input type="checkbox" data-acao="marcar-grupo" aria-label="Marcar o grupo ${Formato.texto(grupo.nome)}">
        <div>
          <button class="imp-abre" type="button" data-acao="abrir" aria-expanded="${aberto}">
            <span class="seta">${aberto ? '▾' : '▸'}</span> <span class="imp-desc">${Formato.texto(grupo.nome)}</span>
            <span class="tele so-celular">× ${n}</span></button>
          ${Importacao.classeDoGrupo(itens)}
        </div>
        <span class="d">${n} ${n > 1 ? 'linhas' : 'linha'}</span>
        ${Importacao.valorDe(Importacao.soma(itens), credito)}
      </div>
      ${aberto ? `<div class="imp-filhas">${itens.map(Importacao.linha).join('')}</div>` : ''}`;
  },

  valorDe(centavos, credito) {
    return `<span class="v${credito ? ' pos' : ''}">${Formato.dinheiro(centavos)}${
      credito ? '<span class="tele" style="display:block">VIRA ENTRADA</span>' : ''}</span>`;
  },

  destino(item) {
    return item.categoria ? `→ ${item.categoria}` : 'SEM CATEGORIA';
  },

  classeDoGrupo(itens) {
    const destinos = new Map();
    itens.forEach((item) => {
      const destino = Importacao.destino(item);
      if (!destinos.has(destino)) destinos.set(destino, { item, n: 0 });
      destinos.get(destino).n += 1;
    });
    return [...destinos].map(([destino, { item, n }]) =>
      Importacao.classe(item, destinos.size > 1 ? `${n} × ${destino}` : destino)).join('');
  },

  SITUACOES: {
    LANCADA: 'Lançada',
    CLASSIFICADA: 'Classificada, falta lançar',
    PENDENTE: 'Pendente',
    IGNORADA: 'Ignorada',
  },

  bolinha(situacao) {
    const nome = Importacao.SITUACOES[situacao];
    return `<span class="bolinha ${situacao.toLowerCase()}" role="img" title="${nome}" aria-label="${nome}"></span>`;
  },

  legendaDasBolinhas() {
    return Object.entries(Importacao.SITUACOES).map(([situacao, nome]) =>
      `<span><i class="bolinha ${situacao.toLowerCase()}" aria-hidden="true"></i> ${nome.toUpperCase()}</span>`).join('');
  },

  situacaoDoGrupo(itens) {
    return itens.every((item) => item.categoriaId) ? 'CLASSIFICADA' : 'PENDENTE';
  },

  classe(item, frase) {
    return `<span class="tele imp-sub${item.categoria ? ' imp-classe' : ''}">${Formato.texto(frase)}</span>`;
  },

  linha(item) {
    const credito = item.valor < 0;
    const rotulo = `${Formato.texto(item.grupo)} de ${Formato.texto(item.competencia)}`;
    return `
      <div class="imp-linha${credito ? ' credito' : ''}" data-linha="${item.id}">
        ${Importacao.bolinha(Importacao.situacaoDoGrupo([item]))}
        <input type="checkbox" data-acao="marcar" aria-label="Marcar ${rotulo}">
        <div>
          <input type="text" maxlength="200" data-acao="descrever" value="${Formato.texto(item.descricao)}"
                 aria-label="Descrição de ${rotulo}">
          <span class="tele imp-sub so-celular">VENCE ${Formato.dia(item.vencimento)}</span>
          ${Importacao.classe(item, Importacao.destino(item))}
        </div>
        <span class="d">${Formato.dia(item.vencimento)}</span>
        ${Importacao.valorDe(item.valor, credito)}
      </div>`;
  },

  refletirMarcas() {
    const refletir = (caixa, itens) => {
      const marcados = itens.filter((item) => item.marcado).length;
      caixa.checked = marcados > 0 && marcados === itens.length;
      caixa.indeterminate = marcados > 0 && marcados < itens.length;
      caixa.closest('.imp-linha:not(.cabeca)')?.classList.toggle('marcada', marcados > 0);
    };
    const grid = document.getElementById('impGrid');
    refletir(grid.querySelector('[data-acao="todas"]'), Importacao.itens);
    const grupos = Importacao.grupos();
    grid.querySelectorAll('[data-acao="marcar-grupo"]').forEach((caixa) => refletir(caixa,
      grupos.find((g) => g.chave === caixa.closest('[data-grupo]').dataset.grupo).itens));
    grid.querySelectorAll('[data-acao="marcar"]').forEach((caixa) =>
      refletir(caixa, [Importacao.itemDa(caixa)]));
  },

  soma(itens) {
    return itens.reduce((total, item) => total + item.valor, 0);
  },

  desenharRodape() {
    const alvo = document.getElementById('impRodape');
    const prontos = Importacao.prontos();
    const falta = Importacao.itens.filter((item) => !item.categoriaId);
    const total = Importacao.documentos.reduce((soma, documento) => soma + documento.valor, 0);
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    const n = prontos.length;
    const semDescricao = prontos.some((item) => !item.descricao.trim());
    const pode = n > 0 && !semDescricao && Importacao.meioId !== '' && !Importacao.ocupado;
    const quantos = `${n} LANÇAMENTO${n === 1 ? '' : 'S'}`;
    let dica = 'Só aqui algo vira lançamento. Linha sem categoria continua pendente.';
    if (!Importacao.meioId) dica = 'A conta deste boleto está inativa ou sem o meio Boleto: ative em Cadastro → Contas e meios.';
    else if (semDescricao) dica = 'Toda linha classificada precisa de descrição.';
    else if (!n) dica = 'Classifique ao menos uma linha.';

    const acao = Importacao.confirmandoLancar && pode
      ? `<div class="confirma">
          <span class="tele">${quantos} · ${Formato.dinheiro(Importacao.soma(prontos))}${
            falta.length ? ` · ${falta.length} SEM CATEGORIA ${falta.length > 1 ? 'CONTINUAM' : 'CONTINUA'} PENDENTE${falta.length > 1 ? 'S' : ''}` : ''}. CONFIRMA?</span>
          <button class="btn sm primary" type="button" data-acao="lancar-confirmado">Confirmar</button>
          <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
        </div>`
      : `<button class="btn primary" type="button" data-acao="lancar" ${pode ? '' : 'disabled'}>${
          Importacao.ocupado ? 'Lançando…' : `Lançar (${n})`}</button>
         <p class="dica">${dica}</p>`;

    alvo.innerHTML = `
      <div class="imp-rodape cinco">
        ${numero(Importacao.documentos.length > 1 ? 'Total dos boletos' : 'Total do boleto', total, '', Importacao.documentos.length > 1 ? 'O QUE ELES COBRAM' : 'O QUE ELE COBRA')}
        ${numero('Lançado', Importacao.lancado, 'lm', 'JÁ VIROU LANÇAMENTO')}
        ${numero('Classificado', Importacao.soma(prontos), prontos.length ? 'cy' : '', 'PRONTO PARA LANÇAR')}
        ${numero('Ignorado', Importacao.ignorado, '', 'NÃO SERÁ LANÇADO')}
        ${numero('Falta', Importacao.soma(falta), falta.length ? 'ac' : '', falta.length ? 'SEM CATEGORIA' : 'NADA SEM CATEGORIA')}
      </div>
      ${Importacao.itens.length ? `<div class="imp-barra imp-efetivar">${acao}</div>` : ''}`;
  },

  prontos() {
    return Importacao.itens.filter((item) => item.categoriaId);
  },

  opcoesDeCategoria(sentido) {
    const raizes = Importacao.arvore.filter((raiz) =>
      raiz.sentido === sentido
      && !raiz.inativa
      && (raiz.escolhivel || raiz.filhas.some((f) => f.escolhivel)));

    const ids = [];
    const proprias = raizes.filter((raiz) => raiz.escolhivel).map((raiz) => {
      ids.push(String(raiz.id));
      return `<option value="${raiz.id}">${Formato.texto(raiz.nome)}</option>`;
    });
    const grupos = raizes.filter((raiz) => !raiz.escolhivel).map((raiz) => {
      const filhas = raiz.filhas.filter((f) => f.escolhivel);
      filhas.forEach((f) => ids.push(String(f.id)));
      return `<optgroup label="${Formato.texto(raiz.nome)}">`
        + filhas.map((f) => `<option value="${f.id}">${Formato.texto(f.nome)}</option>`).join('')
        + '</optgroup>';
    });

    return { ids, html: proprias.join('') + grupos.join('') };
  },

  desenharBarra() {
    const alvo = document.getElementById('impBarra');
    const marcados = Importacao.itens.filter((item) => item.marcado);
    const n = marcados.length;

    if (!Importacao.itens.length) {
      alvo.innerHTML = '';
      return;
    }

    const sentidos = new Set(marcados.map((item) => (item.valor < 0 ? 'ENTRADA' : 'SAIDA')));
    const misturado = sentidos.size > 1;
    const sentido = sentidos.size === 1 ? [...sentidos][0] : 'SAIDA';
    const opcoes = Importacao.opcoesDeCategoria(sentido);
    if (!opcoes.ids.includes(Importacao.categoriaId)) Importacao.categoriaId = '';

    const livre = !Importacao.ocupado;
    const podeClassificar = n > 0 && !misturado && Importacao.categoriaId !== '' && livre;

    let dica = '';
    if (misturado) {
      dica = 'Você marcou saída e entrada juntas. A categoria é de um sentido só: classifique cada sentido de uma vez.';
    } else if (!opcoes.ids.length) {
      dica = `Nenhuma categoria de <b>${sentido === 'SAIDA' ? 'saída' : 'entrada'}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;
    } else if (!n) {
      dica = 'Marque os grupos que vão para a mesma categoria. Nada é lançado agora.';
    }

    alvo.innerHTML = `
      <div class="imp-barra">
        <div class="field">
          <label for="impCategoria">Categoria <i>— de ${sentido === 'SAIDA' ? 'saída' : 'entrada'}, para as marcadas</i></label>
          <select id="impCategoria" data-acao="categoria" ${misturado || !n || !opcoes.ids.length ? 'disabled' : ''}>
            <option value="">— escolha a categoria —</option>${opcoes.html}
          </select>
        </div>
        <button class="btn" type="button" data-acao="classificar" ${podeClassificar ? '' : 'disabled'}>Classificar (${n})</button>
        <button class="btn ghost" type="button" data-acao="ignorar" ${n && livre ? '' : 'disabled'}>Ignorar (${n})</button>
        <button class="btn ghost" type="button" data-acao="desfazer" ${n && livre ? '' : 'disabled'}>Desfazer (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('impCategoria').value = Importacao.categoriaId;
  },

  itemDa(elemento) {
    const { linha } = elemento.closest('[data-linha]').dataset;
    return Importacao.itens.find((item) => item.id === linha);
  },

  nomeDaCategoria(id) {
    for (const raiz of Importacao.arvore) {
      if (String(raiz.id) === id) return raiz.nome;
      const filha = raiz.filhas.find((f) => String(f.id) === id);
      if (filha) return `${raiz.nome} › ${filha.nome}`;
    }
    return '';
  },

  decidir(decisao) {
    Importacao.itens.filter((item) => item.marcado).forEach((item) => {
      Object.assign(item, { categoriaId: '', categoria: '', ...decisao });
      item.marcado = false;
    });
    Importacao.categoriaId = '';
    Importacao.confirmandoLancar = false;
    Importacao.avisar('');
    Importacao.desenharLeitura();
  },

  async ignorarMarcadas(tela) {
    const porDocumento = new Map();
    tela.itens.filter((item) => item.marcado).forEach(({ documentoId, linha }) =>
      porDocumento.set(documentoId, [...(porDocumento.get(documentoId) || []), linha]));

    tela.ocupado = true;
    tela.confirmandoLancar = false;
    Importacao.avisar('');
    tela.desenharBarra();
    tela.desenharRodape();
    let falha = '';
    try {
      for (const [documentoId, linhas] of porDocumento) {
        await API.ignorarLinhasImportadas(Contexto.ambiente.id, documentoId, linhas, true);
      }
    } catch (erro) {
      if (tratarFalha(erro)) return;
      falha = tela.FILA.falha(erro);
    } finally {
      tela.ocupado = false;
    }
    await Importacao.atualizar();
    Importacao.avisar(falha);
  },

  async lancar() {
    const prontos = Importacao.prontos();
    if (!prontos.length) return;

    Importacao.confirmandoLancar = false;
    Importacao.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharBarra();
    Importacao.desenharRodape();

    let recado;
    try {
      await API.lancarItensImportados(Contexto.ambiente.id, {
        tipo: 'BOLETO_CONDOMINIO_NEON',
        meioId: Number(Importacao.meioId),
        itens: prontos.map((item) => ({
          documento: item.documento,
          linha: item.linha,
          descricao: item.descricao.trim(),
          valor: item.valor,
          categoriaId: Number(item.categoriaId),
        })),
      });
      const n = prontos.length;
      const boletos = new Set(prontos.map((item) => item.documento)).size;
      recado = [`${n} lançamento${n > 1 ? 's' : ''} de ${boletos} boleto${boletos > 1 ? 's' : ''}.`, 'ok'];
    } catch (erro) {
      if (tratarFalha(erro)) return;
      recado = [erro.paraGente()];
    } finally {
      Importacao.ocupado = false;
    }
    await Importacao.atualizar();
    Importacao.avisar(...recado);
  },

  marcar(itens, marcado) {
    itens.forEach((item) => { item.marcado = marcado; });
    Importacao.refletirMarcas();
    Importacao.desenharBarra();
  },

  pendente() {
    return Importacao.naoLancadas() > 0 && Importacao.visivel();
  },

  visivel() {
    return !document.querySelector('[data-tela="importacao"]').classList.contains('hidden');
  },

  ligarOuvintes() {
    document.getElementById('abasImportacao').addEventListener('click', (evento) => {
      const botao = evento.target.closest('[data-aba]');
      if (!botao) return;
      const rota = `#/importacao/${botao.dataset.aba}`;
      if (!Importacao.seguraSaida(rota)) window.location.hash = rota;
    });

    document.addEventListener('click', (evento) => {
      const link = evento.target.closest('a[href^="#/"]');
      if (!link || !Importacao.visivel() || evento.ctrlKey || evento.metaKey) return;
      if (Importacao.seguraSaida(link.getAttribute('href'))) evento.preventDefault();
    });

    document.getElementById('impSaida').addEventListener('click', (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao) return;
      const rota = Importacao.saida;
      Importacao.saida = '';
      Importacao.desenharSaida();
      if (botao.dataset.acao === 'sair') window.location.hash = rota;
    });

    document.getElementById('impConta').addEventListener('change', (evento) => {
      Importacao.meioId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('impArquivo').addEventListener('change', (evento) => {
      Importacao.enviar([...evento.target.files]);
    });

    const envio = document.getElementById('impEnvio');
    envio.addEventListener('dragover', (evento) => {
      evento.preventDefault();
      if (!document.getElementById('impArquivo').disabled) envio.classList.add('sobre');
    });
    envio.addEventListener('dragleave', () => envio.classList.remove('sobre'));
    envio.addEventListener('drop', (evento) => {
      evento.preventDefault();
      envio.classList.remove('sobre');
      Importacao.enviar([...evento.dataTransfer.files]);
    });

    const leitura = document.getElementById('impLeitura');

    leitura.addEventListener('change', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'todas') {
        Importacao.marcar(Importacao.itens, evento.target.checked);
      } else if (acao === 'marcar-grupo') {
        const { grupo } = evento.target.closest('[data-grupo]').dataset;
        Importacao.marcar(Importacao.grupos().find((g) => g.chave === grupo).itens,
          evento.target.checked);
      } else if (acao === 'marcar') {
        Importacao.marcar([Importacao.itemDa(evento.target)], evento.target.checked);
      } else if (acao === 'categoria') {
        Importacao.categoriaId = evento.target.value;
        Importacao.desenharBarra();
        document.getElementById('impCategoria').focus();
      }
    });

    leitura.addEventListener('input', (evento) => {
      if (evento.target.dataset.acao !== 'descrever') return;
      Importacao.itemDa(evento.target).descricao = evento.target.value;
      Importacao.desenharRodape();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled) return;
      const acao = botao.dataset.acao;
      if (acao === 'abrir') {
        const { grupo } = botao.closest('[data-grupo]').dataset;
        if (!Importacao.abertos.delete(grupo)) Importacao.abertos.add(grupo);
        Importacao.desenharGrid();
        [...document.querySelectorAll('#impGrid [data-grupo]')]
          .find((linha) => linha.dataset.grupo === grupo).querySelector('.imp-abre').focus();
      } else if (acao === 'classificar') {
        Importacao.decidir({
          categoriaId: Importacao.categoriaId,
          categoria: Importacao.nomeDaCategoria(Importacao.categoriaId),
        });
      } else if (acao === 'ignorar') {
        await Importacao.ignorarMarcadas(Importacao);
      } else if (acao === 'desfazer') {
        Importacao.decidir({});
      } else if (acao === 'lancar') {
        Importacao.confirmandoLancar = true;
        Importacao.desenharRodape();
      } else if (acao === 'lancar-confirmado') {
        await Importacao.lancar();
      } else if (acao === 'cancelar') {
        Importacao.confirmandoLancar = false;
        Importacao.desenharRodape();
      }
    });

    document.addEventListener('categorias:mudaram', (evento) => {
      const { arvore, criada } = evento.detail;
      Importacao.arvore = arvore.filter((raiz) => !raiz.sistema);
      const nova = String(criada.id);
      if (Importacao.itens.length) {
        Importacao.categoriaId = nova;
        Importacao.desenharBarra();
      }
      if (ImportacaoHolerite.itens.length) {
        if (ImportacaoHolerite.sentido === criada.sentido) ImportacaoHolerite.categoriaId = nova;
        ImportacaoHolerite.desenharBarra();
      }
      if (ImportacaoFaturaOfx.itens.length) ImportacaoFaturaOfx.desenharBarra();
      if (ImportacaoExtratoOfx.itens.length) ImportacaoExtratoOfx.desenharBarra();
    });

    window.addEventListener('beforeunload', (evento) => {
      if (!Importacao.pendente()) return;
      evento.preventDefault();
      evento.returnValue = '';
    });
  },

  avisar(mensagem, tom) {
    const alvo = document.getElementById('avisoImportacao');
    alvo.innerHTML = mensagem
      ? `<div class="aviso ${tom || 'err'}">${Formato.texto(mensagem)}${tom === 'ok'
        ? ' <a href="#/extrato">Ver no Extrato</a>' : ''}</div>`
      : '';
  },
};
