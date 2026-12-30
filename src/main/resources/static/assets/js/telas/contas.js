const Contas = {
  ROTULO_DE_TIPO: {
    CORRENTE: 'CORRENTE',
    CARTEIRA: 'CARTEIRA',
    APLICACAO: 'APLICAÇÃO',
    BENEFICIO: 'BENEFÍCIO',
    CARTAO: 'CARTÃO',
  },

  EXPLICA_TIPO: {
    CORRENTE: 'Conta bancária do dia a dia. O saldo dela paga qualquer coisa.',
    CARTEIRA: 'Dinheiro vivo — carteira, cofre, colchão. O nome é seu; o que o sistema sabe é que só sai dinheiro em espécie.',
    APLICACAO: 'Dinheiro guardado. Fica fora do fluxo de caixa: mover para cá não é gasto, é guardar.',
    BENEFICIO: 'Vale-refeição e afins. É gasto da vida, mas não é caixa: esse saldo só compra uma coisa.',
    CARTAO: 'O contrato de cartão de crédito. O saldo dele é a dívida, e por isso ele é gasto da vida sem ser caixa.',
  },

  ROTULO_DE_MEIO: {
    DEBITO: 'Débito',
    PIX: 'Pix',
    TED: 'TED',
    DESCONTO_EM_FOLHA: 'Desconto em folha',
    BOLETO: 'Boleto',
    DINHEIRO: 'Dinheiro',
    BENEFICIO: 'Cartão do benefício',
    CREDITO: 'Cartão de crédito',
  },

  identidadeDoMeio(meio, contas) {
    const conta = (contas || []).find((c) => c.id === meio.contaId);
    const tipo = Contas.ROTULO_DE_MEIO[meio.tipo] || meio.tipo;
    const emprestada = conta && conta.compartilhadaDe
      ? ` — compartilhado de ${Contas.origemDoEmprestimo(conta.compartilhadaDe)}` : '';
    return `${conta ? conta.nome : '—'} · ${meio.nome || tipo}${emprestada}`;
  },

  contas: [],
  meios: [],
  tipos: [],
  meiosEscolhidos: new Set(),
  mostrarInativas: false,
  editando: null,
  confirmando: null,
  abrindoMeioEm: null,
  compartilhandoEm: null,
  compartilhandoCartao: null,
  escolhendoCartaoEm: null,
  ambientes: [],
  destinosDaConta: [],
  destinosDoCartao: [],
  ofertasDoCartao: [],
  ligado: false,

  async montar() {
    if (!Contas.ligado) {
      Contas.ligarOuvintes();
      Contas.ligado = true;
    }
    await Contas.recarregar();
  },

  async recarregar() {
    try {
      const [contas, meios] = await Promise.all([
        API.listarContas(Contexto.ambiente.id),
        API.listarMeios(Contexto.ambiente.id),
      ]);
      Contas.contas = contas.itens;
      Contas.tipos = contas.tiposDisponiveis;
      Contas.meios = meios.itens;
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Contas.avisar(erro.paraGente());
      return;
    }
    Contas.montarTipos();
    Contas.desenhar();
  },

  tipoEscolhido() {
    const valor = document.getElementById('contaTipo').value;
    const oferecidos = Contas.tiposSemCartao();
    return oferecidos.find((t) => t.tipo === valor) || oferecidos[0];
  },

  tiposSemCartao() {
    return Contas.tipos.filter((t) => t.tipo !== 'CARTAO');
  },

  montarTipos() {
    const seletor = document.getElementById('contaTipo');
    const oferecidos = Contas.tiposSemCartao();
    if (seletor.options.length !== oferecidos.length) {
      seletor.innerHTML = oferecidos
        .map((t) => `<option value="${t.tipo}">${Contas.ROTULO_DE_TIPO[t.tipo] || t.tipo}</option>`)
        .join('');
      Contas.aoTrocarTipo();
    }
  },

  aoTrocarTipo() {
    const tipo = Contas.tipoEscolhido();

    Contas.meiosEscolhidos = new Set(tipo.meios.length === 1 ? tipo.meios : []);
    ['contaSaldo', 'contaSaldoDia'].forEach((id) =>
      document.getElementById(id).closest('.field')
        .classList.toggle('hidden', !tipo.aceitaSaldoInicial));

    Contas.desenharMeiosDaAbertura();
  },

  montarContasPagadoras() {
    const seletor = document.getElementById('cartaoPagadora');
    const pagadoras = Contas.contas.filter((c) => c.entraEmCaixa && !c.inativa);

    seletor.innerHTML = ['<option value="">— escolher na hora de pagar —</option>']
      .concat(pagadoras.map((c) => `<option value="${c.id}">${Formato.texto(c.nome)}</option>`))
      .join('');
  },

  cicloDoCartao() {
    const dia = Number(document.getElementById('cartaoDiaVencimento').value);
    const antes = Number(document.getElementById('cartaoDiasAntes').value);
    return dia && antes ? { dia, antes } : null;
  },

  desenharMeiosDaAbertura() {
    const tipo = Contas.tipoEscolhido();
    const alvo = document.getElementById('meiosDaConta');

    if (!tipo.meios.length) {
      alvo.innerHTML = '<span class="tele">NÃO SE PAGA COM UMA APLICAÇÃO — RESGATA-SE ANTES</span>';
    } else if (tipo.meios.length === 1) {
      alvo.innerHTML = `<span class="opcao fixa"><b>${Contas.ROTULO_DE_MEIO[tipo.meios[0]]}</b>
        <i>é o único meio que cabe aqui</i></span>`;
    } else {
      alvo.innerHTML = tipo.meios.map((meio) => `
        <label class="opcao${Contas.meiosEscolhidos.has(meio) ? ' on' : ''}">
          <input type="checkbox" data-meio="${meio}"
                 ${Contas.meiosEscolhidos.has(meio) ? 'checked' : ''}>
          ${Contas.ROTULO_DE_MEIO[meio]}
        </label>`).join('');
    }

    Contas.explicar();
  },

  explicar() {
    const tipo = Contas.tipoEscolhido();

    document.getElementById('contaExplica').innerHTML =
      `${Contas.EXPLICA_TIPO[tipo.tipo] || ''} ${Contas.explicarAbertura(tipo)}`;
  },

  explicarOContrato() {
    document.getElementById('cartaoExplica').innerHTML =
      `${Contas.EXPLICA_TIPO.CARTAO} ${Contas.explicarCartao()}`;
  },

  explicarAbertura(tipo) {
    const centavos = Formato.centavos(document.getElementById('contaSaldo').value);
    const dia = CampoDeData.valor('contaSaldoDia');

    if (!centavos) {
      return 'Sem saldo informado a conta nasce zerada, e nenhum lançamento é criado.';
    }
    if (!dia) return 'Diga <b>em que dia</b> a conta tinha esse saldo.';

    return `Vai nascer um <b>lançamento de abertura</b> de ${Formato.dinheiro(centavos)} em
      <b>${Formato.dia(dia)}</b>. É o saldo do <b>começo do dia</b>: o que você lançar nesse dia ou
      depois desconta dele. Dá para corrigir o valor e o dia, mas não excluir.`;
  },

  explicarCartao() {
    if (!Contas.cicloDoCartao()) {
      return `Informe <b>o dia do vencimento</b> e <b>quantos dias antes ele fecha</b>: é daí
              que saem as duas datas de toda fatura.`;
    }

    return `A conta nasce <b>zerada</b> — dívida de cartão não é um número, é um conjunto de
            faturas — e já com a <b>fatura ABERTA do ciclo corrente, vazia</b>. O que você
            comprar cai nela, e as datas dela aparecem aqui embaixo assim que ela existir. A
            conta pagadora é só o que vem preenchido na hora de pagar: <b>nada sai dela
            sozinho</b>.`;
  },

  ligarOuvintes() {
    document.getElementById('contaTipo').addEventListener('change', Contas.aoTrocarTipo);
    ['contaSaldo', 'contaSaldoDia'].forEach((id) =>
      ['input', 'change'].forEach((tipo) =>
        document.getElementById(id).addEventListener(tipo, Contas.explicar)));
    CampoDeData.ligar('contaSaldoDia');
    CampoDeData.definir('contaSaldoDia', Formato.hoje());
    ['cartaoDiaVencimento', 'cartaoDiasAntes'].forEach((id) =>
      document.getElementById(id).addEventListener('input', Contas.explicarOContrato));

    document.getElementById('meiosDaConta').addEventListener('change', (evento) => {
      const caixa = evento.target.closest('[data-meio]');
      if (!caixa) return;
      if (caixa.checked) Contas.meiosEscolhidos.add(caixa.dataset.meio);
      else Contas.meiosEscolhidos.delete(caixa.dataset.meio);
      caixa.closest('.opcao').classList.toggle('on', caixa.checked);
    });

    document.getElementById('fConta').addEventListener('submit', async (evento) => {
      evento.preventDefault();
      await Contas.abrir();
    });

    document.getElementById('fCartao').addEventListener('submit', async (evento) => {
      evento.preventDefault();
      await Contas.abrirContrato();
    });

    ['btnContasInativas', 'btnCartoesInativos'].forEach((id) =>
      document.getElementById(id).addEventListener('click', () => {
        Contas.mostrarInativas = !Contas.mostrarInativas;
        Contas.desenhar();
      }));

    ['listaContas', 'listaCartoes'].forEach((id) =>
      document.getElementById(id).addEventListener('click', Contas.aoClicarNaLista));
  },

  async aoClicarNaLista(evento) {
      const botao = evento.target.closest('[data-acao]');
      if (!botao) return;
      const id = Number(botao.dataset.id);
      const acoes = {
        editar: () => Contas.abrirEdicao(id),
        cancelar: () => Contas.fechar(),
        salvar: () => Contas.renomear(id),
        inativar: () => Contas.alterarAtivacao(id, true),
        reativar: () => Contas.alterarAtivacao(id, false),
        confirmar: () => Contas.confirmar(id),
        excluir: () => Contas.excluir(id),
        'abrir-meio': () => Contas.abrirMeio(id),
        compartilhar: () => Contas.abrirCompartilhamento(id),
        devolver: () => Contas.devolver(id),
        'alternar-compartilhamento': () =>
          Contas.alternarCompartilhamento(id, Number(botao.dataset.destino)),
        'compartilhar-cartao': () => Contas.abrirCompartilhamentoDoCartao(id),
        'escolher-cartao': () => Contas.escolherCartao(id),
        'alternar-cartao': () => Contas.alternarCartao(id, Number(botao.dataset.destino)),
        'revogar-cartao': () => Contas.revogarCartao(id, Number(botao.dataset.destino)),
        'oferecer-cartao': () => Contas.oferecerCartao(id),
        'cancelar-oferta': () => Contas.cancelarOferta(id, Number(botao.dataset.oferta)),
        'somar-cartao': () => Contas.somarCartao(id),
        'somar-meio': () => Contas.somarMeio(id, botao.dataset.meio),
        'inativar-meio': () => Contas.alterarAtivacaoMeio(id, true),
        'reativar-meio': () => Contas.alterarAtivacaoMeio(id, false),
        'excluir-meio': () => Contas.excluirMeio(id),
      };
      await acoes[botao.dataset.acao]();
  },

  desenhar() {
    Contas.montarContasPagadoras();
    Contas.explicarOContrato();
    Contas.desenharLista({
      todas: Contas.contas.filter((c) => c.tipo !== 'CARTAO'),
      lista: 'listaContas',
      contagem: 'contagemContas',
      interruptor: 'btnContasInativas',
      vazio: 'Nenhuma conta ainda.',
      femininoPlural: 'INATIVAS',
    });
    Contas.desenharLista({
      todas: Contas.contas.filter((c) => c.tipo === 'CARTAO'),
      lista: 'listaCartoes',
      contagem: 'contagemCartoes',
      interruptor: 'btnCartoesInativos',
      vazio: 'Nenhum cartão de crédito ainda. O contrato é a conta, e é dele que sai a fatura.',
      femininoPlural: 'INATIVOS',
    });
  },

  desenharLista(vista) {
    const visiveis = vista.todas.filter((c) => Contas.mostrarInativas || !c.inativa);
    const inativas = vista.todas.filter((c) => c.inativa).length;

    document.getElementById(vista.contagem).textContent = vista.todas.length
      ? `${vista.todas.length} NO TOTAL${inativas ? ` · ${inativas} ${vista.femininoPlural}` : ''}`
      : 'NENHUM AINDA';

    document.getElementById(vista.interruptor)
      .setAttribute('aria-pressed', String(Contas.mostrarInativas));

    document.getElementById(vista.lista).innerHTML = visiveis.length
      ? visiveis.map(Contas.cartao).join('')
      : `<div class="vazio">${vista.vazio}${inativas
          ? ' Há escondidos — use o interruptor.' : ''}</div>`;
  },

  cartao(conta) {
    const meus = Contas.meios.filter((m) => m.contaId === conta.id);
    const faltando = conta.tiposDeMeioDisponiveis.filter((t) => !meus.some((m) => m.tipo === t));
    const editando = Contas.editando === conta.id;
    const confirmando = Contas.confirmando === conta.id;
    const somandoMeio = Contas.abrindoMeioEm === conta.id;
    const emprestada = Boolean(conta.compartilhadaDe);
    const cartaoEmprestado = emprestada && Boolean(conta.compartilhadaDe.cartoes);
    const compartilhando = Contas.compartilhandoEm === conta.id;
    const cartaoEmPainel = meus.find((m) => m.id === Contas.compartilhandoCartao);
    const escolhendoCartao = Contas.escolhendoCartaoEm === conta.id && !cartaoEmPainel;

    return `
      <article class="conta${conta.inativa ? ' inativa' : ''}">
        <div class="conta-head">
          ${editando ? `
            <div class="conta-edicao">
              <input id="contaNome${conta.id}" type="text" maxlength="80"
                     value="${Formato.texto(conta.nome)}">
              <button class="btn sm primary" type="button" data-acao="salvar" data-id="${conta.id}">Salvar</button>
              <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Cancelar</button>
            </div>`
          : `
            <div class="conta-nome">
              <strong>${Formato.texto(conta.nome)}</strong>
              <span class="tag">${Contas.ROTULO_DE_TIPO[conta.tipo] || conta.tipo}</span>
              ${conta.entraEmCaixa ? '<span class="tag real">EM CAIXA</span>' : ''}
              ${conta.entraNoFluxoDeCaixa ? '' : '<span class="tag transf">FORA DO FLUXO</span>'}
              ${conta.inativa ? '<span class="tag">INATIVA</span>' : ''}
              ${emprestada ? `<span class="tag">${cartaoEmprestado ? 'CARTÃO COMPARTILHADO DE' : 'COMPARTILHADA DE'}
                ${Formato.texto(Contas.origemDoEmprestimo(conta.compartilhadaDe))}</span>` : ''}
            </div>
            <div class="conta-saldo ${conta.saldoRealizadoCentavos < 0 ? 'neg' : ''}">
              ${cartaoEmprestado ? '<span class="tele">SUA PARTE</span> ' : ''}${Formato.dinheiro(conta.saldoRealizadoCentavos)}
            </div>`}
        </div>

        ${conta.tipo === 'CARTAO' ? `
          <div class="conta-ciclo">
            <span class="tele">FECHA ${conta.diasAntesFechamento} DIAS ANTES DE VENCER ·
              VENCE DIA ${conta.diaVencimento}</span>
            ${conta.limiteCentavos ? `<span class="tele">LIMITE
              ${Formato.dinheiro(conta.limiteCentavos)} · INFORMADO EM
              ${Formato.dia(conta.limiteInformadoEm)}</span>`
              : '<span class="tele">SEM LIMITE INFORMADO</span>'}
          </div>` : ''}

        <div class="conta-meios">
          ${meus.map((m) => `
            <span class="sub-chip${m.inativo ? ' ina' : ''}">
              ${Formato.texto(m.nome) || Contas.ROTULO_DE_MEIO[m.tipo] || m.tipo}
              ${emprestada ? '' : `
              ${m.tipo === 'CREDITO' && !m.inativo ? `<button class="chip-b" type="button"
                      data-acao="compartilhar-cartao" data-id="${m.id}">compartilhar</button>` : ''}
              <button class="chip-b" type="button"
                      data-acao="${m.inativo ? 'reativar-meio' : 'inativar-meio'}"
                      data-id="${m.id}">${m.inativo ? 'reativar' : 'inativar'}</button>
              <button class="chip-b perigo" type="button" data-acao="excluir-meio" data-id="${m.id}">excluir</button>`}
            </span>`).join('')}
          ${!meus.length && !conta.tiposDeMeioDisponiveis.length
            ? '<span class="tele">APLICAÇÃO NÃO TEM MEIO — PARA GASTAR, RESGATA-SE ANTES</span>' : ''}
          ${!meus.length && conta.tiposDeMeioDisponiveis.length
            ? '<span class="tele">SEM MEIO — ESTA CONTA AINDA NÃO LANÇA NADA</span>' : ''}
          ${conta.tipo === 'CARTAO' && !emprestada
            ? `<button class="chip-mais" type="button" data-acao="somar-cartao" data-id="${conta.id}">+ cartão</button>` : ''}
          ${conta.tipo !== 'CARTAO' && !emprestada && faltando.length && !somandoMeio
            ? `<button class="chip-mais" type="button" data-acao="abrir-meio" data-id="${conta.id}">+ meio</button>` : ''}
        </div>

        ${somandoMeio && faltando.length ? `
          <div class="conta-somar">
            ${faltando.map((t) => `
              <button class="btn sm ghost" type="button" data-acao="somar-meio"
                      data-id="${conta.id}" data-meio="${t}">${Contas.ROTULO_DE_MEIO[t] || t}</button>`).join('')}
            <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Fechar</button>
          </div>` : ''}

        ${compartilhando ? Contas.painelDeCompartilhamento(conta) : ''}
        ${escolhendoCartao ? Contas.escolhaDoCartao(conta, meus) : ''}
        ${cartaoEmPainel ? Contas.painelDoCartao(cartaoEmPainel) : ''}

        ${emprestada ? `
        <div class="conta-acoes">
          <span class="tele">${cartaoEmprestado
            ? `CARTÃO EMPRESTADO POR ${Formato.texto(Contas.origemDoEmprestimo(conta.compartilhadaDe)).toUpperCase()}
            — VOCÊ COMPRA COM ELE E PAGA A FATURA; O SALDO AQUI É A SUA PARTE DA DÍVIDA`
            : `EMPRESTADA POR ${Formato.texto(Contas.origemDoEmprestimo(conta.compartilhadaDe)).toUpperCase()}
            — VOCÊ USA E LANÇA NELA; QUEM MEXE NA CONTA É QUEM A CRIOU`}</span>
          ${Contexto.ambiente.papel !== 'DONO' ? '' : confirmando ? `
            <span class="tele" style="color:var(--pink)">${cartaoEmprestado
              ? 'ESTE AMBIENTE PARA DE USAR O CARTÃO. O QUE JÁ FOI COMPRADO COM ELE FICA.'
              : 'ESTE AMBIENTE PARA DE USAR A CONTA. O QUE JÁ FOI LANÇADO NELA FICA.'}</span>
            <button class="btn sm danger" type="button" data-acao="devolver" data-id="${conta.id}">Confirmar devolução</button>
            <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Cancelar</button>`
          : `<button class="btn sm ghost" type="button" data-acao="confirmar" data-id="${conta.id}">Devolver</button>`}
        </div>` : `
        <div class="conta-acoes">
          ${confirmando ? `
            <span class="tele" style="color:var(--pink)">EXCLUIR APAGA A CONTA E OS MEIOS DELA. SÓ FUNCIONA SEM LANÇAMENTO.</span>
            <button class="btn sm danger" type="button" data-acao="excluir" data-id="${conta.id}">Confirmar</button>
            <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Cancelar</button>`
          : `
            ${editando ? '' : `<button class="btn sm ghost" type="button" data-acao="editar" data-id="${conta.id}">Renomear</button>`}
            <button class="btn sm ghost" type="button"
                    data-acao="${conta.inativa ? 'reativar' : 'inativar'}"
                    data-id="${conta.id}">${conta.inativa ? 'Reativar' : 'Inativar'}</button>
            ${conta.tipo === 'CARTAO'
              ? `<button class="btn sm ghost" type="button" data-acao="escolher-cartao" data-id="${conta.id}">Compartilhar</button>`
              : `<button class="btn sm ghost" type="button" data-acao="compartilhar" data-id="${conta.id}">Compartilhar</button>`}
            <button class="btn sm danger" type="button" data-acao="confirmar" data-id="${conta.id}">Excluir</button>`}
        </div>`}
      </article>`;
  },

  origemDoEmprestimo(de) {
    const deOutraPessoa = de.emprestadaPor && Contexto.usuario
      && de.emprestadaPorId !== Contexto.usuario.id;
    return deOutraPessoa ? `${de.nome} · ${de.emprestadaPor}` : de.nome;
  },

  painelDeCompartilhamento(conta) {
    const outros = Contas.ambientes
      .filter((a) => a.id !== Contexto.ambiente.id && a.papel !== 'LEITOR');
    if (!outros.length) {
      return `<div class="conta-somar">
        <span class="tele">NÃO HÁ OUTRO AMBIENTE EM QUE VOCÊ LANCE — CRIE UM NO PERFIL, OU PEÇA A AUTORIZAÇÃO COMPLETA EM UM QUE VOCÊ SÓ LÊ</span>
        <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Fechar</button>
      </div>`;
    }

    return `<div class="conta-somar">
      <span class="tele">COMPARTILHAR COM — CADA AMBIENTE LANÇA COM AS CATEGORIAS DELE, E O SALDO É UM SÓ</span>
      ${outros.map((ambiente) => {
        const ativo = Contas.destinosDaConta.some((d) => d.ambienteDestinoId === ambiente.id);
        return `<button class="btn sm ${ativo ? 'acao' : 'ghost'}" type="button"
                        data-acao="alternar-compartilhamento" data-id="${conta.id}"
                        data-destino="${ambiente.id}" aria-pressed="${ativo}">
                  ${ativo ? '✓ ' : ''}${Formato.texto(ambiente.nome)}</button>`;
      }).join('')}
      <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Fechar</button>
    </div>`;
  },

  cartoesCompartilhaveis(contaId) {
    return Contas.meios.filter((m) => m.contaId === contaId && m.tipo === 'CREDITO' && !m.inativo);
  },

  async escolherCartao(contaId) {
    const cartoes = Contas.cartoesCompartilhaveis(contaId);
    if (cartoes.length === 1) {
      await Contas.abrirCompartilhamentoDoCartao(cartoes[0].id);
      return;
    }
    Contas.fechar();
    Contas.escolhendoCartaoEm = contaId;
    Contas.desenhar();
  },

  escolhaDoCartao(conta, meus) {
    const cartoes = meus.filter((m) => m.tipo === 'CREDITO' && !m.inativo);
    return `<div class="conta-somar">
      <span class="tele">${cartoes.length
        ? 'QUAL CARTÃO? SE COMPARTILHA UM CARTÃO DO CONTRATO, NUNCA O CONTRATO INTEIRO'
        : 'NENHUM CARTÃO ATIVO NESTE CONTRATO — SOME UM CARTÃO ANTES'}</span>
      ${cartoes.map((m) => `
        <button class="btn sm ghost" type="button" data-acao="compartilhar-cartao"
                data-id="${m.id}">${Formato.texto(m.nome)}</button>`).join('')}
      <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${conta.id}">Fechar</button>
    </div>`;
  },

  painelDoCartao(cartao) {
    const meus = Contas.ambientes
      .filter((a) => a.id !== Contexto.ambiente.id && a.papel !== 'LEITOR');
    const idsMeus = new Set(Contas.ambientes.map((a) => a.id));
    const deOutros = Contas.destinosDoCartao.filter((d) => !idsMeus.has(d.ambienteDestinoId));

    return `<div class="conta-somar">
      <span class="tele">COMPARTILHAR ${Formato.texto(cartao.nome).toUpperCase()} — SÓ ESTE CARTÃO ATRAVESSA; OS OUTROS DO CONTRATO FICAM AQUI</span>
      ${meus.length ? meus.map((ambiente) => {
        const ativo = Contas.destinosDoCartao.some((d) => d.ambienteDestinoId === ambiente.id);
        return `<button class="btn sm ${ativo ? 'acao' : 'ghost'}" type="button"
                        data-acao="alternar-cartao" data-id="${cartao.id}"
                        data-destino="${ambiente.id}" aria-pressed="${ativo}">
                  ${ativo ? '✓ ' : ''}${Formato.texto(ambiente.nome)}</button>`;
      }).join('') : '<span class="tele">NENHUM OUTRO AMBIENTE SEU RECEBE CARTÃO</span>'}
    </div>
    <div class="conta-somar">
      <span class="tele">OU OFEREÇA A OUTRA PESSOA — ELA ESCOLHE EM QUAL AMBIENTE DELA O CARTÃO SERÁ ACEITO</span>
      <div class="conta-edicao">
        <input id="ofertaEmail${cartao.id}" type="email" maxlength="255"
               placeholder="e-mail de quem vai usar" autocomplete="off">
        <button class="btn sm primary" type="button" data-acao="oferecer-cartao" data-id="${cartao.id}">Oferecer</button>
      </div>
      ${Contas.ofertasDoCartao.map((oferta) => `
        <span class="sub-chip">${Formato.texto(oferta.email)} · ESPERANDO RESPOSTA
          <button class="chip-b perigo" type="button" data-acao="cancelar-oferta"
                  data-id="${cartao.id}" data-oferta="${oferta.id}">cancelar</button>
        </span>`).join('')}
      ${deOutros.map((destino) => `
        <span class="sub-chip">${Formato.texto(destino.ambienteDestinoNome || 'outro ambiente')}${destino.recebidoPor ? ` · ${Formato.texto(destino.recebidoPor)}` : ''}
          <button class="chip-b perigo" type="button" data-acao="revogar-cartao"
                  data-id="${cartao.id}" data-destino="${destino.ambienteDestinoId}">revogar</button>
        </span>`).join('')}
      <button class="btn sm ghost" type="button" data-acao="cancelar" data-id="${cartao.id}">Fechar</button>
    </div>`;
  },

  async abrirCompartilhamentoDoCartao(meioId) {
    Contas.editando = null;
    Contas.confirmando = null;
    Contas.abrindoMeioEm = null;
    Contas.compartilhandoEm = null;
    Contas.escolhendoCartaoEm = null;
    Contas.compartilhandoCartao = meioId;
    await Contas.tentar(async () => {
      const [ambientes] = await Promise.all([
        API.listarAmbientes(),
        Contas.recarregarDoCartao(meioId),
      ]);
      Contas.ambientes = ambientes.itens;
    });
  },

  async recarregarDoCartao(meioId) {
    const [destinos, ofertas] = await Promise.all([
      API.listarCompartilhamentosDoCartao(Contexto.ambiente.id, meioId),
      API.ofertasDoCartao(Contexto.ambiente.id, meioId),
    ]);
    Contas.destinosDoCartao = destinos.itens;
    Contas.ofertasDoCartao = ofertas.itens;
  },

  async alternarCartao(meioId, destinoId) {
    const ativo = Contas.destinosDoCartao.some((d) => d.ambienteDestinoId === destinoId);
    await Contas.tentar(async () => {
      if (ativo) await API.revogarCompartilhamentoDoCartao(Contexto.ambiente.id, meioId, destinoId);
      else await API.compartilharCartao(Contexto.ambiente.id, meioId, destinoId);
      await Contas.recarregarDoCartao(meioId);
    });
  },

  async revogarCartao(meioId, destinoId) {
    await Contas.tentar(async () => {
      await API.revogarCompartilhamentoDoCartao(Contexto.ambiente.id, meioId, destinoId);
      await Contas.recarregarDoCartao(meioId);
    });
  },

  async oferecerCartao(meioId) {
    const email = document.getElementById(`ofertaEmail${meioId}`).value.trim();
    if (!email) return;
    await Contas.tentar(async () => {
      await API.oferecerCartao(Contexto.ambiente.id, meioId, email);
      await Contas.recarregarDoCartao(meioId);
    });
  },

  async cancelarOferta(meioId, ofertaId) {
    await Contas.tentar(async () => {
      await API.cancelarOfertaDeCartao(Contexto.ambiente.id, meioId, ofertaId);
      await Contas.recarregarDoCartao(meioId);
    });
  },

  async abrirCompartilhamento(contaId) {
    Contas.compartilhandoCartao = null;
    Contas.editando = null;
    Contas.confirmando = null;
    Contas.abrindoMeioEm = null;
    Contas.compartilhandoEm = contaId;
    await Contas.tentar(async () => {
      const [ambientes, destinos] = await Promise.all([
        API.listarAmbientes(),
        API.listarCompartilhamentos(Contexto.ambiente.id, contaId),
      ]);
      Contas.ambientes = ambientes.itens;
      Contas.destinosDaConta = destinos.itens;
    });
  },

  async alternarCompartilhamento(contaId, destinoId) {
    const ativo = Contas.destinosDaConta.some((d) => d.ambienteDestinoId === destinoId);
    await Contas.tentar(async () => {
      if (ativo) await API.revogarCompartilhamento(Contexto.ambiente.id, contaId, destinoId);
      else await API.compartilharConta(Contexto.ambiente.id, contaId, destinoId);
      Contas.destinosDaConta =
        (await API.listarCompartilhamentos(Contexto.ambiente.id, contaId)).itens;
    });
  },

  async abrir() {
    const tipo = Contas.tipoEscolhido();
    const bruto = document.getElementById('contaSaldo').value;
    const semSaldo = !tipo.aceitaSaldoInicial || bruto.trim() === '';
    const dia = CampoDeData.valor('contaSaldoDia');

    if (!semSaldo && !dia) {
      Contas.avisar('Dia do saldo inválido. Use dd/mm/aaaa, ou o calendário.');
      return;
    }

    await Contas.tentar(() => API.abrirConta(Contexto.ambiente.id, {
      nome: document.getElementById('contaNome').value,
      tipo: tipo.tipo,
      saldoInicial: semSaldo ? null : Formato.centavos(bruto),
      dataSaldoInicial: semSaldo ? null : dia,
      meios: [...Contas.meiosEscolhidos],
      cartoes: [],
    }), () => {
      document.getElementById('fConta').reset();
      CampoDeData.definir('contaSaldoDia', Formato.hoje());
      Contas.aoTrocarTipo();
      document.getElementById('contaNome').focus();
    });
  },

  async abrirContrato() {
    const limite = document.getElementById('cartaoLimite').value;
    const pagadora = document.getElementById('cartaoPagadora').value;
    const ciclo = Contas.cicloDoCartao();

    await Contas.tentar(() => API.abrirConta(Contexto.ambiente.id, {
      nome: document.getElementById('cartaoNome').value,
      tipo: 'CARTAO',
      saldoInicial: null,
      meios: [],
      cartoes: Contas.cartoesInformados(),
      diaVencimento: ciclo ? ciclo.dia : null,
      diasAntesFechamento: ciclo ? ciclo.antes : null,
      limite: limite.trim() !== '' ? Formato.centavos(limite) : null,
      contaPagadoraPadraoId: pagadora ? Number(pagadora) : null,
    }), () => {
      document.getElementById('fCartao').reset();
      Contas.explicarOContrato();
      document.getElementById('cartaoNome').focus();
    });
  },

  cartoesInformados() {
    return document.getElementById('cartaoCartoes').value
      .split(',')
      .map((nome) => nome.trim())
      .filter(Boolean);
  },

  abrirMeio(contaId) {
    Contas.compartilhandoEm = null;
    Contas.escolhendoCartaoEm = null;
    Contas.compartilhandoCartao = null;
    Contas.abrindoMeioEm = contaId;
    Contas.editando = null;
    Contas.confirmando = null;
    Contas.desenhar();
  },

  async somarCartao(contaId) {
    const nome = window.prompt('Nome do cartão — é ele que distingue físico, virtual e adicional');
    if (!nome || !nome.trim()) return;

    await Contas.tentar(() => API.cadastrarMeio(Contexto.ambiente.id,
      { tipo: 'CREDITO', contaId, nome: nome.trim() }));
  },

  async somarMeio(contaId, tipo) {
    await Contas.tentar(() => API.cadastrarMeio(Contexto.ambiente.id, { tipo, contaId }),
      () => { Contas.abrindoMeioEm = null; });
  },

  abrirEdicao(id) {
    Contas.compartilhandoEm = null;
    Contas.escolhendoCartaoEm = null;
    Contas.compartilhandoCartao = null;
    Contas.editando = id;
    Contas.confirmando = null;
    Contas.abrindoMeioEm = null;
    Contas.desenhar();
    const campo = document.getElementById(`contaNome${id}`);
    if (campo) campo.focus();
  },

  fechar() {
    Contas.compartilhandoEm = null;
    Contas.escolhendoCartaoEm = null;
    Contas.compartilhandoCartao = null;
    Contas.editando = null;
    Contas.confirmando = null;
    Contas.abrindoMeioEm = null;
    Contas.desenhar();
  },

  confirmar(id) {
    Contas.compartilhandoEm = null;
    Contas.escolhendoCartaoEm = null;
    Contas.compartilhandoCartao = null;
    Contas.confirmando = id;
    Contas.editando = null;
    Contas.abrindoMeioEm = null;
    Contas.desenhar();
  },

  async renomear(id) {
    const nome = document.getElementById(`contaNome${id}`).value;
    await Contas.tentar(() => API.alterarConta(Contexto.ambiente.id, id, { nome }),
      () => { Contas.editando = null; });
  },

  async alterarAtivacao(id, inativa) {
    await Contas.tentar(() => API.alterarConta(Contexto.ambiente.id, id, { inativa }));
  },

  async devolver(id) {
    const conta = Contas.contas.find((c) => c.id === id);
    const cartoes = conta && conta.compartilhadaDe && conta.compartilhadaDe.cartoes;
    await Contas.tentar(
      () => (cartoes
        ? Promise.all(cartoes.map((meioId) => API.revogarCompartilhamentoDoCartao(
          Contexto.ambiente.id, meioId, Contexto.ambiente.id)))
        : API.revogarCompartilhamento(Contexto.ambiente.id, id, Contexto.ambiente.id)),
      () => { Contas.confirmando = null; });
  },

  async excluir(id) {
    await Contas.tentar(() => API.excluirConta(Contexto.ambiente.id, id),
      () => { Contas.confirmando = null; });
  },

  async alterarAtivacaoMeio(id, inativo) {
    await Contas.tentar(() => API.alterarMeio(Contexto.ambiente.id, id, { inativo }));
  },

  async excluirMeio(id) {
    await Contas.tentar(() => API.excluirMeio(Contexto.ambiente.id, id));
  },

  async tentar(acao, aoDarCerto) {
    try {
      await acao();
      Contas.avisar(null);
      if (aoDarCerto) aoDarCerto();
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Contas.avisar(erro.paraGente());
    }
    await Contas.recarregar();
  },

  avisar(mensagem) {
    ['avisoContas', 'avisoCartoes'].forEach((id) => {
      document.getElementById(id).innerHTML = mensagem
        ? `<div class="aviso err">${Formato.texto(mensagem)}</div>` : '';
    });
  },
};
