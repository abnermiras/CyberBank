const ImportacaoHolerite = {
  TIPOS_DA_CORRENTE: ['DEBITO', 'PIX', 'TED', 'DESCONTO_EM_FOLHA', 'BOLETO'],
  MENSAGENS: {
    PDF_ILEGIVEL:
      'Este PDF não se deixa ler: está protegido por senha, tem mais de 5 páginas ou é uma imagem escaneada. Baixe o holerite de novo no portal da empresa.',
    DOCUMENTO_DE_OUTRO_TIPO: 'Este arquivo não é um holerite no layout do Demonstrativo de Pagamento.',
    COMPOSICAO_NAO_CONFERE:
      'A soma das linhas deste holerite não fecha com os totais dele. Nada foi lido, e nada foi lançado.',
    LINHA_JA_LANCADA:
      'Alguma das linhas marcadas já foi lançada, talvez em outra aba. Nada deste lote entrou: envie o holerite de novo para ver o que falta.',
  },

  contaId: '',
  leitura: null,
  itens: [],
  lancado: 0,
  ignorado: 0,
  entradas: 0,
  saidas: 0,
  sentido: '',
  categoriaId: '',
  meioId: '',
  confirmandoIgnorar: false,
  ocupado: false,
  ligado: false,

  zerar() {
    if (!ImportacaoHolerite.ligado) {
      ImportacaoHolerite.ligarOuvintes();
      ImportacaoHolerite.ligado = true;
    }
    ImportacaoHolerite.contaId = '';
    ImportacaoHolerite.recomecar();
  },

  recomecar() {
    ImportacaoHolerite.leitura = null;
    ImportacaoHolerite.itens = [];
    ImportacaoHolerite.lancado = 0;
    ImportacaoHolerite.ignorado = 0;
    ImportacaoHolerite.entradas = 0;
    ImportacaoHolerite.saidas = 0;
    ImportacaoHolerite.limparLote();
    document.getElementById('holArquivo').value = '';
    document.getElementById('holLeitura').classList.add('hidden');
  },

  limparLote() {
    ImportacaoHolerite.sentido = '';
    ImportacaoHolerite.categoriaId = '';
    ImportacaoHolerite.meioId = '';
    ImportacaoHolerite.confirmandoIgnorar = false;
  },

  travado() {
    return ImportacaoHolerite.leitura !== null || ImportacaoHolerite.ocupado;
  },

  esconder() {
    document.getElementById('holCampoConta').classList.add('hidden');
    document.getElementById('holEnvio').classList.add('hidden');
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
    const comDocumento = ImportacaoHolerite.leitura !== null;
    const travado = ImportacaoHolerite.travado();

    const contas = ImportacaoHolerite.contasQueRecebem();
    if (!contas.some((c) => String(c.id) === ImportacaoHolerite.contaId)) ImportacaoHolerite.contaId = '';
    if (contas.length === 1) ImportacaoHolerite.contaId = String(contas[0].id);

    document.getElementById('holCampoConta').classList.remove('hidden');
    document.getElementById('holSemConta').classList.toggle('hidden', contas.length > 0);

    const conta = document.getElementById('holConta');
    conta.classList.toggle('hidden', !contas.length);
    conta.innerHTML = (contas.length > 1 ? '<option value="">— escolha a conta —</option>' : '')
      + contas.map((c) => `<option value="${c.id}">${Formato.texto(c.nome)}</option>`).join('');
    conta.value = ImportacaoHolerite.contaId;
    conta.disabled = travado;

    const pronto = Boolean(ImportacaoHolerite.contaId) && !travado;
    const envio = document.getElementById('holEnvio');
    envio.classList.toggle('hidden', comDocumento);
    envio.classList.toggle('lendo', ImportacaoHolerite.ocupado);
    envio.setAttribute('aria-disabled', String(!pronto));
    document.getElementById('holArquivo').disabled = !pronto;

    document.getElementById('holEnvioTitulo').textContent = ImportacaoHolerite.ocupado
      ? 'Lendo o holerite…'
      : '3 · Solte o PDF aqui, ou clique para escolher';
    let dica = 'SÓ PDF DIGITAL DO DEMONSTRATIVO DE PAGAMENTO';
    if (ImportacaoHolerite.ocupado) dica = 'NADA É LANÇADO NESTE PASSO';
    else if (!ImportacaoHolerite.contaId) dica = 'ESCOLHA A CONTA ANTES';
    document.getElementById('holEnvioDica').textContent = dica;
  },

  falha(erro) {
    return ImportacaoHolerite.MENSAGENS[erro.codigo] || erro.paraGente();
  },

  async enviar(arquivo) {
    if (!arquivo || document.getElementById('holArquivo').disabled) return;
    if (arquivo.size === 0 || arquivo.size > Importacao.TAMANHO_MAXIMO) {
      Importacao.avisar(API.MENSAGENS.ARQUIVO_INVALIDO);
      document.getElementById('holArquivo').value = '';
      return;
    }

    ImportacaoHolerite.ocupado = true;
    Importacao.avisar('');
    Importacao.desenharEtapas();
    try {
      const leitura = await API.lerHolerite(Contexto.ambiente.id, arquivo);
      ImportacaoHolerite.receber(leitura);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoHolerite.falha(erro));
    } finally {
      ImportacaoHolerite.ocupado = false;
      document.getElementById('holArquivo').value = '';
      Importacao.desenharEtapas();
    }
  },

  receber(leitura) {
    ImportacaoHolerite.leitura = leitura;
    ImportacaoHolerite.itens = leitura.itens.map((item) => ({ ...item, marcado: false }));
    ImportacaoHolerite.lancado = leitura.valorJaLancado;
    ImportacaoHolerite.ignorado = 0;
    ImportacaoHolerite.entradas = 0;
    ImportacaoHolerite.saidas = 0;
    ImportacaoHolerite.limparLote();
    ImportacaoHolerite.desenharLeitura();
  },

  desenharLeitura() {
    const leitura = ImportacaoHolerite.leitura;
    const conta = ImportacaoHolerite.conta();
    document.getElementById('holLeitura').classList.remove('hidden');
    document.getElementById('holResumo').innerHTML = [
      `CONTA <b>${Formato.texto(conta ? conta.nome : '—')}</b>`,
      `REFERÊNCIA <b>${Formato.texto(leitura.referencia)}</b>`,
      `PAGO EM <b>${Formato.dia(leitura.dataPagamento)}</b>`,
      `VENCIMENTOS <b>${Formato.dinheiro(leitura.totalVencimentos)}</b>`,
      `DESCONTOS <b>${Formato.dinheiro(leitura.totalDescontos)}</b>`,
      `LÍQUIDO <b>${Formato.dinheiro(leitura.liquido)}</b>`,
    ].join(' · ');

    ImportacaoHolerite.desenharGrid();
    ImportacaoHolerite.desenharRodape();
    ImportacaoHolerite.desenharBarra();
  },

  desenharGrid() {
    const alvo = document.getElementById('holGrid');
    const itens = ImportacaoHolerite.itens;

    if (!itens.length) {
      const nadaVeio = !ImportacaoHolerite.leitura.itens.length;
      alvo.innerHTML = `
        <div class="vazio">
          ${nadaVeio ? 'Todas as linhas deste holerite já foram lançadas.' : '<b>Tudo resolvido.</b>'}
          <div class="hstack gap10 mt18" style="justify-content:center">
            <button class="btn sm" type="button" data-acao="outro">Enviar outro holerite</button>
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
      ${itens.map(ImportacaoHolerite.linha).join('')}`;
  },

  linha(item) {
    return `
      <div class="imp-linha${item.marcado ? ' marcada' : ''}" data-linha="${item.linha}">
        <input type="checkbox" data-acao="marcar" aria-label="Marcar a linha ${item.linha}"
               ${item.marcado ? 'checked' : ''}>
        <input type="text" maxlength="200" data-acao="descrever" value="${Formato.texto(item.descricao)}"
               aria-label="Descrição da linha ${item.linha}">
        <span class="d">${Formato.dia(ImportacaoHolerite.leitura.dataPagamento)}</span>
        <span class="v">${Formato.dinheiro(item.valor)}</span>
      </div>`;
  },

  desenharRodape() {
    const falta = Importacao.soma(ImportacaoHolerite.itens);
    const total = ImportacaoHolerite.leitura.totalVencimentos + ImportacaoHolerite.leitura.totalDescontos;
    const nestaTela = ImportacaoHolerite.entradas || ImportacaoHolerite.saidas
      ? `AQUI: ${Formato.dinheiro(ImportacaoHolerite.entradas)} ENTRADA · ${Formato.dinheiro(ImportacaoHolerite.saidas)} SAÍDA`
      : 'JÁ VIROU LANÇAMENTO';
    const numero = (rotulo, centavos, tom, sub) => `
      <div class="metric">
        <span class="lbl">${rotulo}</span>
        <span class="val ${tom}">${Formato.dinheiro(centavos)}</span>
        <span class="sub">${sub}</span>
      </div>`;

    document.getElementById('holRodape').innerHTML = `
      <div class="imp-rodape">
        ${numero('Total das linhas', total, '', 'VENCIMENTOS + DESCONTOS')}
        ${numero('Lançado', ImportacaoHolerite.lancado, 'lm', nestaTela)}
        ${numero('Ignorado', ImportacaoHolerite.ignorado, '', 'SAIU DAQUI SEM LANÇAR')}
        ${numero('Falta', falta, falta ? 'ac' : 'cy', falta ? 'AINDA NO GRID' : 'NADA NO GRID')}
      </div>`;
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
      Formato.texto(m.nome || Contas.ROTULO_DE_MEIO[m.tipo] || m.tipo)}</option>`).join('');
  },

  desenharBarra() {
    const alvo = document.getElementById('holBarra');
    const marcados = ImportacaoHolerite.itens.filter((item) => item.marcado);
    const n = marcados.length;

    if (!ImportacaoHolerite.itens.length) {
      alvo.innerHTML = '';
      return;
    }

    if (ImportacaoHolerite.confirmandoIgnorar && n) {
      alvo.innerHTML = `
        <div class="imp-barra">
          <div class="confirma">
            <span class="tele">${n === 1 ? 'A LINHA SOME' : `AS ${n} LINHAS SOMEM`} DAQUI, SEM LANÇAR
              NADA. SE VOCÊ ENVIAR ESTE HOLERITE DE NOVO, ${n === 1 ? 'ELA VOLTA' : 'ELAS VOLTAM'}.</span>
            <button class="btn sm danger" type="button" data-acao="ignorar-confirmado">Ignorar (${n})</button>
            <button class="btn sm ghost" type="button" data-acao="cancelar">Cancelar</button>
          </div>
        </div>`;
      return;
    }
    ImportacaoHolerite.confirmandoIgnorar = false;

    const sentido = ImportacaoHolerite.sentido;
    const opcoes = sentido ? Importacao.opcoesDeCategoria(sentido) : { ids: [], html: '' };
    if (!opcoes.ids.includes(ImportacaoHolerite.categoriaId)) ImportacaoHolerite.categoriaId = '';
    const meios = ImportacaoHolerite.opcoesDeMeio();

    const semDescricao = marcados.some((item) => !item.descricao.trim());
    const podeSalvar = n > 0 && sentido !== '' && !semDescricao
      && ImportacaoHolerite.categoriaId !== '' && ImportacaoHolerite.meioId !== ''
      && !ImportacaoHolerite.ocupado;
    const nomeDoSentido = sentido === 'ENTRADA' ? 'entrada' : 'saída';

    let dica = '';
    if (semDescricao) {
      dica = 'Toda linha marcada precisa de descrição.';
    } else if (sentido && !opcoes.ids.length) {
      dica = `Nenhuma categoria de <b>${nomeDoSentido}</b> ainda. Crie uma no <a href="#/cadastro">Cadastro</a>.`;
    } else if (!n) {
      dica = 'Marque as linhas que vão para o mesmo sentido, categoria e meio. Cada uma vira um lançamento.';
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
        <button class="btn primary" type="button" data-acao="salvar" ${podeSalvar ? '' : 'disabled'}>${
          ImportacaoHolerite.ocupado ? 'Salvando…' : `Salvar (${n})`}</button>
        <button class="btn ghost" type="button" data-acao="ignorar"
                ${n && !ImportacaoHolerite.ocupado ? '' : 'disabled'}>Ignorar (${n})</button>
        ${dica ? `<p class="dica">${dica}</p>` : ''}
      </div>`;
    document.getElementById('holSentido').value = sentido;
    document.getElementById('holCategoria').value = ImportacaoHolerite.categoriaId;
    document.getElementById('holMeio').value = ImportacaoHolerite.meioId;
  },

  itemDa(elemento) {
    const linha = Number(elemento.closest('[data-linha]').dataset.linha);
    return ImportacaoHolerite.itens.find((item) => item.linha === linha);
  },

  async salvar() {
    const marcados = ImportacaoHolerite.itens.filter((item) => item.marcado);
    const { sentido, categoriaId, meioId } = ImportacaoHolerite;
    if (!marcados.length || !sentido || !categoriaId || !meioId) return;

    const nomeDaCategoria = document.getElementById('holCategoria').selectedOptions[0].textContent;
    ImportacaoHolerite.ocupado = true;
    Importacao.avisar('');
    ImportacaoHolerite.desenharBarra();

    try {
      await API.lancarItensDeHolerite(Contexto.ambiente.id, {
        documento: ImportacaoHolerite.leitura.documento,
        sentido,
        meioId: Number(meioId),
        categoriaId: Number(categoriaId),
        itens: marcados.map((item) => ({
          linha: item.linha,
          descricao: item.descricao.trim(),
          valor: item.valor,
        })),
      });
      const soma = Importacao.soma(marcados);
      ImportacaoHolerite.lancado += soma;
      if (sentido === 'ENTRADA') ImportacaoHolerite.entradas += soma;
      else ImportacaoHolerite.saidas += soma;
      ImportacaoHolerite.itens = ImportacaoHolerite.itens.filter((item) => !item.marcado);
      ImportacaoHolerite.limparLote();
      const n = marcados.length;
      Importacao.avisar(`${n} lançamento${n > 1 ? 's' : ''} de ${
        sentido === 'ENTRADA' ? 'entrada' : 'saída'} em ${nomeDaCategoria}.`, 'ok');
    } catch (erro) {
      if (tratarFalha(erro)) return;
      Importacao.avisar(ImportacaoHolerite.falha(erro));
    } finally {
      ImportacaoHolerite.ocupado = false;
      ImportacaoHolerite.desenharLeitura();
    }
  },

  ignorar() {
    const marcados = ImportacaoHolerite.itens.filter((item) => item.marcado);
    ImportacaoHolerite.ignorado += Importacao.soma(marcados);
    ImportacaoHolerite.itens = ImportacaoHolerite.itens.filter((item) => !item.marcado);
    ImportacaoHolerite.confirmandoIgnorar = false;
    Importacao.avisar('');
    ImportacaoHolerite.desenharLeitura();
  },

  marcar(item, marcado) {
    item.marcado = marcado;
    ImportacaoHolerite.confirmandoIgnorar = false;
    const linha = document.querySelector(`#holGrid [data-linha="${item.linha}"]`);
    linha.classList.toggle('marcada', marcado);
    linha.querySelector('[data-acao="marcar"]').checked = marcado;
    document.querySelector('#holGrid [data-acao="todas"]').checked =
      ImportacaoHolerite.itens.every((i) => i.marcado);
  },

  pendente() {
    return ImportacaoHolerite.leitura !== null
      && ImportacaoHolerite.itens.length > 0
      && !document.querySelector('[data-tela="importacao"]').classList.contains('hidden');
  },

  ligarOuvintes() {
    document.getElementById('holConta').addEventListener('change', (evento) => {
      ImportacaoHolerite.contaId = evento.target.value;
      Importacao.avisar('');
      Importacao.desenharEtapas();
    });

    document.getElementById('holArquivo').addEventListener('change', (evento) => {
      ImportacaoHolerite.enviar(evento.target.files[0]);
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
      const arquivos = evento.dataTransfer.files;
      if (arquivos.length !== 1) {
        Importacao.avisar('Solte um arquivo só: um holerite por envio.');
        return;
      }
      ImportacaoHolerite.enviar(arquivos[0]);
    });

    const recomecar = () => {
      ImportacaoHolerite.recomecar();
      Importacao.avisar('');
      Importacao.desenharEtapas();
    };
    document.getElementById('holOutro').addEventListener('click', recomecar);

    const leitura = document.getElementById('holLeitura');

    leitura.addEventListener('change', (evento) => {
      const acao = evento.target.dataset.acao;
      if (acao === 'todas') {
        ImportacaoHolerite.itens.forEach((item) => { item.marcado = evento.target.checked; });
        ImportacaoHolerite.confirmandoIgnorar = false;
        ImportacaoHolerite.desenharGrid();
        ImportacaoHolerite.desenharBarra();
      } else if (acao === 'marcar') {
        ImportacaoHolerite.marcar(ImportacaoHolerite.itemDa(evento.target), evento.target.checked);
        ImportacaoHolerite.desenharBarra();
      } else if (acao === 'sentido' || acao === 'categoria' || acao === 'meio') {
        const campo = { sentido: 'sentido', categoria: 'categoriaId', meio: 'meioId' }[acao];
        ImportacaoHolerite[campo] = evento.target.value;
        const id = evento.target.id;
        ImportacaoHolerite.desenharBarra();
        document.getElementById(id).focus();
      }
    });

    leitura.addEventListener('input', (evento) => {
      if (evento.target.dataset.acao !== 'descrever') return;
      ImportacaoHolerite.itemDa(evento.target).descricao = evento.target.value;
      ImportacaoHolerite.desenharBarra();
    });

    leitura.addEventListener('click', async (evento) => {
      const botao = evento.target.closest('button[data-acao]');
      if (!botao || botao.disabled) return;
      const acao = botao.dataset.acao;
      if (acao === 'salvar') {
        await ImportacaoHolerite.salvar();
      } else if (acao === 'ignorar') {
        ImportacaoHolerite.confirmandoIgnorar = true;
        ImportacaoHolerite.desenharBarra();
      } else if (acao === 'ignorar-confirmado') {
        ImportacaoHolerite.ignorar();
      } else if (acao === 'cancelar') {
        ImportacaoHolerite.confirmandoIgnorar = false;
        ImportacaoHolerite.desenharBarra();
      } else if (acao === 'outro') {
        recomecar();
      }
    });

    window.addEventListener('beforeunload', (evento) => {
      if (!ImportacaoHolerite.pendente()) return;
      evento.preventDefault();
      evento.returnValue = '';
    });
  },
};
