const Importacao = {
  TAMANHO_MAXIMO: 2 * 1024 * 1024,
  TIPOS: {
    BOLETO_CONDOMINIO_NEON: 'Boleto Condomínio - Neon',
    HOLERITE: 'Holerite',
    FATURA_OFX: 'Fatura de cartão (OFX)',
    EXTRATO_OFX: 'Extrato de conta (OFX)',
  },

  contas: [],
  meios: [],
  arvore: [],
  tipo: '',
  meioId: '',
  arquivos: [],
  documentos: [],
  itens: [],
  abertos: new Set(),
  lancado: 0,
  categoriaId: '',
  confirmandoLancar: false,
  ocupado: false,
  ligado: false,

  async montar() {
    if (!Importacao.ligado) {
      Importacao.ligarOuvintes();
      Importacao.ligado = true;
    }
    Importacao.tipo = '';
    Importacao.meioId = '';
    Importacao.recomecar();
    ImportacaoHolerite.zerar();
    ImportacaoFaturaOfx.zerar();
    ImportacaoExtratoOfx.zerar();

    const soLeitura = Contexto.ambiente.papel === 'LEITOR';
    document.getElementById('impSoLeitura').classList.toggle('hidden', !soLeitura);
    document.getElementById('impDocumento').classList.toggle('hidden', soLeitura);
    if (soLeitura) return;

    try {
      const [contas, meios, arvore] = await Promise.all([
        API.listarContas(Contexto.ambiente.id),
        API.listarMeios(Contexto.ambiente.id),
        API.arvoreDeCategorias(Contexto.ambiente.id),
      ]);
      Importacao.contas = contas.itens;
      Importacao.meios = meios.itens;
      Importacao.arvore = arvore.itens.filter((raiz) => !raiz.sistema);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
      return;
    }
    Importacao.desenharEtapas();
  },

  recomecar() {
    Importacao.arquivos = [];
    Importacao.documentos = [];
    Importacao.itens = [];
    Importacao.abertos = new Set();
    Importacao.lancado = 0;
    Importacao.categoriaId = '';
    Importacao.confirmandoLancar = false;
    document.getElementById('impArquivo').value = '';
    document.getElementById('impLeitura').classList.add('hidden');
    Importacao.desenharArquivos();
    Importacao.avisar('');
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
    const comDocumento = Importacao.documentos.length > 0;
    const travado = comDocumento || Importacao.ocupado || ImportacaoHolerite.travado()
      || ImportacaoFaturaOfx.travado() || ImportacaoExtratoOfx.travado();

    const tipo = document.getElementById('impTipo');
    tipo.value = Importacao.tipo;
    tipo.disabled = travado;

    const proprias = {
      HOLERITE: ImportacaoHolerite,
      FATURA_OFX: ImportacaoFaturaOfx,
      EXTRATO_OFX: ImportacaoExtratoOfx,
    };
    const propria = proprias[Importacao.tipo];
    const quantos = { HOLERITE: 'VÁRIOS HOLERITES DE UMA VEZ' };
    document.getElementById('impQuantos').textContent = quantos[Importacao.tipo]
      || (propria ? 'UM ARQUIVO POR ENVIO' : 'VÁRIOS BOLETOS DE UMA VEZ');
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

    document.getElementById('impCampoConta').classList.toggle('hidden', !Importacao.tipo);
    document.getElementById('impSemConta').classList.toggle('hidden', boletos.length > 0);

    const conta = document.getElementById('impConta');
    conta.classList.toggle('hidden', !boletos.length);
    conta.innerHTML = (boletos.length > 1 ? '<option value="">— escolha a conta —</option>' : '')
      + boletos.map((m) => `<option value="${m.id}">${
        Formato.texto(Contas.identidadeDoMeio(m, Importacao.contas))}</option>`).join('');
    conta.value = Importacao.meioId;
    conta.disabled = travado;

    const pronto = Boolean(Importacao.tipo && Importacao.meioId) && !travado;
    const envio = document.getElementById('impEnvio');
    envio.classList.toggle('hidden', comDocumento);
    envio.classList.toggle('lendo', Importacao.ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('impArquivo').disabled = !pronto;

    const lidos = Importacao.arquivos.filter((a) => a.estado !== 'LENDO').length;
    document.getElementById('impEnvioTitulo').textContent = Importacao.ocupado
      ? `Lendo ${Math.min(lidos + 1, Importacao.arquivos.length)} de ${Importacao.arquivos.length}…`
      : '3 · Solte os PDFs aqui, ou clique para escolher';
    let dica = 'UM OU VÁRIOS · SÓ PDF DIGITAL, BAIXADO DO SITE OU DO APP DA ADMINISTRADORA';
    if (Importacao.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!Importacao.tipo || !Importacao.meioId) dica = 'ESCOLHA O TIPO E A CONTA ANTES';
    document.getElementById('impEnvioDica').textContent = dica;
  },

  async enviar(arquivos) {
    if (!arquivos.length || document.getElementById('impArquivo').disabled) return;
    Importacao.arquivos = arquivos.map((arquivo) => ({
      arquivo, nome: arquivo.name, estado: 'LENDO', motivo: '', documento: null,
    }));
    Importacao.ocupado = true;
    Importacao.avisar('');

    const lidos = [];
    for (const entrada of Importacao.arquivos) {
      Importacao.desenharEtapas();
      Importacao.desenharArquivos();
      try {
        await Importacao.lerArquivo(entrada, lidos);
      } catch (erro) {
        if (tratarFalha(erro)) {
          Importacao.ocupado = false;
          return;
        }
        entrada.estado = 'RECUSADO';
        entrada.motivo = erro.paraGente();
      }
    }

    Importacao.ocupado = false;
    document.getElementById('impArquivo').value = '';
    Importacao.receber(lidos);
  },

  async lerArquivo(entrada, lidos) {
    const { arquivo } = entrada;
    if (arquivo.size === 0 || arquivo.size > Importacao.TAMANHO_MAXIMO) {
      entrada.estado = 'RECUSADO';
      entrada.motivo = API.MENSAGENS.ARQUIVO_INVALIDO;
      return;
    }
    const leitura = await API.lerDocumento(Contexto.ambiente.id, Importacao.tipo, arquivo);
    entrada.documento = leitura;
    if (lidos.some((lido) => lido.documento === leitura.documento)) {
      entrada.estado = 'REPETIDO';
      return;
    }
    entrada.estado = leitura.itens.length ? 'LIDO' : 'JA_LANCADO';
    lidos.push(leitura);
  },

  receber(lidos) {
    Importacao.documentos = lidos.sort((a, b) => a.vencimento.localeCompare(b.vencimento));
    Importacao.itens = lidos.flatMap((documento) => documento.itens.map((item) => ({
      ...item,
      id: `${documento.documento}-${item.linha}`,
      documento: documento.documento,
      vencimento: documento.vencimento,
      competencia: documento.competencia,
      marcado: false,
      ignorado: false,
      categoriaId: '',
      categoria: '',
    })));
    Importacao.lancado = lidos.reduce((total, documento) => total + documento.valorJaLancado, 0);
    Importacao.desenharEtapas();
    Importacao.desenharArquivos();
    if (lidos.length) Importacao.desenharLeitura();
  },

  desenharArquivos() {
    const alvo = document.getElementById('impArquivos');
    const estados = {
      LENDO: () => ['', 'NA FILA'],
      LIDO: (a) => ['ok', `LIDO · ${a.documento.itens.length} LINHA${a.documento.itens.length > 1 ? 'S' : ''}`],
      JA_LANCADO: () => ['', 'JÁ LANÇADO POR INTEIRO'],
      REPETIDO: () => ['', 'REPETIDO NESTE ENVIO · CONTA UMA VEZ SÓ'],
      RECUSADO: (a) => ['ruim', a.motivo],
    };
    const recusados = Importacao.arquivos.filter((a) => a.estado === 'RECUSADO').length;
    const n = Importacao.arquivos.length;
    alvo.innerHTML = n ? `
      <details class="imp-arquivos mt18" ${recusados || Importacao.ocupado ? 'open' : ''}>
        <summary class="tele"><b>${n}</b> ARQUIVO${n > 1 ? 'S' : ''}${
          recusados ? ` · <b class="ruim">${recusados} RECUSADO${recusados > 1 ? 'S' : ''}</b>` : ''}</summary>
        ${Importacao.arquivos.map((a) => {
          const [tom, frase] = estados[a.estado](a);
          return `
            <div class="imp-arquivo">
              <span class="nome">${Formato.texto(a.nome)}</span>
              <span class="tele">${a.documento ? `VENCE ${Formato.dia(a.documento.vencimento)} · ${
                Formato.dinheiro(a.documento.valor)}` : ''}</span>
              <span class="${a.estado === 'RECUSADO' ? '' : 'tele'} ${tom}">${Formato.texto(frase)}</span>
            </div>`;
        }).join('')}
      </details>` : '';
  },

  desenharLeitura() {
    const documentos = Importacao.documentos;
    document.getElementById('impLeitura').classList.remove('hidden');
    document.getElementById('impTitulo').textContent = Importacao.TIPOS[Importacao.tipo];

    const meio = Importacao.meios.find((m) => String(m.id) === Importacao.meioId);
    const primeiro = documentos[0];
    const ultimo = documentos[documentos.length - 1];
    document.getElementById('impResumo').innerHTML = [
      `CONTA <b>${Formato.texto(meio ? Contas.identidadeDoMeio(meio, Importacao.contas) : '—')}</b>`,
      ...(documentos.length === 1 ? [
        `VENCE <b>${Formato.dia(primeiro.vencimento)}</b>`,
        `COMPETÊNCIA <b>${Formato.texto(primeiro.competencia)}</b>`,
        `NOSSO NÚMERO <b>${Formato.texto(primeiro.nossoNumero)}</b>`,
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
      const nadaVeio = Importacao.documentos.every((documento) => !documento.itens.length);
      const um = Importacao.documentos.length === 1;
      alvo.innerHTML = `
        <div class="vazio">
          ${nadaVeio ? `Todas as linhas ${um ? 'deste boleto' : 'destes boletos'} já foram lançadas.` : '<b>Tudo resolvido.</b>'}
          <div class="hstack gap10 mt18" style="justify-content:center">
            <button class="btn sm" type="button" data-acao="outro">Enviar outros boletos</button>
            <a class="btn sm ghost" href="#/extrato">Ver no Extrato</a>
          </div>
        </div>`;
      return;
    }

    alvo.innerHTML = `
      <div class="imp-linha cabeca">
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
    const ignorado = itens.every((item) => item.ignorado);
    const n = itens.length;
    return `
      <div class="imp-linha imp-cabeca-grupo${credito ? ' credito' : ''}${ignorado ? ' ignorada' : ''}"
           data-grupo="${Formato.texto(grupo.chave)}">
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
    if (item.ignorado) return 'IGNORADA · NÃO SERÁ LANÇADA';
    return item.categoria ? `→ ${item.categoria}` : 'SEM CATEGORIA · FICA AQUI';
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

  classe(item, frase) {
    const tom = item.ignorado ? ' imp-ignorada' : item.categoria ? ' imp-classe' : '';
    return `<span class="tele imp-sub${tom}">${Formato.texto(frase)}</span>`;
  },

  linha(item) {
    const credito = item.valor < 0;
    const rotulo = `${Formato.texto(item.grupo)} de ${Formato.texto(item.competencia)}`;
    return `
      <div class="imp-linha${credito ? ' credito' : ''}${item.ignorado ? ' ignorada' : ''}" data-linha="${item.id}">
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
    const ignorados = Importacao.itens.filter((item) => item.ignorado);
    const falta = Importacao.itens.filter((item) => !item.ignorado && !item.categoriaId);
    const total = Importacao.documentos.reduce((soma, documento) => soma + documento.valor, 0);
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    const n = prontos.length;
    const semDescricao = prontos.some((item) => !item.descricao.trim());
    const pode = n > 0 && !semDescricao && !Importacao.ocupado;
    const quantos = `${n} LANÇAMENTO${n === 1 ? '' : 'S'}`;
    let dica = 'Só aqui algo vira lançamento. Linha sem categoria fica na tela.';
    if (semDescricao) dica = 'Toda linha classificada precisa de descrição.';
    else if (!n) dica = 'Classifique ao menos uma linha.';

    const acao = Importacao.confirmandoLancar && pode
      ? `<div class="confirma">
          <span class="tele">${quantos} · ${Formato.dinheiro(Importacao.soma(prontos))}${
            falta.length ? ` · ${falta.length} SEM CATEGORIA ${falta.length > 1 ? 'FICAM' : 'FICA'} AQUI` : ''}${
            ignorados.length ? ` · ${ignorados.length} IGNORADA${ignorados.length > 1 ? 'S' : ''}` : ''}. CONFIRMA?</span>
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
        ${numero('Ignorado', Importacao.soma(ignorados), '', 'NÃO SERÁ LANÇADO')}
        ${numero('Falta', Importacao.soma(falta), falta.length ? 'ac' : '', falta.length ? 'SEM CATEGORIA' : 'NADA SEM CATEGORIA')}
      </div>
      ${Importacao.itens.length ? `<div class="imp-barra imp-efetivar">${acao}</div>` : ''}`;
  },

  prontos() {
    return Importacao.itens.filter((item) => item.categoriaId && !item.ignorado);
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
      Object.assign(item, { ignorado: false, categoriaId: '', categoria: '', ...decisao });
      item.marcado = false;
    });
    Importacao.categoriaId = '';
    Importacao.confirmandoLancar = false;
    Importacao.avisar('');
    Importacao.desenharLeitura();
  },

  async lancar() {
    const prontos = Importacao.prontos();
    if (!prontos.length) return;

    Importacao.confirmandoLancar = false;
    Importacao.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharBarra();
    Importacao.desenharRodape();

    try {
      await API.lancarItensImportados(Contexto.ambiente.id, {
        tipo: Importacao.tipo,
        meioId: Number(Importacao.meioId),
        itens: prontos.map((item) => ({
          documento: item.documento,
          linha: item.linha,
          descricao: item.descricao.trim(),
          valor: item.valor,
          categoriaId: Number(item.categoriaId),
        })),
      });
      Importacao.lancado += Importacao.soma(prontos);
      Importacao.itens = Importacao.itens.filter((item) => !prontos.includes(item));
      const n = prontos.length;
      const boletos = new Set(prontos.map((item) => item.documento)).size;
      Importacao.avisar(`${n} lançamento${n > 1 ? 's' : ''} de ${boletos} boleto${boletos > 1 ? 's' : ''}.`, 'ok');
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
    } finally {
      Importacao.ocupado = false;
      Importacao.desenharLeitura();
    }
  },

  marcar(itens, marcado) {
    itens.forEach((item) => { item.marcado = marcado; });
    Importacao.refletirMarcas();
    Importacao.desenharBarra();
  },

  pendente() {
    return Importacao.itens.some((item) => !item.ignorado)
      && !document.querySelector('[data-tela="importacao"]').classList.contains('hidden');
  },

  ligarOuvintes() {
    document.getElementById('impTipo').addEventListener('change', (evento) => {
      Importacao.tipo = evento.target.value;
      Importacao.recomecar();
      Importacao.desenharEtapas();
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

    document.getElementById('impOutro').addEventListener('click', () => {
      Importacao.recomecar();
      Importacao.desenharEtapas();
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
        Importacao.decidir({ ignorado: true });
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
      } else if (acao === 'outro') {
        Importacao.recomecar();
        Importacao.desenharEtapas();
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
