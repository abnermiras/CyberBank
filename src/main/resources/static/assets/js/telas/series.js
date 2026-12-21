const Series = {
  dados: null,
  contas: [],
  meios: [],
  arvore: [],
  excluindo: null,
  editando: null,
  previa: null,
  espera: null,
  ligado: false,

  async montar() {
    try {
      const [series, contas, meios, arvore] = await Promise.all([
        API.series(Contexto.ambiente.id),
        API.listarContas(Contexto.ambiente.id),
        API.listarMeios(Contexto.ambiente.id),
        API.arvoreDeCategorias(Contexto.ambiente.id),
      ]);
      Series.dados = series;
      Series.contas = contas.itens;
      Series.meios = meios.itens;
      Series.arvore = arvore.itens.filter((raiz) => !raiz.sistema);
      Series.excluindo = null;
      Series.ligar();
    } catch (erro) {
      if (tratarFalha(erro)) return;
      document.getElementById('seriesCorpo').innerHTML =
        `<div class="aviso err">${Formato.texto(erro.paraGente())}</div>`;
      return;
    }
    Series.desenhar();
  },

  desenhar() {
    const recorrencias = Series.dados.recorrencias;
    const parcelamentos = Series.dados.parcelamentos;
    const ativas = recorrencias.filter((r) => r.ativa);
    const emAberto = parcelamentos.filter((p) => p.restanteCentavos > 0);

    const porMes = ativas.reduce((soma, r) => soma + r.valorCentavos, 0);
    const restante = emAberto.reduce((soma, p) => soma + p.restanteCentavos, 0);

    document.getElementById('seriesCorpo').innerHTML = `
      <div class="grid3">
        <div class="panel metric">
          <span class="lbl">Assinaturas por mês</span>
          <span class="val ac">${Formato.dinheiro(porMes)}</span>
          <span class="sub">${Series.contagem(ativas.length, 'ATIVA', 'ATIVAS')} · NÃO ACABA</span>
        </div>
        <div class="panel metric">
          <span class="lbl">Parcelas a vencer</span>
          <span class="val cy">${Formato.dinheiro(restante)}</span>
          <span class="sub">${Series.contagem(emAberto.length, 'COMPRA EM ABERTO',
            'COMPRAS EM ABERTO')} · ACABA</span>
        </div>
        <div class="panel metric">
          <span class="lbl">Comprometido no mês</span>
          <span class="val">${Formato.dinheiro(porMes + Series.parcelaDoMes(emAberto))}</span>
          <span class="sub">ASSINATURAS MAIS A PARCELA DE CADA COMPRA</span>
        </div>
      </div>

      <div class="grupo-de-series">
        <div class="eyebrow">Recorrências // o que não acaba</div>
        <span class="contagem">${Series.contagem(recorrencias.length, 'SÉRIE', 'SÉRIES')}</span>
      </div>
      ${recorrencias.length
        ? `<div class="seriegrid">${recorrencias.map(Series.cartaoDaRecorrencia).join('')}</div>`
        : `<div class="vazio">Nenhuma assinatura ainda. No <b>+</b>, aba <b>CRÉDITO</b>,
            escolha <b>RECORRENTE</b> e diga o dia do mês — é lá que se cadastra a Netflix,
            e não aqui.</div>`}
      <p class="rodape-regra">Recorrência são <b>N eventos independentes</b> sem fim. Junho a
        R$ 39,90 e julho a R$ 55,00 são <b>dois fatos verdadeiros</b>, e é por isso que ela não
        tem valor total. Só existe a ocorrência do <b>ciclo aberto</b>: cada fechamento de
        fatura lança a do ciclo seguinte, uma por vez.</p>

      <div class="grupo-de-series parcelada">
        <div class="eyebrow">Parcelamentos // o que acaba</div>
        <span class="contagem">${Series.contagem(parcelamentos.length, 'COMPRA', 'COMPRAS')}</span>
      </div>
      ${parcelamentos.length
        ? `<div class="seriegrid">${parcelamentos.map(Series.cartaoDoParcelamento).join('')}</div>`
        : `<div class="vazio">Nenhuma compra parcelada. No <b>+</b>, aba <b>CRÉDITO</b>,
            escolha <b>PARCELADO</b> e diga em quantas vezes.</div>`}
      <p class="rodape-regra">Parcelamento é <b>uma compra só</b>, dividida em N. R$ 5.000 em
        10x continua sendo R$ 5.000 — as parcelas nascem <b>todas juntas</b> e provisionadas na
        data da compra, cada uma na fatura do seu mês. Quando a loja estorna, ela devolve o
        <b>total de uma vez</b> e as parcelas seguem correndo.</p>

      <p class="rodape-regra mt28"><b>Editar e cancelar assinatura</b> ainda não existem.
        Quando existirem, a recorrência vai <b>perguntar</b> se muda só o futuro ou o passado
        também; o parcelamento altera todas as parcelas e não pergunta.</p>`;
  },

  cartaoDaRecorrencia(r) {
    const encerrada = !r.ativa;

    return `
      <article class="panel serie${encerrada ? ' encerrada' : ''}">
        <span class="corner tr"></span>
        <div class="hstack between gap10">
          <span class="serie-tipo">Recorrência</span>
          ${encerrada
            ? '<span class="tag inativa">CANCELADA</span>'
            : '<span class="tag prev">PERGUNTA AO EDITAR</span>'}
        </div>

        <div class="serie-nome">${Formato.texto(r.descricao)}</div>

        <div class="metric">
          <span class="lbl">Valor por ocorrência</span>
          <span class="val ac">${Formato.dinheiro(r.valorCentavos)}</span>
          <span class="sub">TODO DIA ${r.dia} · ${encerrada ? 'DESLIGADA' : 'SEM DATA DE FIM'}</span>
        </div>

        <div class="serie-dados">
          ${Formato.texto(Series.rotuloDoMeio(r.meioId))}<br>
          ATIVA DESDE <b>${Formato.dia(r.inicio)}</b> ·
          <b>${r.ocorrenciasLancadas}</b> ${r.ocorrenciasLancadas === 1 ? 'COBRANÇA' : 'COBRANÇAS'} ·
          JÁ COBRADO <b>${Formato.dinheiro(r.jaCobradoCentavos)}</b>
        </div>
        ${r.proximaCobrancaEm
          ? `<div class="serie-proxima">▸ PRÓXIMA COBRANÇA ${Formato.dia(r.proximaCobrancaEm)}
             · AINDA NÃO COBRADA</div>`
          : '<div class="serie-dados">SEM OCORRÊNCIA NO CICLO ABERTO</div>'}
      </article>`;
  },

  cartaoDoParcelamento(p) {
    const quitado = p.restanteCentavos <= 0;
    const faltam = p.parcelas - p.parcelasLiquidadas;
    const porParcela = Math.round(p.valorDaCompraCentavos / p.parcelas);
    const andamento = Math.round((p.parcelasLiquidadas / p.parcelas) * 100);

    return `
      <article class="panel serie parcelada${quitado ? ' encerrada' : ''}">
        <span class="corner tr"></span>
        <div class="hstack between gap10">
          <span class="serie-tipo">Parcelamento</span>
          ${quitado
            ? '<span class="tag real">QUITADA</span>'
            : '<span class="tag transf">ALTERA TODAS</span>'}
        </div>

        <div class="serie-nome">${Formato.texto(p.descricao)}</div>

        <div class="metric">
          <span class="lbl">Valor total da compra</span>
          <span class="val cy">${Formato.dinheiro(p.valorDaCompraCentavos)}</span>
          <span class="sub">${p.parcelas}X DE ${Formato.dinheiro(porParcela)}</span>
        </div>

        <div class="bar"><i style="width:${andamento}%"></i></div>

        <div class="serie-dados">
          <b>${p.parcelasLiquidadas}</b> DE <b>${p.parcelas}</b> PAGAS ·
          ${quitado
            ? 'NADA A VENCER'
            : `FALTAM <b>${faltam}</b>, DE <b>${Formato.dinheiro(p.restanteCentavos)}</b>`}<br>
          ${Formato.texto(Series.rotuloDoMeio(p.meioId))} ·
          COMPRA DE <b>${Formato.dia(p.dataDaCompra)}</b>
        </div>
        ${p.proximaParcelaEm && !quitado
          ? `<div class="serie-proxima">▸ PRÓXIMA PARCELA ${Formato.dia(p.proximaParcelaEm)}</div>`
          : ''}
        ${Series.acoesDoParcelamento(p)}
      </article>`;
  },

  acoesDoParcelamento(p) {
    if (Series.excluindo === p.id) {
      return `<div class="det-acoes so-escrita">
          <span class="tele" style="color:var(--pink)">Exclui a compra e as ${p.parcelas}
            parcelas, como se nunca tivesse existido. Se a loja devolveu o dinheiro, isso é
            estorno, não exclusão.</span>
          <button class="btn sm danger" type="button" data-serie="excluir" data-id="${p.id}">Confirmar</button>
          <button class="btn sm ghost" type="button" data-serie="cancelar">Cancelar</button>
        </div>`;
    }
    return `<div class="det-acoes so-escrita">
        <button class="btn sm" type="button" data-serie="editar" data-id="${p.id}">Editar</button>
        <button class="btn sm danger" type="button" data-serie="confirmar" data-id="${p.id}">Excluir</button>
      </div>`;
  },

  ligar() {
    if (Series.ligado) return;
    Series.ligado = true;

    document.getElementById('seriesCorpo').addEventListener('click', (evento) => {
      const botao = evento.target.closest('[data-serie]');
      if (!botao) return;
      const id = Number(botao.dataset.id);
      const acao = botao.dataset.serie;
      if (acao === 'confirmar') { Series.excluindo = id; Series.desenhar(); }
      if (acao === 'cancelar') { Series.excluindo = null; Series.desenhar(); }
      if (acao === 'excluir') Series.excluir(id, botao);
      if (acao === 'editar') Series.abrirEdicao(id);
    });

    const modal = document.getElementById('modalSerie');
    document.getElementById('btnFecharSerie').addEventListener('click', Series.fecharEdicao);
    modal.addEventListener('click', (evento) => {
      if (evento.target.id === 'modalSerie') Series.fecharEdicao();
      if (evento.target.id === 'serieSalvar') Series.salvar();
    });
    modal.addEventListener('input', (evento) => {
      if (evento.target.id === 'serieValor') Series.agendarPrevia();
    });
    document.addEventListener('keydown', (evento) => {
      if (evento.key === 'Escape' && !modal.hidden) Series.fecharEdicao();
    });
  },

  async excluir(id, botao) {
    botao.disabled = true;
    try {
      await API.excluirParcelamento(Contexto.ambiente.id, id);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      botao.disabled = false;
      alert(erro.paraGente());
      return;
    }
    await Series.montar();
  },

  abrirEdicao(id) {
    const p = Series.dados.parcelamentos.find((umo) => umo.id === id);
    if (!p) return;
    Series.editando = p;
    Series.previa = null;

    document.getElementById('serieCorpo').innerHTML = `
      ${p.primeiraParcela > 1
        ? `<div class="aviso err">Este parcelamento nasceu de uma parcela importada: o valor
            da compra e a data foram <b>estimados</b>. Confira com a fatura.</div>`
        : ''}
      <div class="tele" style="margin-bottom:12px">${p.parcelas}X · COMPRA DE ${Formato.dia(p.dataDaCompra)} ·
        ALTERA AS ${p.parcelas - p.primeiraParcela + 1} PARCELAS QUE EXISTEM</div>
      <div class="row">
        <div class="field">
          <label for="serieValor">Valor da compra</label>
          <input id="serieValor" type="text" inputmode="decimal"
            value="${Series.paraCampo(p.valorDaCompraCentavos)}">
        </div>
        <div class="field">
          <label for="serieCategoria">Categoria</label>
          <select id="serieCategoria">${Series.opcoesDeCategoria(p.categoriaId)}</select>
        </div>
      </div>
      <div class="field mt10">
        <label for="serieDescricao">Descrição</label>
        <input id="serieDescricao" type="text" maxlength="200"
          value="${Formato.texto(p.descricao)}">
      </div>
      <div id="seriePrevia" class="mt10"></div>
      <div class="det-acoes">
        <span class="tele" id="serieErro" style="color:var(--pink)"></span>
        <button class="btn sm primary" type="button" id="serieSalvar">Salvar</button>
      </div>`;

    document.getElementById('modalSerie').hidden = false;
    Series.desenharPrevia();
  },

  fecharEdicao() {
    clearTimeout(Series.espera);
    Series.editando = null;
    document.getElementById('modalSerie').hidden = true;
  },

  paraCampo(centavos) {
    return (centavos / 100).toFixed(2).replace('.', ',');
  },

  opcoesDeCategoria(atual) {
    const raizes = Series.arvore.filter((raiz) => raiz.sentido === 'SAIDA'
      && (!raiz.inativa || raiz.id === atual || raiz.filhas.some((f) => f.id === atual)));
    const opcao = (c) => `<option value="${c.id}"${c.id === atual ? ' selected' : ''}>
      ${Formato.texto(c.nome)}</option>`;

    return (atual ? '' : '<option value="">— sem categoria —</option>')
      + raizes.filter((raiz) => raiz.escolhivel || raiz.id === atual).map(opcao).join('')
      + raizes.map((raiz) => {
        const filhas = raiz.filhas.filter((f) => f.escolhivel || f.id === atual);
        if (!filhas.length) return '';
        return `<optgroup label="${Formato.texto(raiz.nome)}">${filhas.map(opcao).join('')}</optgroup>`;
      }).join('');
  },

  agendarPrevia() {
    clearTimeout(Series.espera);
    Series.espera = setTimeout(Series.buscarPrevia, 350);
  },

  async buscarPrevia() {
    const p = Series.editando;
    if (!p) return;
    const valor = Formato.centavos(document.getElementById('serieValor').value);
    if (!valor || valor <= 0 || valor === p.valorDaCompraCentavos) {
      Series.previa = null;
      Series.desenharPrevia();
      return;
    }
    try {
      const previa = await API.previaDoParcelamento(Contexto.ambiente.id, p.id, valor);
      if (Series.editando !== p) return;
      Series.previa = previa;
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Series.previa = null;
      document.getElementById('serieErro').textContent = erro.paraGente();
    }
    Series.desenharPrevia();
  },

  desenharPrevia() {
    const alvo = document.getElementById('seriePrevia');
    const salvar = document.getElementById('serieSalvar');
    const previa = Series.previa;
    document.getElementById('serieErro').textContent = '';

    if (!previa || !previa.faturas.length) {
      alvo.innerHTML = '<p class="rodape-regra">Nenhuma fatura muda de total. Categoria e '
        + 'descrição passam para todas as parcelas.</p>';
      salvar.textContent = 'Salvar';
      return;
    }

    const pagas = previa.faturas.filter((f) => f.paga).length;
    salvar.textContent = pagas
      ? `Salvar e alterar ${pagas} ${pagas === 1 ? 'fatura paga' : 'faturas pagas'}`
      : 'Salvar';

    alvo.innerHTML = `
      <div class="eyebrow">Faturas que mudam // ${Formato.dinheiro(previa.valorAntes)} →
        ${Formato.dinheiro(previa.valorDepois)}</div>
      <table class="serie-previa">
        <thead><tr><th>Fatura</th><th>Situação</th><th class="num">Antes</th>
          <th class="num">Depois</th><th class="num">Diferença</th></tr></thead>
        <tbody>${previa.faturas.map((f) => `
          <tr class="${f.paga ? 'paga' : ''}">
            <td>${Formato.mes(f.competencia)}</td>
            <td>${f.paga ? 'PAGA' : Formato.texto(f.status)}</td>
            <td class="num">${Formato.dinheiro(f.totalAntes)}</td>
            <td class="num">${Formato.dinheiro(f.totalDepois)}</td>
            <td class="num">${f.diferenca > 0 ? '+' : ''}${Formato.dinheiro(f.diferenca)}</td>
          </tr>`).join('')}</tbody>
      </table>
      ${pagas
        ? `<p class="rodape-regra" style="color:var(--pink)">O pagamento não é tocado: se o
            total subiu, a diferença rola para a fatura aberta; se caiu, vira crédito no
            cartão.</p>`
        : ''}`;
  },

  async salvar() {
    const p = Series.editando;
    const valor = Formato.centavos(document.getElementById('serieValor').value);
    const categoria = document.getElementById('serieCategoria').value;
    const descricao = document.getElementById('serieDescricao').value.trim();
    const corpo = {};
    if (valor !== p.valorDaCompraCentavos) corpo.valor = valor;
    if (categoria && Number(categoria) !== p.categoriaId) corpo.categoriaId = Number(categoria);
    if (descricao !== p.descricao) corpo.descricao = descricao;
    if (!Object.keys(corpo).length) { Series.fecharEdicao(); return; }

    const botao = document.getElementById('serieSalvar');
    botao.disabled = true;
    try {
      await API.editarParcelamento(Contexto.ambiente.id, p.id, corpo);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      botao.disabled = false;
      document.getElementById('serieErro').textContent = erro.paraGente();
      return;
    }
    Series.fecharEdicao();
    await Series.montar();
  },

  parcelaDoMes(parcelamentos) {
    return parcelamentos.reduce((soma, p) =>
      soma + Math.round(p.valorDaCompraCentavos / p.parcelas), 0);
  },

  rotuloDoMeio(meioId) {
    const meio = Series.meios.find((m) => m.id === meioId);
    return meio ? Contas.identidadeDoMeio(meio, Series.contas) : '—';
  },

  contagem(quantos, singular, plural) {
    return quantos === 1 ? `1 ${singular}` : `${quantos} ${plural}`;
  },
};

document.addEventListener('categorias:mudaram', (evento) => {
  Series.arvore = evento.detail.arvore.filter((raiz) => !raiz.sistema);
});
