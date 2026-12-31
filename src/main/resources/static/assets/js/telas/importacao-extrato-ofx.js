const ImportacaoExtratoOfx = {
  TAMANHO_MAXIMO: 1024 * 1024,
  BANCOS: { NUBANK: 'Nubank', GENERICO: 'Outro banco' },
  GRUPOS: [
    { decisao: 'LANCAR', titulo: 'Novas' },
    { decisao: 'CASAR', titulo: 'Já estão no sistema' },
    { decisao: 'TRANSFERIR', titulo: 'Transferências entre contas' },
    { decisao: 'ADIAR', titulo: 'Para depois' },
    { decisao: 'IGNORAR', titulo: 'Ignoradas' },
  ],
  CASAMENTOS: {
    PAGAMENTO_DE_FATURA: 'PAGAMENTO DA FATURA',
    HOLERITE: 'HOLERITE',
    BOLETO: 'BOLETO IMPORTADO',
    LANCAMENTO: 'LANÇAMENTO',
  },
  MENSAGENS: {
    OFX_INVALIDO: 'Envie o arquivo OFX do extrato, de até 1 MB e com ao menos uma transação.',
    DOCUMENTO_DE_OUTRO_TIPO:
      'Este arquivo é de uma fatura de cartão. Envie na aba Fatura.',
    LINHA_JA_LANCADA:
      'Alguma destas linhas já tinha sido efetivada, talvez em outra aba. Nada entrou. A lista abaixo já mostra só o que falta.',
    CASAMENTO_INVALIDO:
      'Um lançamento sugerido mudou desde que você abriu. Nada entrou. A lista abaixo está atualizada: confira e efetive de novo.',
  },

  contaId: '',
  perfil: '',
  leitura: null,
  itens: [],
  categoriaId: '',
  outraContaId: '',
  meioPadrao: '',
  ajustarAbertura: true,
  confirmandoEfetivar: false,
  ocupado: false,
  ligado: false,

  zerar() {
    if (!ImportacaoExtratoOfx.ligado) {
      ImportacaoExtratoOfx.ligarOuvintes();
      ImportacaoExtratoOfx.ligado = true;
    }
    ImportacaoExtratoOfx.recomecar();
  },

  recomecar() {
    ImportacaoExtratoOfx.leitura = null;
    ImportacaoExtratoOfx.itens = [];
    ImportacaoExtratoOfx.categoriaId = '';
    ImportacaoExtratoOfx.outraContaId = '';
    ImportacaoExtratoOfx.meioPadrao = '';
    ImportacaoExtratoOfx.ajustarAbertura = true;
    ImportacaoExtratoOfx.confirmandoEfetivar = false;
    document.getElementById('extArquivo').value = '';
  },

  esconder() {
    document.getElementById('extCampos').classList.add('hidden');
    document.getElementById('extEnvio').classList.add('hidden');
  },

  contas() {
    return Importacao.contas.filter((conta) => conta.tipo === 'CORRENTE' && !conta.inativa);
  },

  outrasContas() {
    return Importacao.contas.filter((conta) => !conta.inativa
      && !['CARTAO', 'BENEFICIO'].includes(conta.tipo)
      && String(conta.id) !== ImportacaoExtratoOfx.contaId);
  },

  nomeDaConta(contaId) {
    const conta = Importacao.contas.find((c) => String(c.id) === String(contaId));
    if (!conta) return 'conta';
    return conta.compartilhadaDe
      ? `${conta.nome} (de ${Contas.origemDoEmprestimo(conta.compartilhadaDe)})` : conta.nome;
  },

  meiosDaConta() {
    return Importacao.meios.filter((meio) => !meio.inativo
      && String(meio.contaId) === ImportacaoExtratoOfx.contaId);
  },

  desenharEtapas() {
    const { ocupado } = ImportacaoExtratoOfx;
    const contas = ImportacaoExtratoOfx.contas();
    if (!contas.some((c) => String(c.id) === ImportacaoExtratoOfx.contaId)) ImportacaoExtratoOfx.contaId = '';
    if (contas.length === 1) ImportacaoExtratoOfx.contaId = String(contas[0].id);

    document.getElementById('extCampos').classList.remove('hidden');
    document.getElementById('extSemConta').classList.toggle('hidden', contas.length > 0);

    const conta = document.getElementById('extConta');
    conta.classList.toggle('hidden', !contas.length);
    conta.innerHTML = (contas.length > 1 ? '<option value="">— escolha a conta —</option>' : '')
      + contas.map((c) => `<option value="${c.id}">${
        Formato.texto(ImportacaoExtratoOfx.nomeDaConta(c.id))}</option>`).join('');
    conta.value = ImportacaoExtratoOfx.contaId;
    conta.disabled = ocupado;

    const banco = document.getElementById('extBanco');
    banco.value = ImportacaoExtratoOfx.perfil;
    banco.disabled = ocupado;

    const pronto = Boolean(ImportacaoExtratoOfx.contaId && ImportacaoExtratoOfx.perfil) && !ocupado;
    const envio = document.getElementById('extEnvio');
    envio.classList.remove('hidden');
    envio.classList.toggle('lendo', ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('extArquivo').disabled = !pronto;

    document.getElementById('extEnvioTitulo').textContent = ocupado
      ? 'Lendo o extrato…'
      : '2 · Solte o OFX aqui, ou clique para escolher';
    let dica = 'IMPORTE ANTES O HOLERITE, O BOLETO E A FATURA DO MÊS: O EXTRATO CASA COM ELES';
    if (ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!pronto) dica = 'ESCOLHA A CONTA E O BANCO ANTES';
    document.getElementById('extEnvioDica').textContent = dica;
  },

  falha(erro) {
    return ImportacaoExtratoOfx.MENSAGENS[erro.codigo] || erro.paraGente();
  },

  async enviar(arquivo) {
    if (!arquivo || document.getElementById('extArquivo').disabled) return;
    if (arquivo.size === 0 || arquivo.size > ImportacaoExtratoOfx.TAMANHO_MAXIMO) {
      Importacao.avisar(ImportacaoExtratoOfx.MENSAGENS.OFX_INVALIDO);
      document.getElementById('extArquivo').value = '';
      return;
    }
    const { vez } = Importacao;
    ImportacaoExtratoOfx.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharEtapas();
    try {
      const leitura = await API.lerExtratoOfx(Contexto.ambiente.id, {
        arquivo,
        contaId: ImportacaoExtratoOfx.contaId,
        perfil: ImportacaoExtratoOfx.perfil,
      });
      if (vez === Importacao.vez) Importacao.abrirDocumento(leitura.documentoId);
      else await Importacao.atualizar();
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoExtratoOfx.falha(erro));
    } finally {
      ImportacaoExtratoOfx.ocupado = false;
      document.getElementById('extArquivo').value = '';
      Importacao.desenharEtapas();
    }
  },

  receber([leitura], manter) {
    const marcadas = new Set(manter ? ImportacaoExtratoOfx.marcados().map((item) => item.chave) : []);
    ImportacaoExtratoOfx.leitura = leitura;
    ImportacaoExtratoOfx.contaId = String(leitura.contaId);
    ImportacaoExtratoOfx.perfil = leitura.perfil;
    ImportacaoExtratoOfx.ajustarAbertura = leitura.abertura !== null
      && (!manter || ImportacaoExtratoOfx.ajustarAbertura);
    ImportacaoExtratoOfx.itens = leitura.itens
      .filter((item) => item.estado === 'ABERTA')
      .map((item) => {
        const novo = { ...item, descricaoOriginal: item.descricao, marcado: marcadas.has(item.chave) };
        ImportacaoExtratoOfx.aplicarRascunho(novo, item.rascunho);
        return novo;
      });
    ImportacaoExtratoOfx.desenharLeitura();
  },

  aplicarRascunho(item, rascunho) {
    item.decisao = ImportacaoExtratoOfx.decisaoDe(item, rascunho.decisao);
    item.categoriaId = rascunho.categoriaId ? String(rascunho.categoriaId) : '';
    item.outraContaId = rascunho.outraContaId ? String(rascunho.outraContaId) : '';
    item.descricao = rascunho.descricao || item.descricaoOriginal;
  },

  decisaoDe(item, guardada) {
    const ehFatura = item.tipo === 'PAGAMENTO_DE_FATURA';
    const serve = guardada
      && !(guardada === 'CASAR' && !item.casamento)
      && !(ehFatura && ['LANCAR', 'TRANSFERIR'].includes(guardada));
    if (serve) return guardada;
    if (item.casamento) return 'CASAR';
    return ehFatura ? 'ADIAR' : 'LANCAR';
  },

  comuns(itens) {
    return itens.filter((item) => item.tipo === 'COMUM');
  },

  da(decisao) {
    return ImportacaoExtratoOfx.itens.filter((item) => item.decisao === decisao);
  },

  marcados() {
    return ImportacaoExtratoOfx.itens.filter((item) => item.marcado);
  },

  desenharLeitura() {
    const leitura = ImportacaoExtratoOfx.leitura;
    document.getElementById('extLeitura').classList.remove('hidden');
    document.getElementById('pagResumo').innerHTML = [
      `CONTA <b>${Formato.texto(ImportacaoExtratoOfx.nomeDaConta(leitura.contaId))}</b>`,
      `BANCO <b>${Formato.texto(ImportacaoExtratoOfx.BANCOS[leitura.perfil] || leitura.perfil)}</b>`,
      `PERÍODO <b>${Formato.dia(leitura.periodo.de)} – ${Formato.dia(leitura.periodo.ate)}</b>`,
      `${leitura.itens.length} LINHAS`,
    ].join(' · ');
    ImportacaoExtratoOfx.desenharAbertura();
    ImportacaoExtratoOfx.desenharGrid();
    ImportacaoExtratoOfx.desenharBarra();
    ImportacaoExtratoOfx.desenharRodape();
  },

  desenharAbertura() {
    const { abertura, saldos, periodo, rendimentoFora } = ImportacaoExtratoOfx.leitura;
    const partes = [];
    if (abertura) {
      const antes = abertura.diaAtual
        ? `Hoje ela é de <b>${Formato.dinheiro(abertura.saldoAtual)}</b> em ${Formato.dia(abertura.diaAtual)}.`
        : 'Hoje a conta não tem abertura.';
      partes.push(`
        <div class="aviso info">
          <label class="imp-abertura">
            <input type="checkbox" data-acao="abertura" ${ImportacaoExtratoOfx.ajustarAbertura ? 'checked' : ''}>
            <span><b>Ajustar a abertura da conta</b> para <b>${Formato.dinheiro(abertura.saldo)}</b> em
              ${Formato.dia(abertura.dia)}. ${antes} Sem o ajuste, este
              período soma em cima de um saldo que já o inclui.</span>
          </label>
        </div>`);
    } else if (saldos.inicialDoBanco !== null && saldos.inicialDoBanco !== saldos.inicialDoSistema) {
      partes.push(`
        <div class="aviso info">Antes de ${Formato.dia(periodo.de)} o banco tinha
          <b>${Formato.dinheiro(saldos.inicialDoBanco)}</b> e o sistema chega a
          <b>${Formato.dinheiro(saldos.inicialDoSistema)}</b>. Falta importar algum mês antes deste, ou ficou
          linha ignorada ou para depois.</div>`);
    }
    if (rendimentoFora) {
      partes.push(`<div class="aviso info">O arquivo não cobre um mês fechado: o rendimento de
        <b>${Formato.dinheiro(rendimentoFora)}</b> fica de fora e entra quando você enviar o mês inteiro.</div>`);
    }
    document.getElementById('extAbertura').innerHTML = partes.join('');
  },

  desenharGrid() {
    const alvo = document.getElementById('extGrid');
    const itens = ImportacaoExtratoOfx.itens;

    if (!itens.length) {
      alvo.innerHTML = `
        <div class="vazio"><b>Nada pendente.</b> Todas as linhas deste extrato estão resolvidas.</div>`;
      return;
    }

    alvo.innerHTML = `
      <div class="imp-linha cabeca">
        <span></span>
        <input type="checkbox" data-acao="todas" aria-label="Marcar todas as linhas" ${
  itens.every((item) => item.marcado) ? 'checked' : ''}>
        <span class="tele">DESCRIÇÃO</span>
        <span class="tele col-data">DATA</span>
        <span class="tele" style="text-align:right">VALOR</span>
      </div>
      ${ImportacaoExtratoOfx.GRUPOS.map((grupo) => {
    const doGrupo = ImportacaoExtratoOfx.da(grupo.decisao);
    return doGrupo.length
      ? `<div class="imp-grupo tele">${grupo.titulo.toUpperCase()} · <b>${doGrupo.length}</b> · ${
        Formato.dinheiro(Importacao.soma(doGrupo))}</div>${doGrupo.map(ImportacaoExtratoOfx.linha).join('')}`
      : '';
  }).join('')}`;
  },

  situacao(item) {
    if (item.decisao === 'IGNORAR') return 'IGNORADA';
    if (item.decisao === 'ADIAR') return 'PENDENTE';
    const decidida = item.decisao === 'TRANSFERIR' || item.decisao === 'CASAR'
      || item.tipo === 'RENDIMENTO' || item.categoriaId;
    return decidida ? 'CLASSIFICADA' : 'PENDENTE';
  },

  destino(item) {
    const casamento = item.casamento;
    const voltar = casamento && item.decisao !== 'CASAR'
      ? ' · <button class="link" type="button" data-acao="casar">casar com o que já existe</button>' : '';
    if (item.decisao === 'IGNORAR') {
      return `<span class="tele imp-sub imp-ignorada">IGNORADA · NÃO SERÁ LANÇADA${voltar}</span>`;
    }
    if (item.decisao === 'ADIAR') {
      const motivo = item.tipo === 'PAGAMENTO_DE_FATURA' && !casamento
        ? 'A FATURA AINDA NÃO ESTÁ NO SISTEMA · IMPORTE A FATURA E ABRA ESTE EXTRATO DE NOVO'
        : 'FICA DE FORA AGORA · CONTINUA PENDENTE';
      return `<span class="tele imp-sub">${motivo}${voltar}</span>`;
    }
    if (item.decisao === 'TRANSFERIR') {
      const seta = item.valor < 0 ? 'VAI PARA' : 'VEM DE';
      return `<span class="tele imp-sub imp-classe">${seta} ${
        Formato.texto(ImportacaoExtratoOfx.nomeDaConta(item.outraContaId)).toUpperCase()}${voltar}</span>`;
    }
    if (item.decisao === 'CASAR') {
      const quantos = casamento.lancamentoIds.length;
      const diferenca = item.valor - casamento.lancado;
      const comoNovo = item.tipo === 'COMUM'
        ? ' · <button class="link" type="button" data-acao="como-novo">lançar como novo</button>' : '';
      return `<span class="tele imp-sub">CASA COM ${ImportacaoExtratoOfx.CASAMENTOS[casamento.tipo]}: ${
        quantos > 1 ? `${quantos} LANÇAMENTOS` : Formato.texto(casamento.descricao)} · ${
        Formato.dia(casamento.data)}${diferenca
        ? ` · <b class="imp-difere">DIFERE EM ${Formato.dinheiro(Math.abs(diferenca))}</b>` : ''}${comoNovo}</span>`;
    }
    if (item.tipo === 'RENDIMENTO') {
      return '<span class="tele imp-sub imp-classe">→ RENDIMENTO DA CONTA NO MÊS</span>';
    }
    return item.categoriaId
      ? `<span class="tele imp-sub imp-classe">→ ${Formato.texto(
        ImportacaoFaturaOfx.nomeDaCategoria(item.categoriaId)).toUpperCase()}${voltar}</span>`
      : `<span class="tele imp-sub">SEM CLASSIFICAÇÃO · VAI PARA PENDÊNCIAS${voltar}</span>`;
  },

  linha(item) {
    const entrada = item.valor > 0;
    const editavel = item.tipo === 'COMUM' && ['LANCAR', 'TRANSFERIR'].includes(item.decisao);
    const texto = Formato.texto(item.descricao);
    return `
      <div class="imp-linha${item.marcado ? ' marcada' : ''}${entrada ? ' credito' : ''}${
        item.decisao === 'IGNORAR' ? ' ignorada' : ''}" data-chave="${item.chave}">
        ${Importacao.bolinha(ImportacaoExtratoOfx.situacao(item))}
        <input type="checkbox" data-acao="marcar" aria-label="Marcar ${texto}" ${item.marcado ? 'checked' : ''}>
        <span>
          ${editavel
    ? `<input type="text" maxlength="200" data-acao="descrever" value="${texto}" aria-label="Descrição de ${texto}">`
    : `<span class="imp-desc">${texto}</span>`}
          ${ImportacaoExtratoOfx.destino(item)}
        </span>
        <span class="d">${Formato.dia(item.data)}</span>
        <span class="v${entrada ? ' pos' : ''}">${Formato.dinheiro(item.valor)}</span>
      </div>`;
  },

  desenharBarra() {
    const alvo = document.getElementById('extBarra');
    if (!ImportacaoExtratoOfx.itens.length) {
      alvo.innerHTML = '';
      return;
    }
    const marcados = ImportacaoExtratoOfx.marcados();
    const n = marcados.length;
    const comuns = ImportacaoExtratoOfx.comuns(marcados).length;
    const livre = !ImportacaoExtratoOfx.ocupado;
    const soComuns = comuns > 0 && comuns === n;

    const sentidos = new Set(marcados.map((item) => (item.valor > 0 ? 'ENTRADA' : 'SAIDA')));
    const misturado = sentidos.size > 1;
    const sentido = sentidos.size === 1 ? [...sentidos][0] : 'SAIDA';
    const opcoes = Importacao.opcoesDeCategoria(sentido);
    if (!opcoes.ids.includes(ImportacaoExtratoOfx.categoriaId)) ImportacaoExtratoOfx.categoriaId = '';
    const outras = ImportacaoExtratoOfx.outrasContas();

    let dica = '';
    if (!n) dica = 'Marque as linhas parecidas e diga o que elas são. Nada é lançado agora.';
    else if (!soComuns) dica = 'Pagamento de fatura e rendimento não levam categoria nem viram transferência. Desmarque-os para classificar o resto.';
    else if (misturado) dica = 'Você marcou entrada e saída juntas. A categoria é de um sentido só: classifique cada sentido de uma vez.';
    else if (!opcoes.ids.length) dica = `Nenhuma categoria de <b>${sentido === 'SAIDA' ? 'saída' : 'entrada'}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;

    alvo.innerHTML = `
      <div class="imp-barra">
        <div class="field">
          <label for="extCategoria">Categoria <i>— de ${sentido === 'SAIDA' ? 'saída' : 'entrada'}, para as marcadas</i></label>
          <select id="extCategoria" data-acao="categoria" ${!soComuns || misturado || !opcoes.ids.length ? 'disabled' : ''}>
            <option value="">— escolha a categoria —</option>${opcoes.html}
          </select>
        </div>
        <button class="btn" type="button" data-acao="classificar" ${
  soComuns && !misturado && ImportacaoExtratoOfx.categoriaId && livre ? '' : 'disabled'}>Classificar (${n})</button>
      </div>
      <div class="imp-barra">
        <div class="field">
          <label for="extOutraConta">Outra conta <i>— é dinheiro trocando de lugar</i></label>
          <select id="extOutraConta" data-acao="outra-conta" ${!soComuns || !outras.length ? 'disabled' : ''}>
            <option value="">${outras.length ? '— escolha a conta —' : '— nenhuma outra conta cadastrada —'}</option>
            ${outras.map((c) => `<option value="${c.id}">${
    Formato.texto(ImportacaoExtratoOfx.nomeDaConta(c.id))}</option>`).join('')}
          </select>
        </div>
        <button class="btn" type="button" data-acao="transferir" ${
  soComuns && ImportacaoExtratoOfx.outraContaId && livre ? '' : 'disabled'}>Transferência (${n})</button>
      </div>
      <div class="imp-barra">
        <button class="btn ghost" type="button" data-acao="adiar" ${n && livre ? '' : 'disabled'}>Deixar para depois (${n})</button>
        <button class="btn ghost" type="button" data-acao="ignorar" ${n && livre ? '' : 'disabled'}>Ignorar (${n})</button>
        <button class="btn ghost" type="button" data-acao="limpar" ${n && livre ? '' : 'disabled'}>Desfazer (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('extCategoria').value = ImportacaoExtratoOfx.categoriaId;
    document.getElementById('extOutraConta').value = ImportacaoExtratoOfx.outraContaId;
  },

  numeros() {
    const { saldos, abertura, periodo } = ImportacaoExtratoOfx.leitura;
    const lancam = ImportacaoExtratoOfx.da('LANCAR');
    const transferem = ImportacaoExtratoOfx.da('TRANSFERIR');
    let sistema = saldos.finalDoSistema + Importacao.soma(lancam) + Importacao.soma(transferem);
    if (abertura && !ImportacaoExtratoOfx.ajustarAbertura) {
      const atualConta = abertura.diaAtual && abertura.diaAtual <= periodo.ate;
      sistema += (atualConta ? abertura.saldoAtual : 0) - abertura.saldo;
    }
    return {
      lancam,
      transferem,
      casam: ImportacaoExtratoOfx.da('CASAR'),
      adiadas: ImportacaoExtratoOfx.da('ADIAR'),
      ignoradas: ImportacaoExtratoOfx.da('IGNORAR'),
      semClasse: ImportacaoExtratoOfx.comuns(lancam).filter((item) => !item.categoriaId),
      semMeio: ImportacaoExtratoOfx.comuns(lancam).filter((item) => !item.meioId),
      sistema,
      banco: saldos.finalDoBanco,
      diferenca: saldos.finalDoBanco === null ? null : saldos.finalDoBanco - sistema,
    };
  },

  plural(n, um, muitos) {
    return `${n} ${n === 1 ? um : muitos}`;
  },

  desenharRodape() {
    const alvo = document.getElementById('extRodape');
    const n = ImportacaoExtratoOfx.numeros();
    const { periodo, abertura } = ImportacaoExtratoOfx.leitura;
    const numero = (rotulo, valor, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${valor === null ? '—' : Formato.dinheiro(valor)}</span>
        <span class="sub">${sub}</span>
      </div>`;
    const ajusta = Boolean(abertura) && ImportacaoExtratoOfx.ajustarAbertura;
    const mudaSaldo = ajusta || n.lancam.length + n.transferem.length > 0;
    const jaIgnoradas = ImportacaoExtratoOfx.leitura.itens.filter((item) => item.estado === 'IGNORADA');
    const deFora = Importacao.soma([...n.adiadas, ...n.ignoradas, ...jaIgnoradas]);
    const saldos = `
      <div class="imp-rodape">
        ${numero('Saldo no banco', n.banco, '', n.banco === null ? 'O ARQUIVO NÃO TRAZ' : `EM ${Formato.dia(periodo.ate)}`)}
        ${numero('Saldo no sistema', n.sistema, 'cy', mudaSaldo ? 'DEPOIS DE EFETIVAR' : 'COM O QUE JÁ ENTROU')}
        ${numero('Diferença', n.diferenca, n.diferenca ? 'ac' : 'lm', n.diferenca === 0 ? 'FECHA COM O BANCO' : 'BANCO MENOS SISTEMA')}
        ${numero('Ficam de fora', deFora, '', 'PARA DEPOIS + IGNORADAS')}
      </div>`;

    if (!ImportacaoExtratoOfx.itens.length && !abertura) {
      alvo.innerHTML = saldos;
      return;
    }

    const meios = ImportacaoExtratoOfx.meiosDaConta();
    if (!meios.some((m) => String(m.id) === ImportacaoExtratoOfx.meioPadrao)) ImportacaoExtratoOfx.meioPadrao = '';
    const temAlgo = ajusta || n.lancam.length + n.transferem.length + n.casam.length + n.ignoradas.length > 0;
    const semDescricao = ImportacaoExtratoOfx.comuns([...n.lancam, ...n.transferem])
      .some((item) => !item.descricao.trim());
    const faltaMeio = n.semMeio.length > 0 && !ImportacaoExtratoOfx.meioPadrao;
    const pode = temAlgo && !semDescricao && !faltaMeio && !ImportacaoExtratoOfx.ocupado;

    let dica = 'Só aqui algo vira lançamento. O que você decidiu fica guardado até lá, mesmo se fechar a página.';
    if (semDescricao) dica = 'Toda linha que entra precisa de descrição.';
    else if (faltaMeio) dica = 'Escolha o meio das linhas em que o arquivo não diz qual foi.';
    else if (!temAlgo) dica = ImportacaoExtratoOfx.itens.length
      ? 'Todas as linhas estão para depois: não há o que efetivar.' : 'Não há o que efetivar.';

    const resumo = [
      n.lancam.length ? `${ImportacaoExtratoOfx.plural(n.lancam.length, 'LANÇAMENTO', 'LANÇAMENTOS')}${
        n.semClasse.length ? ` (${n.semClasse.length} PARA PENDÊNCIAS)` : ''}` : '',
      n.transferem.length ? ImportacaoExtratoOfx.plural(n.transferem.length, 'TRANSFERÊNCIA', 'TRANSFERÊNCIAS') : '',
      n.casam.length ? `${n.casam.length} JÁ NO SISTEMA` : '',
      n.ignoradas.length ? ImportacaoExtratoOfx.plural(n.ignoradas.length, 'IGNORADA', 'IGNORADAS') : '',
      n.adiadas.length ? `${n.adiadas.length} PARA DEPOIS` : '',
      ajusta ? `ABERTURA PASSA A ${Formato.dinheiro(abertura.saldo)} EM ${Formato.dia(abertura.dia)}` : '',
    ].filter(Boolean).join(' · ');

    alvo.innerHTML = `${saldos}
      ${n.semMeio.length ? `
      <div class="imp-barra">
        <div class="field">
          <label for="extMeio">Meio de ${ImportacaoExtratoOfx.plural(n.semMeio.length, 'linha', 'linhas')}
            <i>— o arquivo não diz, ou a conta não tem</i></label>
          <select id="extMeio" data-acao="meio">
            <option value="">— escolha o meio —</option>
            ${meios.map((m) => `<option value="${m.id}">${
    Formato.texto(Contas.identidadeDoMeio(m, Importacao.contas))}</option>`).join('')}
          </select>
        </div>
      </div>` : ''}
      <div class="imp-barra imp-efetivar">${ImportacaoExtratoOfx.confirmandoEfetivar && pode
    ? `<div class="confirma">
          <span class="tele">${resumo}. CONFIRMA?</span>
          <button class="btn sm primary" type="button" data-acao="efetivar-confirmado">Confirmar</button>
          <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
        </div>`
    : `<button class="btn primary" type="button" data-acao="efetivar" ${pode ? '' : 'disabled'}>${
      ImportacaoExtratoOfx.ocupado ? 'Aguarde…' : 'Efetivar importação'}</button>
         <p class="dica">${dica}</p>`}</div>`;
    if (n.semMeio.length) document.getElementById('extMeio').value = ImportacaoExtratoOfx.meioPadrao;
  },

  itemDa(elemento) {
    const { chave } = elemento.closest('[data-chave]').dataset;
    return ImportacaoExtratoOfx.itens.find((item) => item.chave === chave);
  },

  async guardar(acao, itens, extra = {}) {
    if (!itens.length) return;
    ImportacaoExtratoOfx.ocupado = true;
    Importacao.avisar('');
    try {
      const resposta = await API.classificarLinhasDeExtrato(Contexto.ambiente.id, {
        contaId: Number(ImportacaoExtratoOfx.contaId),
        chaves: itens.map((item) => item.chave),
        acao,
        ...extra,
      });
      resposta.itens.forEach((rascunho) => {
        const item = ImportacaoExtratoOfx.itens.find((i) => i.chave === rascunho.chave);
        if (item) ImportacaoExtratoOfx.aplicarRascunho(item, rascunho);
      });
      if (acao !== 'DESCREVER') itens.forEach((item) => { item.marcado = false; });
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoExtratoOfx.falha(erro));
    } finally {
      ImportacaoExtratoOfx.ocupado = false;
      ImportacaoExtratoOfx.confirmandoEfetivar = false;
      if (acao !== 'DESCREVER') ImportacaoExtratoOfx.desenharGrid();
      ImportacaoExtratoOfx.desenharBarra();
      ImportacaoExtratoOfx.desenharRodape();
    }
  },

  paraEnvio(item) {
    const comum = item.tipo === 'COMUM';
    return {
      chave: item.chave,
      data: item.data,
      descricao: item.descricao.trim(),
      valor: item.valor,
      tipo: item.tipo,
      decisao: item.decisao,
      categoriaId: comum && item.decisao === 'LANCAR' && item.categoriaId ? Number(item.categoriaId) : null,
      meioId: comum && item.decisao === 'LANCAR'
        ? item.meioId || Number(ImportacaoExtratoOfx.meioPadrao) : null,
      outraContaId: item.decisao === 'TRANSFERIR' ? Number(item.outraContaId) : null,
      lancamentoIds: item.decisao === 'CASAR' ? item.casamento.lancamentoIds : null,
    };
  },

  async efetivar() {
    const { leitura } = ImportacaoExtratoOfx;
    const n = ImportacaoExtratoOfx.numeros();
    const entram = [...n.lancam, ...n.transferem, ...n.casam];
    ImportacaoExtratoOfx.ocupado = true;
    ImportacaoExtratoOfx.confirmandoEfetivar = false;
    Importacao.avisar('');
    ImportacaoExtratoOfx.desenharRodape();
    let recado;
    try {
      const resposta = await API.efetivarExtratoOfx(Contexto.ambiente.id, {
        contaId: leitura.contaId,
        de: leitura.periodo.de,
        ate: leitura.periodo.ate,
        saldoInicial: leitura.saldos.inicialDoBanco,
        redefinirAbertura: Boolean(leitura.abertura) && ImportacaoExtratoOfx.ajustarAbertura,
        itens: entram.map(ImportacaoExtratoOfx.paraEnvio),
        ignoradas: n.ignoradas.map((item) => item.chave),
      });
      recado = [ImportacaoExtratoOfx.relato(n, resposta), 'ok'];
    } catch (erro) {
      if (tratarFalha(erro)) return;
      recado = [ImportacaoExtratoOfx.falha(erro)];
    } finally {
      ImportacaoExtratoOfx.ocupado = false;
    }
    await Importacao.atualizar();
    Importacao.avisar(...recado);
  },

  relato(n, resposta) {
    const plural = ImportacaoExtratoOfx.plural;
    const { finalDoBanco } = ImportacaoExtratoOfx.leitura.saldos;
    const partes = [];
    if (n.lancam.length) partes.push(plural(n.lancam.length, 'lançamento', 'lançamentos'));
    if (n.semClasse.length) partes.push(`${n.semClasse.length} em Pendências`);
    if (n.transferem.length) partes.push(plural(n.transferem.length, 'transferência', 'transferências'));
    if (n.casam.length) partes.push(`${plural(n.casam.length, 'linha casada', 'linhas casadas')}`);
    if (n.ignoradas.length) partes.push(plural(n.ignoradas.length, 'ignorada', 'ignoradas'));
    if (n.adiadas.length) partes.push(`${n.adiadas.length} para depois`);
    if (resposta.aberturaRedefinida) partes.push('abertura ajustada');
    if (finalDoBanco !== null) {
      partes.push(finalDoBanco === resposta.saldoDoSistema
        ? 'o saldo fecha com o do banco'
        : `o saldo difere do banco em ${Formato.dinheiro(Math.abs(finalDoBanco - resposta.saldoDoSistema))}`);
    }
    return `${partes.join(' · ')}.`;
  },

  ligarOuvintes() {
    document.getElementById('extConta').addEventListener('change', (evento) => {
      ImportacaoExtratoOfx.contaId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });
    document.getElementById('extBanco').addEventListener('change', (evento) => {
      ImportacaoExtratoOfx.perfil = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });
    document.getElementById('extArquivo').addEventListener('change', (evento) => {
      ImportacaoExtratoOfx.enviar(evento.target.files[0]);
    });

    const envio = document.getElementById('extEnvio');
    envio.addEventListener('dragover', (evento) => {
      evento.preventDefault();
      if (!document.getElementById('extArquivo').disabled) envio.classList.add('sobre');
    });
    envio.addEventListener('dragleave', () => envio.classList.remove('sobre'));
    envio.addEventListener('drop', (evento) => {
      evento.preventDefault();
      envio.classList.remove('sobre');
      const arquivos = evento.dataTransfer.files;
      if (arquivos.length !== 1) {
        Importacao.avisar('Solte um arquivo só: um extrato por envio.');
        return;
      }
      ImportacaoExtratoOfx.enviar(arquivos[0]);
    });

    const leitura = document.getElementById('extLeitura');
    leitura.addEventListener('change', (evento) => {
      const { acao } = evento.target.dataset;
      if (acao === 'todas') {
        ImportacaoExtratoOfx.itens.forEach((item) => { item.marcado = evento.target.checked; });
        ImportacaoExtratoOfx.desenharGrid();
        ImportacaoExtratoOfx.desenharBarra();
      } else if (acao === 'marcar') {
        const item = ImportacaoExtratoOfx.itemDa(evento.target);
        item.marcado = evento.target.checked;
        evento.target.closest('[data-chave]').classList.toggle('marcada', item.marcado);
        document.querySelector('#extGrid [data-acao="todas"]').checked =
          ImportacaoExtratoOfx.itens.every((i) => i.marcado);
        ImportacaoExtratoOfx.desenharBarra();
      } else if (acao === 'categoria') {
        ImportacaoExtratoOfx.categoriaId = evento.target.value;
        ImportacaoExtratoOfx.desenharBarra();
        document.getElementById('extCategoria').focus();
      } else if (acao === 'outra-conta') {
        ImportacaoExtratoOfx.outraContaId = evento.target.value;
        ImportacaoExtratoOfx.desenharBarra();
        document.getElementById('extOutraConta').focus();
      } else if (acao === 'meio') {
        ImportacaoExtratoOfx.meioPadrao = evento.target.value;
        ImportacaoExtratoOfx.desenharRodape();
      } else if (acao === 'abertura') {
        ImportacaoExtratoOfx.ajustarAbertura = evento.target.checked;
        ImportacaoExtratoOfx.confirmandoEfetivar = false;
        ImportacaoExtratoOfx.desenharRodape();
      } else if (acao === 'descrever') {
        const item = ImportacaoExtratoOfx.itemDa(evento.target);
        const texto = evento.target.value.trim();
        ImportacaoExtratoOfx.guardar('DESCREVER', [item],
          { descricao: texto === item.descricaoOriginal ? '' : texto });
      }
    });

    leitura.addEventListener('input', (evento) => {
      if (evento.target.dataset.acao !== 'descrever') return;
      ImportacaoExtratoOfx.itemDa(evento.target).descricao = evento.target.value;
      ImportacaoExtratoOfx.desenharRodape();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled || ImportacaoExtratoOfx.ocupado) return;
      const marcados = ImportacaoExtratoOfx.marcados();
      const acoes = {
        classificar: () => ImportacaoExtratoOfx.guardar('CLASSIFICAR', marcados,
          { categoriaId: Number(ImportacaoExtratoOfx.categoriaId) }),
        transferir: () => ImportacaoExtratoOfx.guardar('TRANSFERIR', marcados,
          { outraContaId: Number(ImportacaoExtratoOfx.outraContaId) }),
        adiar: () => ImportacaoExtratoOfx.guardar('ADIAR', marcados),
        ignorar: () => ImportacaoExtratoOfx.guardar('IGNORAR', marcados),
        limpar: () => ImportacaoExtratoOfx.guardar('LIMPAR', marcados),
        'como-novo': () => ImportacaoExtratoOfx.guardar('LANCAR_COMO_NOVO', [ImportacaoExtratoOfx.itemDa(botao)]),
        casar: () => ImportacaoExtratoOfx.guardar('CASAR', [ImportacaoExtratoOfx.itemDa(botao)]),
        'efetivar-confirmado': () => ImportacaoExtratoOfx.efetivar(),
        efetivar: () => {
          ImportacaoExtratoOfx.confirmandoEfetivar = true;
          ImportacaoExtratoOfx.desenharRodape();
        },
        cancelar: () => {
          ImportacaoExtratoOfx.confirmandoEfetivar = false;
          ImportacaoExtratoOfx.desenharRodape();
        },
      };
      await acoes[botao.dataset.acao]();
    });
  },
};
