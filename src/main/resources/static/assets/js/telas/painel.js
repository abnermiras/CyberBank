const Painel = {
  SIGLAS: ['JAN', 'FEV', 'MAR', 'ABR', 'MAI', 'JUN', 'JUL', 'AGO', 'SET', 'OUT', 'NOV', 'DEZ'],
  PASSO: { MES: 1, ANO: 12, DOZE: 12 },

  modo: 'DOZE',
  ate: null,
  foco: null,
  dados: null,
  arvore: [],
  abertas: new Set(),
  abertasMatriz: new Set(),
  ligado: false,

  async montar() {
    Painel.ligar();
    if (!Painel.ate) Painel.ate = Formato.hoje().slice(0, 7);
    await Painel.carregar();
  },

  ligar() {
    if (Painel.ligado) return;
    Painel.ligado = true;

    document.getElementById('painelModos').addEventListener('click', async (evento) => {
      const botao = evento.target.closest('[data-modo]');
      if (!botao || botao.dataset.modo === Painel.modo) return;
      Painel.modo = botao.dataset.modo;
      Painel.ate = Painel.ultimoMesDoModo(Painel.ate);
      Painel.foco = null;
      await Painel.carregar();
    });

    document.getElementById('painelAntes').addEventListener('click', () => Painel.andar(-1));
    document.getElementById('painelDepois').addEventListener('click', () => Painel.andar(1));

    document.getElementById('painelEvolucao').addEventListener('click', async (evento) => {
      const mes = evento.target.closest('[data-foco]');
      if (!mes || mes.dataset.foco === Painel.foco) return;
      Painel.foco = mes.dataset.foco;
      await Painel.carregar();
    });

    document.getElementById('painelCategorias').addEventListener('click', (evento) => {
      const abrir = evento.target.closest('[data-abrir]');
      if (!abrir) return;
      const id = abrir.dataset.abrir;
      if (Painel.abertas.has(id)) Painel.abertas.delete(id);
      else Painel.abertas.add(id);
      Painel.pintarCategorias();
    });

    document.getElementById('painelMatriz').addEventListener('click', (evento) => {
      const abrir = evento.target.closest('[data-abrir-matriz]');
      if (!abrir) return;
      const id = abrir.dataset.abrirMatriz;
      if (Painel.abertasMatriz.has(id)) Painel.abertasMatriz.delete(id);
      else Painel.abertasMatriz.add(id);
      Painel.pintarMatriz();
    });

    document.getElementById('painelMaiores').addEventListener('click', (evento) => {
      const linha = evento.target.closest('[data-lancamento]');
      if (linha) window.location.hash = `#/extrato/${linha.dataset.lancamento}`;
    });
  },

  mesMais(mes, quantos) {
    const [ano, numero] = mes.split('-').map(Number);
    const indice = ano * 12 + (numero - 1) + quantos;
    return `${Math.floor(indice / 12)}-${String((indice % 12) + 1).padStart(2, '0')}`;
  },

  corrente() {
    return Formato.hoje().slice(0, 7);
  },

  ultimoMesDoModo(mes) {
    if (Painel.modo !== 'ANO') return mes;
    const dezembro = `${mes.slice(0, 4)}-12`;
    return dezembro > Painel.corrente() ? Painel.corrente() : dezembro;
  },

  periodo() {
    if (Painel.modo === 'MES') return { de: Painel.ate, ate: Painel.ate };
    if (Painel.modo === 'ANO') return { de: `${Painel.ate.slice(0, 4)}-01`, ate: Painel.ate };
    return { de: Painel.mesMais(Painel.ate, -11), ate: Painel.ate };
  },

  async andar(sentido) {
    let destino = Painel.mesMais(Painel.ate, sentido * Painel.PASSO[Painel.modo]);
    if (Painel.modo === 'ANO') destino = Painel.ultimoMesDoModo(destino);
    if (destino > Painel.corrente()) destino = Painel.corrente();
    if (destino === Painel.ate) return;
    Painel.ate = destino;
    Painel.foco = null;
    await Painel.carregar();
  },

  async carregar() {
    const { de, ate } = Painel.periodo();
    const parametros = { de, ate };
    if (Painel.foco) parametros.foco = Painel.foco;

    try {
      const [dados, arvore] = await Promise.all([
        API.painel(Contexto.ambiente.id, parametros),
        API.arvoreDeCategorias(Contexto.ambiente.id),
      ]);
      Painel.dados = dados;
      Painel.arvore = arvore.itens;
    } catch (erro) {
      if (tratarFalha(erro)) return;
      document.getElementById('avisoPainel').innerHTML =
        `<div class="aviso err">${Formato.texto(erro.paraGente())}</div>`;
      return;
    }

    Painel.foco = Painel.dados.foco;
    document.getElementById('avisoPainel').innerHTML = '';
    Painel.pintarCabecalho();
    Painel.pintarNumeros();
    Painel.pintarEvolucao();
    Painel.pintarPatrimonio();
    ['painelEvolucao', 'painelPatrimonio'].forEach((id) => {
      const grafico = document.getElementById(id);
      grafico.scrollLeft = grafico.scrollWidth;
    });
    Painel.pintarCategorias();
    Painel.pintarComparacao();
    Painel.pintarMatriz();
    Painel.pintarMaiores();
  },

  sigla(mes) {
    return Painel.SIGLAS[Number(mes.slice(5, 7)) - 1];
  },

  siglaComAno(mes) {
    return `${Painel.sigla(mes)}/${mes.slice(2, 4)}`;
  },

  pintarCabecalho() {
    const { de, ate } = Painel.dados;
    document.getElementById('painelPeriodo').textContent = de === ate
      ? Formato.mes(de).toUpperCase()
      : `${Painel.siglaComAno(de)} → ${Painel.siglaComAno(ate)}`;

    document.querySelectorAll('#painelModos [data-modo]').forEach((botao) => {
      botao.classList.toggle('on', botao.dataset.modo === Painel.modo);
    });
    document.getElementById('painelDepois').disabled = ate >= Painel.corrente();
  },

  valor(id, centavos, comSinal) {
    const campo = document.getElementById(id);
    if (centavos === null || centavos === undefined) {
      campo.textContent = '—';
      return;
    }
    campo.textContent = Formato.dinheiro(centavos);
    if (comSinal) {
      campo.classList.toggle('pk', centavos < 0);
      campo.classList.toggle('lm', centavos > 0);
    }
  },

  pintarNumeros() {
    const totais = Painel.dados.totais;
    Painel.valor('pEntrou', totais.entrouCentavos);
    Painel.valor('pSaiu', totais.saiuCentavos);
    Painel.valor('pSobrou', totais.sobrouCentavos, true);
    Painel.valor('pPatrimonio', totais.patrimonioNoFimCentavos);

    document.getElementById('pGuardou').textContent =
      `GUARDOU ${Formato.dinheiro(totais.guardouCentavos)} · NÃO É GASTO`;

    const variacao = totais.patrimonioVariacaoCentavos;
    const alvo = document.getElementById('pVariacao');
    alvo.className = `sub ${variacao > 0 ? 'pos' : variacao < 0 ? 'neg' : ''}`;
    alvo.textContent = variacao === null
      ? 'SEM SALDO NO PERÍODO'
      : `${variacao > 0 ? '+' : ''}${Formato.dinheiro(variacao)} NO PERÍODO`;
  },

  rotuloDoMes(mes) {
    const primeiro = mes.mes === Painel.dados.de || mes.mes.endsWith('-01');
    return primeiro ? Painel.siglaComAno(mes.mes) : Painel.sigla(mes.mes);
  },

  pintarEvolucao() {
    const meses = Painel.dados.meses;
    const largura = 960;
    const altura = 230;
    const base = 190;
    const topo = 18;
    const coluna = largura / meses.length;
    const teto = Math.max(1, ...meses.flatMap((m) =>
      [m.entrouCentavos, m.saiuCentavos, m.guardouCentavos]));
    const escala = (centavos) => (Math.max(0, centavos) / teto) * (base - topo);
    const barra = Math.min(26, coluna * 0.26);

    const grupos = meses.map((mes, i) => {
      const x = i * coluna + coluna / 2;
      const emFoco = mes.mes === Painel.foco;
      const hEntrou = escala(mes.entrouCentavos);
      const hSaiu = escala(mes.saiuCentavos);
      const hGuardou = escala(mes.guardouCentavos);
      return `
        <g class="evo-mes${emFoco ? ' foco' : ''}" data-foco="${mes.mes}" role="button"
           tabindex="0" aria-label="Focar ${Formato.mes(mes.mes)}">
          <title>${Formato.mes(mes.mes)} — entrou ${Formato.dinheiro(mes.entrouCentavos)}, saiu ${Formato.dinheiro(mes.saiuCentavos)}, guardou ${Formato.dinheiro(mes.guardouCentavos)}, sobrou ${Formato.dinheiro(mes.sobrouCentavos)}</title>
          <rect class="alvo" x="${i * coluna}" y="0" width="${coluna}" height="${altura}"></rect>
          <rect class="b-entrou" x="${x - barra - 1}" y="${base - hEntrou}" width="${barra}" height="${hEntrou}"></rect>
          <rect class="b-saiu" x="${x + 1}" y="${base - hSaiu}" width="${barra}" height="${hSaiu}"></rect>
          ${hGuardou > 0 ? `<line class="b-guardou" x1="${x - barra - 4}" x2="${x + barra + 4}"
            y1="${base - hGuardou}" y2="${base - hGuardou}"></line>` : ''}
          ${mes.emCurso ? `<text class="curso" x="${x}" y="11">EM CURSO</text>` : ''}
          <text class="rot" x="${x}" y="${base + 18}">${Painel.rotuloDoMes(mes)}</text>
          <text class="sob ${mes.sobrouCentavos < 0 ? 'neg' : ''}" x="${x}" y="${base + 33}"
            >${Painel.compacto(mes.sobrouCentavos)}</text>
        </g>`;
    }).join('');

    document.getElementById('painelEvolucao').innerHTML = `
      <svg class="evo" viewBox="0 0 ${largura} ${altura}" preserveAspectRatio="xMidYMid meet"
           role="img" aria-label="Entrou, saiu e guardou por mês">
        <line class="eixo" x1="0" x2="${largura}" y1="${base}" y2="${base}"></line>
        ${grupos}
      </svg>`;
  },

  compacto(centavos) {
    const reais = centavos / 100;
    const absoluto = Math.abs(reais);
    const sinal = reais < 0 ? '−' : '';
    if (absoluto >= 1000000) return `${sinal}${(absoluto / 1000000).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} mi`;
    if (absoluto >= 1000) return `${sinal}${(absoluto / 1000).toLocaleString('pt-BR', { maximumFractionDigits: 1 })} mil`;
    return `${sinal}${absoluto.toLocaleString('pt-BR', { maximumFractionDigits: 0 })}`;
  },

  pintarPatrimonio() {
    const meses = Painel.dados.meses;
    const comSaldo = meses.filter((m) => m.patrimonioNoFimCentavos !== null);
    const alvo = document.getElementById('painelPatrimonio');

    if (!comSaldo.length) {
      alvo.innerHTML = '<div class="vazio">Nenhum mês do período tem saldo ainda: o Painel não projeta o futuro.</div>';
      return;
    }

    const largura = 960;
    const altura = 220;
    const esquerda = 74;
    const base = 185;
    const topo = 16;
    const coluna = (largura - esquerda) / meses.length;
    const valores = comSaldo.flatMap((m) =>
      [m.patrimonioNoFimCentavos, m.emCaixaNoFimCentavos, m.guardadoNoFimCentavos]);
    const minimo = Math.min(0, ...valores);
    const maximo = Math.max(1, ...valores);
    const y = (centavos) => base - ((centavos - minimo) / (maximo - minimo)) * (base - topo);
    const x = (i) => esquerda + i * coluna + coluna / 2;

    const linha = (campo, classe) => {
      const pontos = meses
        .map((m, i) => (m[campo] === null ? null : `${x(i).toFixed(1)},${y(m[campo]).toFixed(1)}`))
        .filter(Boolean);
      return pontos.length > 1
        ? `<polyline class="${classe}" points="${pontos.join(' ')}"></polyline>`
        : '';
    };

    const pontos = meses.map((m, i) => (m.patrimonioNoFimCentavos === null ? '' : `
      <circle class="p-ponto" cx="${x(i)}" cy="${y(m.patrimonioNoFimCentavos)}" r="3">
        <title>${Formato.mes(m.mes)} — patrimônio ${Formato.dinheiro(m.patrimonioNoFimCentavos)}, em caixa ${Formato.dinheiro(m.emCaixaNoFimCentavos)}, guardado ${Formato.dinheiro(m.guardadoNoFimCentavos)}</title>
      </circle>`)).join('');

    const ultimo = comSaldo[comSaldo.length - 1];
    const iUltimo = meses.indexOf(ultimo);

    alvo.innerHTML = `
      <svg class="patri" viewBox="0 0 ${largura} ${altura}" preserveAspectRatio="xMidYMid meet"
           role="img" aria-label="Patrimônio, em caixa e guardado no fim de cada mês">
        <text class="esc" x="${esquerda - 8}" y="${y(maximo) + 4}">${Painel.compacto(maximo)}</text>
        <text class="esc" x="${esquerda - 8}" y="${y(minimo) + 4}">${Painel.compacto(minimo)}</text>
        ${minimo < 0 ? `<line class="zero" x1="${esquerda}" x2="${largura}" y1="${y(0)}" y2="${y(0)}"></line>` : ''}
        <line class="eixo" x1="${esquerda}" x2="${largura}" y1="${base}" y2="${base}"></line>
        ${linha('emCaixaNoFimCentavos', 'l-caixa')}
        ${linha('guardadoNoFimCentavos', 'l-guardado')}
        ${linha('patrimonioNoFimCentavos', 'l-patrimonio')}
        ${pontos}
        <text class="ult" x="${x(iUltimo)}" y="${y(ultimo.patrimonioNoFimCentavos) - 10}"
          >${Painel.compacto(ultimo.patrimonioNoFimCentavos)}</text>
        ${meses.map((m, i) => `<text class="rot" x="${x(i)}" y="${base + 20}">${
          m.mes === Painel.dados.de || m.mes.endsWith('-01') ? Painel.siglaComAno(m.mes) : Painel.sigla(m.mes)}</text>`).join('')}
      </svg>`;
  },

  linkDoExtrato(categoriaId, de, ate) {
    const consulta = new URLSearchParams({ categoria: categoriaId, de, ate });
    return `#/extrato?${consulta}`;
  },

  pintarCategorias() {
    const linhas = Painel.dados.categorias;
    const total = Painel.dados.totais.saiuCentavos;
    const teto = Math.max(1, ...linhas.map((l) => l.totalCentavos));
    document.getElementById('painelGastoTotal').textContent = Formato.dinheiro(total);

    document.getElementById('painelCategorias').innerHTML = linhas.length
      ? linhas.map((linha) => Painel.barra(linha, teto, total, false)).join('')
      : '<div class="vazio">O período não teve gasto.</div>';
  },

  barra(linha, teto, total, ehFilha, tomDaRaiz) {
    const { de, ate } = Painel.dados;
    const semCategoria = linha.categoriaId === null;
    const tom = tomDaRaiz || (semCategoria ? 'var(--muted)' : Formato.tom(linha.cor));
    const fatia = total > 0 && linha.totalCentavos > 0
      ? Math.round((linha.totalCentavos / total) * 100) : 0;
    const largura = linha.totalCentavos > 0 ? Math.max(3, (linha.totalCentavos / teto) * 100) : 0;
    const chave = String(linha.categoriaId);
    const aberta = Painel.abertas.has(chave);
    const temFilhas = !ehFilha && linha.filhas && linha.filhas.length > 0;
    const nome = semCategoria ? 'Sem categoria' : Formato.texto(linha.nome);

    return `
      <div class="catrow${semCategoria ? ' sem' : ''}${ehFilha ? ' filha' : ''}" style="--k:${tom}">
        <span class="nome">${temFilhas
          ? `<button class="abre-filhas" type="button" data-abrir="${chave}"
               aria-expanded="${aberta}">${aberta ? '▾' : '▸'} ${nome}</button>`
          : nome}</span>
        <span class="vlr${linha.totalCentavos < 0 ? ' neg' : ''}">${Formato.dinheiro(linha.totalCentavos)}
          ${semCategoria ? '' : `<a class="ir" href="${Painel.linkDoExtrato(linha.categoriaId, de, ate)}"
            aria-label="Ver ${nome} no Extrato">→</a>`}</span>
        <span class="bar"><i style="width:${largura}%"></i></span>
        <span class="meta">
          <span>${linha.lancamentos} LANÇAMENTO${linha.lancamentos === 1 ? '' : 'S'}</span>
          <span>${linha.totalCentavos < 0 ? 'ESTORNO MAIOR QUE O GASTO' : `${fatia}% DO PERÍODO`}</span>
        </span>
      </div>
      ${temFilhas && aberta
        ? `<div class="filhas">${linha.filhas.map((filha) =>
          Painel.barra(filha, teto, total, true, tom)).join('')}</div>`
        : ''}`;
  },

  pintarComparacao() {
    const comparacao = Painel.dados.comparacao;
    const emCurso = Painel.dados.meses.some((m) => m.mes === comparacao.foco && m.emCurso);
    document.getElementById('painelFoco').textContent =
      `${Formato.mes(comparacao.foco).toUpperCase()} × MÉDIA DE ${comparacao.mesesNaMedia} ${comparacao.mesesNaMedia === 1 ? 'MÊS' : 'MESES'}`;
    const alvo = document.getElementById('painelComparacao');
    const aviso = emCurso
      ? `<div class="aviso-curso tele">${Formato.mes(comparacao.foco).toUpperCase()} AINDA ESTÁ EM CURSO:
          O MÊS ESTÁ INCOMPLETO E A MÉDIA É DE MESES INTEIROS</div>`
      : '';

    if (!comparacao.compara) {
      alvo.innerHTML = `<div class="vazio">A média precisa de pelo menos <b>3 meses</b> de
        histórico antes de ${Formato.mes(comparacao.foco)}, e este ambiente tem
        ${comparacao.mesesNaMedia}. Uma média de poucos meses é quase o próprio mês — o Painel
        não inventa número.</div>`;
      return;
    }

    if (!comparacao.linhas.length) {
      alvo.innerHTML = '<div class="vazio">Nem o mês nem a média tiveram gasto.</div>';
      return;
    }

    alvo.innerHTML = aviso + comparacao.linhas.map((linha) => {
      const subiu = linha.diferencaCentavos > 0;
      const tom = linha.categoriaId === null ? 'var(--muted)' : Formato.tom(linha.cor);
      const percentual = linha.diferencaPercentual === null
        ? 'NOVA'
        : `${linha.diferencaPercentual > 0 ? '+' : ''}${linha.diferencaPercentual}%`;
      return `
        <div class="comp-linha" style="--k:${tom}">
          <span class="nome">${linha.categoriaId === null ? 'Sem categoria' : Formato.texto(linha.nome)}</span>
          <span class="dif ${subiu ? 'neg' : linha.diferencaCentavos < 0 ? 'pos' : ''}">
            ${subiu ? '+' : ''}${Formato.dinheiro(linha.diferencaCentavos)} <small>${percentual}</small></span>
          <span class="tele">NO MÊS ${Formato.dinheiro(linha.noMesCentavos)} · MÉDIA ${Formato.dinheiro(linha.mediaCentavos)}</span>
        </div>`;
    }).join('');
  },

  pintarMatriz() {
    const { meses, categorias } = Painel.dados;
    const alvo = document.getElementById('painelMatriz');

    if (!categorias.length) {
      alvo.innerHTML = '<div class="vazio">O período não teve gasto.</div>';
      return;
    }

    const cabecalho = meses.map((m) =>
      `<th scope="col" class="${m.mes === Painel.foco ? 'foco' : ''}">${Painel.siglaComAno(m.mes)}</th>`).join('');

    const corpo = categorias.map((linha) => Painel.linhaDaMatriz(linha)).join('');

    alvo.innerHTML = `
      <table class="matriz">
        <thead><tr><th scope="col">CATEGORIA</th>${cabecalho}<th scope="col">TOTAL</th></tr></thead>
        <tbody>${corpo}</tbody>
      </table>`;
  },

  linhaDaMatriz(linha, raiz) {
    const { meses, de, ate } = Painel.dados;
    const ehFilha = Boolean(raiz);
    const semCategoria = linha.categoriaId === null;
    const diretoNaRaiz = ehFilha && linha.categoriaId === raiz.categoriaId;
    const tom = ehFilha ? raiz.tom : (semCategoria ? 'var(--muted)' : Formato.tom(linha.cor));
    const nome = semCategoria ? 'Sem categoria'
      : diretoNaRaiz ? `Direto em ${Formato.texto(raiz.nome)}`
        : Formato.texto(linha.nome);
    const comLink = !semCategoria && !diretoNaRaiz;
    const chave = String(linha.categoriaId);
    const temFilhas = !ehFilha && linha.filhas && linha.filhas.length > 0;
    const aberta = temFilhas && Painel.abertasMatriz.has(chave);

    const maior = Math.max(1, ...linha.porMes);
    const celulas = linha.porMes.map((valor, i) => {
      const mes = meses[i].mes;
      const intensidade = valor > 0 ? Math.round(ehFilha ? 8 + (valor / maior) * 32 : 12 + (valor / maior) * 58) : 0;
      const conteudo = valor === 0 ? '·' : Painel.compacto(valor);
      const estilo = intensidade ? ` style="background:color-mix(in srgb, ${tom} ${intensidade}%, transparent)"` : '';
      const titulo = `${nome} · ${Formato.mes(mes)}: ${Formato.dinheiro(valor)}`;
      return !comLink || valor === 0
        ? `<td class="${valor < 0 ? 'neg' : ''}"${estilo} title="${titulo}">${conteudo}</td>`
        : `<td class="${valor < 0 ? 'neg' : ''}"${estilo}><a href="${Painel.linkDoExtrato(linha.categoriaId, mes, mes)}"
            title="${titulo}">${conteudo}</a></td>`;
    }).join('');

    const cabeca = temFilhas
      ? `<button class="abre-filhas" type="button" data-abrir-matriz="${chave}"
           aria-expanded="${aberta}">${aberta ? '▾' : '▸'} ${nome}</button>`
      : nome;

    const propria = `
      <tr class="${ehFilha ? 'filha' : ''}${aberta ? ' aberta' : ''}" style="--k:${tom}">
        <th scope="row">${cabeca}</th>
        ${celulas}
        <td class="total">${comLink
          ? `<a href="${Painel.linkDoExtrato(linha.categoriaId, de, ate)}">${Painel.compacto(linha.totalCentavos)}</a>`
          : Painel.compacto(linha.totalCentavos)}</td>
      </tr>`;

    if (!aberta) return propria;
    const contexto = { categoriaId: linha.categoriaId, nome: linha.nome, tom };
    return propria + linha.filhas.map((filha) => Painel.linhaDaMatriz(filha, contexto)).join('');
  },

  nomeDaCategoria(categoriaId) {
    for (const raiz of Painel.arvore) {
      if (raiz.id === categoriaId) return raiz.nome;
      const filha = (raiz.filhas || []).find((f) => f.id === categoriaId);
      if (filha) return `${raiz.nome} · ${filha.nome}`;
    }
    return null;
  },

  pintarMaiores() {
    const maiores = Painel.dados.maiores;
    const alvo = document.getElementById('painelMaiores');

    if (!maiores.length) {
      alvo.innerHTML = '<div class="vazio">Nenhum gasto no período.</div>';
      return;
    }

    alvo.innerHTML = maiores.map((gasto, i) => {
      const categoria = gasto.categoriaId === null ? null : Painel.nomeDaCategoria(gasto.categoriaId);
      const outroMes = gasto.competencia !== gasto.dataEvento.slice(0, 7);
      return `
        <article class="maior abre" data-lancamento="${gasto.id}" role="button" tabindex="0"
                 aria-label="Abrir ${Formato.texto(gasto.descricao)}">
          <span class="pos-n tele">${String(i + 1).padStart(2, '0')}</span>
          <div class="corpo">
            <div class="desc">${Formato.texto(gasto.descricao)}</div>
            <div class="tele">${Formato.dia(gasto.dataEvento)}${categoria
              ? ` · ${Formato.texto(categoria)}` : ' · SEM CATEGORIA'}${outroMes
              ? ` · CONTA EM ${Painel.siglaComAno(gasto.competencia)}` : ''}</div>
          </div>
          <span class="vlr neg">${Formato.dinheiro(gasto.valorCentavos)}</span>
        </article>`;
    }).join('');
  },
};

document.addEventListener('categorias:mudaram', (evento) => {
  Painel.arvore = evento.detail.arvore;
});
