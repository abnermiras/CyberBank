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
  leitura: null,
  itens: [],
  lancado: 0,
  ignorado: 0,
  categoriaId: '',
  confirmandoIgnorar: false,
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
    Importacao.leitura = null;
    Importacao.itens = [];
    Importacao.lancado = 0;
    Importacao.ignorado = 0;
    Importacao.categoriaId = '';
    Importacao.confirmandoIgnorar = false;
    document.getElementById('impArquivo').value = '';
    document.getElementById('impLeitura').classList.add('hidden');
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
    const comDocumento = Importacao.leitura !== null;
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

    document.getElementById('impEnvioTitulo').textContent = Importacao.ocupado
      ? 'Lendo o boleto…'
      : '3 · Solte o PDF aqui, ou clique para escolher';
    let dica = 'SÓ PDF DIGITAL, BAIXADO DO SITE OU DO APP DA ADMINISTRADORA';
    if (Importacao.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!Importacao.tipo || !Importacao.meioId) dica = 'ESCOLHA O TIPO E A CONTA ANTES';
    document.getElementById('impEnvioDica').textContent = dica;
  },

  async enviar(arquivo) {
    if (!arquivo || document.getElementById('impArquivo').disabled) return;
    if (arquivo.size === 0 || arquivo.size > Importacao.TAMANHO_MAXIMO) {
      Importacao.avisar(API.MENSAGENS.ARQUIVO_INVALIDO);
      document.getElementById('impArquivo').value = '';
      return;
    }

    Importacao.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharEtapas();
    try {
      const leitura = await API.lerDocumento(Contexto.ambiente.id, Importacao.tipo, arquivo);
      Importacao.receber(leitura);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
    } finally {
      Importacao.ocupado = false;
      document.getElementById('impArquivo').value = '';
      Importacao.desenharEtapas();
    }
  },

  receber(leitura) {
    Importacao.leitura = leitura;
    Importacao.itens = leitura.itens.map((item) => ({ ...item, marcado: false }));
    Importacao.lancado = leitura.valorJaLancado;
    Importacao.ignorado = 0;
    Importacao.categoriaId = '';
    Importacao.confirmandoIgnorar = false;
    Importacao.desenharLeitura();
  },

  desenharLeitura() {
    const leitura = Importacao.leitura;
    document.getElementById('impLeitura').classList.remove('hidden');
    document.getElementById('impTitulo').textContent = Importacao.TIPOS[leitura.tipo] || leitura.tipo;

    const meio = Importacao.meios.find((m) => String(m.id) === Importacao.meioId);
    document.getElementById('impResumo').innerHTML = [
      `CONTA <b>${Formato.texto(meio ? Contas.identidadeDoMeio(meio, Importacao.contas) : '—')}</b>`,
      `DOCUMENTO <b>${Formato.dinheiro(leitura.valor)}</b>`,
      `VENCE <b>${Formato.dia(leitura.vencimento)}</b>`,
      `COMPETÊNCIA <b>${Formato.texto(leitura.competencia)}</b>`,
      `NOSSO NÚMERO <b>${Formato.texto(leitura.nossoNumero)}</b>`,
    ].join(' · ');

    Importacao.desenharGrid();
    Importacao.desenharRodape();
    Importacao.desenharBarra();
  },

  desenharGrid() {
    const alvo = document.getElementById('impGrid');
    const itens = Importacao.itens;

    if (!itens.length) {
      const nadaVeio = !Importacao.leitura.itens.length;
      alvo.innerHTML = `
        <div class="vazio">
          ${nadaVeio ? 'Todas as linhas deste boleto já foram lançadas.' : '<b>Tudo resolvido.</b>'}
          <div class="hstack gap10 mt18" style="justify-content:center">
            <button class="btn sm" type="button" data-acao="outro">Enviar outro boleto</button>
            <a class="btn sm ghost" href="#/extrato">Ver no Extrato</a>
          </div>
        </div>`;
      return;
    }

    const todas = itens.every((item) => item.marcado);
    alvo.innerHTML = `
      <div class="imp-linha cabeca">
        <input type="checkbox" data-acao="todas" aria-label="Marcar todas as linhas" ${todas ? 'checked' : ''}>
        <span class="tele">DESCRIÇÃO <i>— EDITÁVEL</i></span>
        <span class="tele col-data">DATA</span>
        <span class="tele" style="text-align:right">VALOR</span>
      </div>
      ${itens.map(Importacao.linha).join('')}`;
  },

  linha(item) {
    const credito = item.valor < 0;
    return `
      <div class="imp-linha${item.marcado ? ' marcada' : ''}${credito ? ' credito' : ''}" data-linha="${item.linha}">
        <input type="checkbox" data-acao="marcar" aria-label="Marcar a linha ${item.linha}"
               ${item.marcado ? 'checked' : ''}>
        <input type="text" maxlength="200" data-acao="descrever" value="${Formato.texto(item.descricao)}"
               aria-label="Descrição da linha ${item.linha}">
        <span class="d">${Formato.dia(Importacao.leitura.vencimento)}</span>
        <span class="v${credito ? ' pos' : ''}"
              ${credito ? 'title="Crédito: vira entrada ao ser lançado"' : ''}>${Formato.dinheiro(item.valor)}${
          credito ? '<span class="tele" style="display:block">VIRA ENTRADA</span>' : ''}</span>
      </div>`;
  },

  soma(itens) {
    return itens.reduce((total, item) => total + item.valor, 0);
  },

  desenharRodape() {
    const falta = Importacao.soma(Importacao.itens);
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    document.getElementById('impRodape').innerHTML = `
      <div class="imp-rodape">
        ${numero('Total do documento', Importacao.leitura.valor, '', 'O QUE O BOLETO COBRA')}
        ${numero('Lançado', Importacao.lancado, 'lm', 'JÁ VIROU LANÇAMENTO')}
        ${numero('Ignorado', Importacao.ignorado, '', 'SAIU DAQUI SEM LANÇAR')}
        ${numero('Falta', falta, falta ? 'ac' : 'cy', falta ? 'AINDA NO GRID' : 'NADA NO GRID')}
      </div>`;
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

    if (Importacao.confirmandoIgnorar && n) {
      alvo.innerHTML = `
        <div class="imp-barra">
          <div class="confirma">
            <span class="tele">${n === 1 ? 'A LINHA SOME' : `AS ${n} LINHAS SOMEM`} DAQUI, SEM LANÇAR
              NADA. SE VOCÊ ENVIAR ESTE BOLETO DE NOVO, ${n === 1 ? 'ELA VOLTA' : 'ELAS VOLTAM'}.</span>
            <button class="btn sm danger" type="button" data-acao="ignorar-confirmado">Ignorar (${n})</button>
            <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
          </div>
        </div>`;
      return;
    }
    Importacao.confirmandoIgnorar = false;

    const sentidos = new Set(marcados.map((item) => (item.valor < 0 ? 'ENTRADA' : 'SAIDA')));
    const misturado = sentidos.size > 1;
    const sentido = sentidos.size === 1 ? [...sentidos][0] : 'SAIDA';
    const opcoes = Importacao.opcoesDeCategoria(sentido);
    if (!opcoes.ids.includes(Importacao.categoriaId)) Importacao.categoriaId = '';

    const semDescricao = marcados.some((item) => !item.descricao.trim());
    const podeSalvar = n > 0 && !misturado && !semDescricao
      && Importacao.categoriaId !== '' && !Importacao.ocupado;

    let dica = '';
    if (misturado) {
      dica = 'Você marcou saída e entrada juntas. A categoria é de um sentido só: salve cada sentido num lote.';
    } else if (semDescricao) {
      dica = 'Toda linha marcada precisa de descrição.';
    } else if (!opcoes.ids.length) {
      dica = `Nenhuma categoria de <b>${sentido === 'SAIDA' ? 'saída' : 'entrada'}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;
    } else if (!n) {
      dica = 'Marque as linhas que vão para a mesma categoria. Cada uma vira um lançamento.';
    }

    alvo.innerHTML = `
      <div class="imp-barra">
        <div class="field">
          <label for="impCategoria">Categoria <i>— de ${sentido === 'SAIDA' ? 'saída' : 'entrada'}, para as marcadas</i></label>
          <select id="impCategoria" data-acao="categoria" ${misturado || !opcoes.ids.length ? 'disabled' : ''}>
            <option value="">— escolha a categoria —</option>${opcoes.html}
          </select>
        </div>
        <button class="btn primary" type="button" data-acao="salvar" ${podeSalvar ? '' : 'disabled'}>${
          Importacao.ocupado ? 'Salvando…' : `Salvar (${n})`}</button>
        <button class="btn ghost" type="button" data-acao="ignorar"
                ${n && !Importacao.ocupado ? '' : 'disabled'}>Ignorar (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('impCategoria').value = Importacao.categoriaId;
  },

  itemDa(elemento) {
    const linha = Number(elemento.closest('[data-linha]').dataset.linha);
    return Importacao.itens.find((item) => item.linha === linha);
  },

  async salvar() {
    const marcados = Importacao.itens.filter((item) => item.marcado);
    if (!marcados.length || !Importacao.categoriaId) return;

    const nomeDaCategoria = document.getElementById('impCategoria')
      .selectedOptions[0].textContent;
    Importacao.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharBarra();

    try {
      await API.lancarItensImportados(Contexto.ambiente.id, {
        tipo: Importacao.leitura.tipo,
        documento: Importacao.leitura.documento,
        meioId: Number(Importacao.meioId),
        categoriaId: Number(Importacao.categoriaId),
        itens: marcados.map((item) => ({
          linha: item.linha,
          descricao: item.descricao.trim(),
          valor: item.valor,
        })),
      });
      Importacao.lancado += Importacao.soma(marcados);
      Importacao.itens = Importacao.itens.filter((item) => !item.marcado);
      Importacao.categoriaId = '';
      const n = marcados.length;
      Importacao.avisar(`${n} lançamento${n > 1 ? 's' : ''} em ${nomeDaCategoria}.`, 'ok');
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(erro.paraGente());
    } finally {
      Importacao.ocupado = false;
      Importacao.desenharLeitura();
    }
  },

  ignorar() {
    const marcados = Importacao.itens.filter((item) => item.marcado);
    Importacao.ignorado += Importacao.soma(marcados);
    Importacao.itens = Importacao.itens.filter((item) => !item.marcado);
    Importacao.confirmandoIgnorar = false;
    Importacao.avisar('');
    Importacao.desenharLeitura();
  },

  marcar(item, marcado) {
    item.marcado = marcado;
    Importacao.confirmandoIgnorar = false;
    const linha = document.querySelector(`#impGrid [data-linha="${item.linha}"]`);
    linha.classList.toggle('marcada', marcado);
    linha.querySelector('[data-acao="marcar"]').checked = marcado;
    document.querySelector('#impGrid [data-acao="todas"]').checked =
      Importacao.itens.every((i) => i.marcado);
  },

  pendente() {
    return Importacao.leitura !== null
      && Importacao.itens.length > 0
      && !document.querySelector('[data-tela="importacao"]').classList.contains('hidden');
  },

  ligarOuvintes() {
    document.getElementById('impTipo').addEventListener('change', (evento) => {
      Importacao.tipo = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('impConta').addEventListener('change', (evento) => {
      Importacao.meioId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('impArquivo').addEventListener('change', (evento) => {
      Importacao.enviar(evento.target.files[0]);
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
      const arquivos = evento.dataTransfer.files;
      if (arquivos.length !== 1) {
        Importacao.avisar('Solte um arquivo só: um boleto por envio.');
        return;
      }
      Importacao.enviar(arquivos[0]);
    });

    document.getElementById('impOutro').addEventListener('click', () => {
      Importacao.recomecar();
      Importacao.desenharEtapas();
    });

    const leitura = document.getElementById('impLeitura');

    leitura.addEventListener('change', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'todas') {
        Importacao.itens.forEach((item) => { item.marcado = evento.target.checked; });
        Importacao.confirmandoIgnorar = false;
        Importacao.desenharGrid();
        Importacao.desenharBarra();
      } else if (acao === 'marcar') {
        Importacao.marcar(Importacao.itemDa(evento.target), evento.target.checked);
        Importacao.desenharBarra();
      } else if (acao === 'categoria') {
        Importacao.categoriaId = evento.target.value;
        Importacao.desenharBarra();
        document.getElementById('impCategoria').focus();
      }
    });

    leitura.addEventListener('input', (evento) => {
      if (evento.target.dataset.acao !== 'descrever') return;
      Importacao.itemDa(evento.target).descricao = evento.target.value;
      Importacao.desenharBarra();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled) return;
      const acao = botao.dataset.acao;
      if (acao === 'salvar') {
        await Importacao.salvar();
      } else if (acao === 'ignorar') {
        Importacao.confirmandoIgnorar = true;
        Importacao.desenharBarra();
      } else if (acao === 'ignorar-confirmado') {
        Importacao.ignorar();
      } else if (acao === 'cancelar') {
        Importacao.confirmandoIgnorar = false;
        Importacao.desenharBarra();
      } else if (acao === 'outro') {
        Importacao.recomecar();
        Importacao.desenharEtapas();
      }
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
