const ImportacaoQuadros = {
  ABA_DO_TIPO: {
    HOLERITE: 'holerite',
    BOLETO_CONDOMINIO_NEON: 'boleto',
    OFX_CARTAO: 'fatura',
    OFX_CONTA: 'extrato',
  },
  NOMES: {
    holerite: { um: 'Holerite', varios: 'Holerites', nenhum: 'Nenhum holerite importado ainda.' },
    boleto: { um: 'Boleto', varios: 'Boletos', nenhum: 'Nenhum boleto importado ainda.' },
    fatura: { um: 'Fatura', varios: 'Faturas', nenhum: 'Nenhuma fatura importada ainda.' },
    extrato: { um: 'Extrato', varios: 'Extratos', nenhum: 'Nenhum extrato importado ainda.' },
  },
  DESTINOS: {
    LANCADA: 'LANÇADA',
    JA_ESTAVA_NO_SISTEMA: 'JÁ ESTAVA NO SISTEMA',
    TRANSFERENCIA: 'TRANSFERÊNCIA',
    IGNORADA: 'IGNORADA',
  },

  documentos: [],
  soPendentes: false,
  confirmandoRemover: false,

  async carregar() {
    const lista = await API.documentosImportados(Contexto.ambiente.id);
    ImportacaoQuadros.documentos = lista.itens;
    ImportacaoQuadros.desenharAbas();
  },

  daAba(aba) {
    return ImportacaoQuadros.documentos.filter((documento) =>
      ImportacaoQuadros.ABA_DO_TIPO[documento.tipo] === aba);
  },

  juntaPendentes(aba) {
    return aba === 'holerite' || aba === 'boleto';
  },

  pendentesDaConta(aba, contaId) {
    return ImportacaoQuadros.daAba(aba).filter((documento) =>
      documento.contaId === contaId && documento.pendentes > 0);
  },

  somar(documentos, campo) {
    return documentos.reduce((total, documento) => total + documento[campo], 0);
  },

  desenharAbas() {
    document.querySelectorAll('#abasImportacao .aba').forEach((botao) => {
      const { aba } = botao.dataset;
      const n = ImportacaoQuadros.somar(ImportacaoQuadros.daAba(aba), 'pendentes');
      botao.innerHTML = Importacao.ABAS[aba].nome + (n
        ? `<span class="n" title="${n} linha${n > 1 ? 's' : ''} pendente${n > 1 ? 's' : ''}">${n}</span>` : '');
    });
  },

  mesCurto(mes, ano) {
    return `${Formato.MESES[Number(mes) - 1].slice(0, 3).toUpperCase()}/${ano}`;
  },

  titulo(documento) {
    if (documento.referencia) return ImportacaoQuadros.mesCurto(...documento.referencia.split('/'));
    const [anoDe, mesDe, diaDe] = documento.de.split('-');
    const [anoAte, mesAte, diaAte] = documento.ate.split('-');
    const umMesSo = anoDe === anoAte && mesDe === mesAte;
    return documento.tipo === 'OFX_CONTA' && umMesSo
      ? ImportacaoQuadros.mesCurto(mesAte, anoAte)
      : `${diaDe}/${mesDe} – ${diaAte}/${mesAte}`;
  },

  nomeDaConta(contaId) {
    const conta = Importacao.contas.find((c) => c.id === contaId);
    return conta ? conta.nome : 'conta';
  },

  legendas(documento, variasContas) {
    const conta = ImportacaoQuadros.nomeDaConta(documento.contaId).toUpperCase();
    const daConta = variasContas ? [conta] : [];
    return {
      HOLERITE: () => [`PAGO EM ${Formato.dia(documento.data)}`, ...daConta],
      BOLETO_CONDOMINIO_NEON: () => [`VENCE ${Formato.dia(documento.data)}`, ...daConta],
      OFX_CARTAO: () => [conta, `ATÉ ${Formato.dia(documento.ate)}`],
      OFX_CONTA: () => [conta, `${Formato.dia(documento.de)} – ${Formato.dia(documento.ate)}`],
    }[documento.tipo]();
  },

  medida(resolvidas, linhas) {
    const falta = linhas - resolvidas;
    const parte = linhas ? Math.floor((100 * resolvidas) / linhas) : 100;
    return `
      <span class="imp-medida${falta ? ' falta' : ''}"><i style="width:${parte}%"></i></span>
      <span class="imp-conta">${resolvidas}/${linhas} RESOLVIDO${linhas === 1 ? '' : 'S'}${
        falta ? ` · <b>${falta} PENDENTE${falta > 1 ? 'S' : ''}</b>` : ''}</span>`;
  },

  quadro(documento, variasContas) {
    const aba = ImportacaoQuadros.ABA_DO_TIPO[documento.tipo];
    return `
      <a class="quadro${documento.pendentes ? ' pendente' : ''}"
         href="#/importacao/${aba}?documento=${documento.id}">
        <span class="titulo">${Formato.texto(ImportacaoQuadros.titulo(documento))}</span>
        ${ImportacaoQuadros.legendas(documento, variasContas).map((legenda) =>
    `<span class="tele">${Formato.texto(legenda)}</span>`).join('')}
        <span class="valor">${documento.valor === null ? '—' : Formato.dinheiro(documento.valor)}</span>
        ${ImportacaoQuadros.medida(documento.resolvidas, documento.linhas)}
      </a>`;
  },

  desenhar() {
    const { aba } = Importacao;
    const documentos = ImportacaoQuadros.daAba(aba);
    const comPendencia = documentos.filter((documento) => documento.pendentes > 0);
    const n = documentos.length;
    const nomes = ImportacaoQuadros.NOMES[aba];
    const contas = [...new Set(documentos.map((documento) => documento.contaId))];
    const filtravel = comPendencia.length > 0 && comPendencia.length < n;
    const filtrado = filtravel && ImportacaoQuadros.soPendentes;

    document.getElementById('quaTitulo').textContent = nomes.varios;
    document.getElementById('quaContagem').innerHTML = n
      ? `<b>${n}</b> ARQUIVO${n > 1 ? 'S' : ''} · ${comPendencia.length
        ? `<span class="escondidas">${comPendencia.length} COM PENDÊNCIA</span>` : 'TUDO RESOLVIDO'}` : '';

    const juntas = ImportacaoQuadros.juntaPendentes(aba)
      ? contas.map((contaId) => ({
        contaId, quantos: ImportacaoQuadros.pendentesDaConta(aba, contaId).length,
      })).filter(({ quantos }) => quantos > 1) : [];
    document.getElementById('quaAcoes').innerHTML = (filtravel ? `
      <button class="interruptor" type="button" data-acao="so-pendentes" aria-pressed="${filtrado}">
        <span class="luz"></span>Só com pendência</button>` : '')
      + juntas.map(({ contaId, quantos }) => `
      <a class="btn sm" href="#/importacao/${aba}?pendentes=${contaId}">Resolver os ${quantos} pendentes juntos${
        contas.length > 1 ? ` · ${Formato.texto(ImportacaoQuadros.nomeDaConta(contaId))}` : ''}</a>`).join('');

    const visiveis = filtrado ? comPendencia : documentos;
    document.getElementById('quaGrade').innerHTML = visiveis.length
      ? visiveis.map((documento) => ImportacaoQuadros.quadro(documento, contas.length > 1)).join('')
      : `<div class="vazio">${nomes.nenhum} Envie o primeiro arquivo acima e ele aparece aqui.</div>`;
  },

  desenharPagina(leituras) {
    const { aba, pagina } = Importacao;
    const documentos = pagina.ids
      .map((id) => ImportacaoQuadros.documentos.find((documento) => documento.id === id))
      .filter(Boolean);
    const nomes = ImportacaoQuadros.NOMES[aba];
    const pendentes = ImportacaoQuadros.somar(documentos, 'pendentes');

    document.getElementById('pagVoltar').href = `#/importacao/${aba}`;
    document.getElementById('pagTitulo').textContent = pagina.juntos
      ? `${documentos.length} ${nomes.varios.toLowerCase()} juntos`
      : `${nomes.um} · ${ImportacaoQuadros.titulo(documentos[0])}`;
    document.getElementById('pagRemover').classList.toggle('hidden', pagina.juntos);
    document.getElementById('pagProgresso').innerHTML = ImportacaoQuadros.medida(
      ImportacaoQuadros.somar(documentos, 'resolvidas'), ImportacaoQuadros.somar(documentos, 'linhas'));
    document.getElementById('pagLegenda').innerHTML = Importacao.legendaDasBolinhas();
    document.querySelectorAll('.imp-quantas').forEach((alvo) => {
      alvo.innerHTML = pendentes ? `<span class="escondidas">${pendentes} LINHA${pendentes > 1 ? 'S' : ''}</span>` : 'NENHUMA';
    });
    document.querySelector('[data-tela="importacao"]').classList.toggle('sem-pendencia', !pendentes);
    ImportacaoQuadros.desenharRemover();
    ImportacaoQuadros.desenharResolvidas(leituras);
  },

  desenharRemover() {
    document.getElementById('pagConfirma').innerHTML = ImportacaoQuadros.confirmandoRemover ? `
      <div class="aviso err imp-pergunta">
        <span><b>Remover da lista?</b> As linhas lidas deste arquivo são apagadas.
          Os lançamentos já feitos ficam.</span>
        <button class="btn sm danger" type="button" data-acao="remover">Remover</button>
        <button class="btn sm ghost" type="button" data-acao="manter">Cancelar</button>
      </div>` : '';
  },

  valorDa(linha) {
    return {
      holerite: () => [linha.valor, linha.lancamentos.some((feito) => feito.sentido === 'ENTRADA')],
      boleto: () => [linha.valor, linha.valor < 0],
      fatura: () => [-linha.valor, linha.valor > 0],
      extrato: () => [linha.valor, linha.valor > 0],
    }[Importacao.aba]();
  },

  situacaoDa(linha) {
    if (linha.destino === 'IGNORADA') return 'IGNORADA';
    const semCategoria = linha.destino === 'LANCADA'
      && !linha.lancamentos.some((feito) => feito.categoria);
    return semCategoria ? 'PENDENTE' : 'LANCADA';
  },

  destinoDa(linha) {
    const feitos = linha.lancamentos;
    const categorias = [...new Set(feitos.map((feito) =>
      Importacao.nomeDaCategoria(String(feito.categoriaId)) || feito.categoria).filter(Boolean))];
    let frase = ImportacaoQuadros.DESTINOS[linha.destino];
    if (categorias.length && linha.destino !== 'TRANSFERENCIA') frase += ` → ${categorias.join(', ')}`;
    else if (linha.destino === 'LANCADA') frase += ' · SEM CATEGORIA, EM PENDÊNCIAS';

    const links = feitos.map((feito, i) => `<a class="link" href="#/extrato/${feito.id}">${
      feitos.length > 1 ? `lançamento ${i + 1}` : 'ver lançamento'}</a>`);
    if (linha.destino === 'IGNORADA' && ImportacaoQuadros.juntaPendentes(Importacao.aba)) {
      links.push('<button class="link" type="button" data-acao="desfazer-ignorada">desfazer</button>');
    }
    return `<span class="tele imp-sub${linha.destino === 'IGNORADA' ? ' imp-ignorada' : ' imp-classe'}">${
      [Formato.texto(frase), ...links].join(' · ')}</span>`;
  },

  desenharResolvidas(leituras) {
    const linhas = leituras.flatMap((leitura) => leitura.resolvidas.map((linha) => ({
      ...linha,
      documentoId: leitura.documentoId,
      data: linha.data || leitura.vencimento || leitura.dataPagamento,
    })));
    const n = linhas.length;
    document.getElementById('impResolvidas').classList.toggle('hidden', !n);
    document.getElementById('resContagem').innerHTML = `<b>${n}</b> LINHA${n > 1 ? 'S' : ''}`;
    document.getElementById('resLista').innerHTML = linhas.map((linha) => {
      const [valor, entrada] = ImportacaoQuadros.valorDa(linha);
      return `
      <div class="imp-linha resolvida${entrada ? ' credito' : ''}${linha.destino === 'IGNORADA' ? ' ignorada' : ''}"
           data-documento="${linha.documentoId}" data-posicao="${linha.linha}">
        ${Importacao.bolinha(ImportacaoQuadros.situacaoDa(linha))}
        <div>
          <span class="imp-desc">${Formato.texto(linha.descricao)}</span>
          <span class="tele imp-sub so-celular">${Formato.dia(linha.data)}</span>
          ${ImportacaoQuadros.destinoDa(linha)}
        </div>
        <span class="d">${Formato.dia(linha.data)}</span>
        <span class="v${entrada ? ' pos' : ''}">${Formato.dinheiro(valor)}</span>
      </div>`;
    }).join('');
  },

  async remover() {
    const [id] = Importacao.pagina.ids;
    ImportacaoQuadros.confirmandoRemover = false;
    try {
      await API.removerDocumentoImportado(Contexto.ambiente.id, id);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      ImportacaoQuadros.desenharRemover();
      Importacao.avisar(erro.paraGente());
      return;
    }
    Importacao.recado = { mensagem: 'Arquivo removido da lista. Os lançamentos ficaram.', tom: 'info' };
    window.location.hash = `#/importacao/${Importacao.aba}`;
  },

  async desfazerIgnorada(linha) {
    try {
      await API.ignorarLinhasImportadas(Contexto.ambiente.id, Number(linha.dataset.documento),
        [Number(linha.dataset.posicao)], false);
      Importacao.avisar('');
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
    }
    await Importacao.atualizar();
  },

  ligarOuvintes() {
    document.getElementById('quaAcoes').addEventListener('click', (evento) => {
      if (!evento.target.closest('[data-acao="so-pendentes"]')) return;
      ImportacaoQuadros.soPendentes = !ImportacaoQuadros.soPendentes;
      ImportacaoQuadros.desenhar();
      document.querySelector('#quaAcoes [data-acao="so-pendentes"]').focus();
    });

    document.getElementById('pagRemover').addEventListener('click', () => {
      ImportacaoQuadros.confirmandoRemover = true;
      ImportacaoQuadros.desenharRemover();
      document.querySelector('#pagConfirma [data-acao="manter"]').focus();
    });

    document.getElementById('pagConfirma').addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao) return;
      if (botao.dataset.acao === 'remover') {
        botao.disabled = true;
        await ImportacaoQuadros.remover();
      } else {
        ImportacaoQuadros.confirmandoRemover = false;
        ImportacaoQuadros.desenharRemover();
        document.getElementById('pagRemover').focus();
      }
    });

    document.getElementById('resLista').addEventListener('click', async (evento) => {
      const botao = evento.target.closest('[data-acao="desfazer-ignorada"]');
      if (!botao) return;
      botao.disabled = true;
      await ImportacaoQuadros.desfazerIgnorada(botao.closest('[data-posicao]'));
    });
  },
};
