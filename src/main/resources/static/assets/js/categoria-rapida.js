const CategoriaRapida = {
  arvore: [],
  nivel: 'RAIZ',
  sentido: 'SAIDA',
  cor: 'OCRE',
  voltarPara: null,
  ocupado: false,

  aberto() {
    return !document.getElementById('qc').hidden;
  },

  sentidoDoContexto() {
    if (!document.getElementById('modalCompleto').hidden && Lancar.aba !== 'TRANSFERENCIA') {
      return Lancar.SENTIDO_DA_ABA[Lancar.aba];
    }
    if (!document.getElementById('qa').hidden) return Lancar.sentidoRapido;
    const edicao = document.getElementById('edSentido');
    if (edicao && edicao.offsetParent) return edicao.value;
    if (ImportacaoHolerite.sentido) return ImportacaoHolerite.sentido;
    return 'SAIDA';
  },

  async abrir() {
    if (CategoriaRapida.aberto()) return;
    CategoriaRapida.voltarPara = document.activeElement;
    CategoriaRapida.sentido = CategoriaRapida.sentidoDoContexto();
    CategoriaRapida.avisar('');
    document.getElementById('qcNome').value = '';
    const qc = document.getElementById('qc');
    qc.classList.toggle('ao-lado', !document.getElementById('qa').hidden);
    qc.hidden = false;
    CategoriaRapida.desenhar();
    document.getElementById('qcNome').focus();
    await CategoriaRapida.carregar();
  },

  fechar() {
    document.getElementById('qc').hidden = true;
    const voltar = CategoriaRapida.voltarPara;
    CategoriaRapida.voltarPara = null;
    if (voltar && document.contains(voltar)) voltar.focus();
  },

  async carregar() {
    try {
      CategoriaRapida.arvore = (await API.arvoreDeCategorias(Contexto.ambiente.id)).itens;
    } catch (erro) {
      if (tratarFalha(erro)) return;
      CategoriaRapida.avisar(erro.paraGente());
      return;
    }
    CategoriaRapida.desenhar();
  },

  raizesDoSentido() {
    return CategoriaRapida.arvore.filter((raiz) => !raiz.sistema && !raiz.inativa
      && raiz.sentido === CategoriaRapida.sentido);
  },

  desenhar() {
    const sub = CategoriaRapida.nivel === 'SUB';
    document.querySelectorAll('#qcNivel [data-nivel]').forEach((botao) =>
      botao.classList.toggle('on', botao.dataset.nivel === CategoriaRapida.nivel));
    document.querySelectorAll('#qcSentido [data-sentido]').forEach((botao) =>
      botao.classList.toggle('on', botao.dataset.sentido === CategoriaRapida.sentido));

    document.getElementById('qcCampoCor').classList.toggle('hidden', sub);
    document.getElementById('qcCores').innerHTML = Cadastro.PALETA.map((cor) =>
      `<button type="button" class="swatch${cor === CategoriaRapida.cor ? ' on' : ''}"
         data-cor="${cor}" style="--sw:${Formato.tom(cor)}" title="${cor}"
         aria-label="Cor ${cor}" aria-pressed="${cor === CategoriaRapida.cor}"></button>`).join('');

    document.getElementById('qcCampoPai').classList.toggle('hidden', !sub);
    const pai = document.getElementById('qcPai');
    const escolhido = pai.value;
    const raizes = CategoriaRapida.raizesDoSentido();
    pai.innerHTML = raizes.length
      ? raizes.map((raiz) => `<option value="${raiz.id}">${Formato.texto(raiz.nome)}</option>`).join('')
      : `<option value="">— nenhuma categoria de ${CategoriaRapida.sentido === 'SAIDA' ? 'saída' : 'entrada'} —</option>`;
    if (raizes.some((raiz) => String(raiz.id) === escolhido)) pai.value = escolhido;

    CategoriaRapida.explicarPai();
    document.getElementById('btnCategoriaRapida').textContent = CategoriaRapida.ocupado
      ? 'Criando…' : sub ? 'Criar subcategoria' : 'Criar categoria';
    document.getElementById('btnCategoriaRapida').disabled = CategoriaRapida.ocupado
      || (sub && !raizes.length);
  },

  explicarPai() {
    const dica = document.getElementById('qcPaiDica');
    const raizes = CategoriaRapida.raizesDoSentido();
    const raiz = raizes.find((r) => String(r.id) === document.getElementById('qcPai').value);
    let frase = '';
    if (!raizes.length) {
      frase = 'Crie a categoria primeiro: troque para <b>Categoria</b> acima.';
    } else if (raiz && !raiz.filhas.some((filha) => !filha.inativa)) {
      frase = `É a primeira subcategoria de <b>${Formato.texto(raiz.nome)}</b>: daqui em diante,
        lançar em ${Formato.texto(raiz.nome)} pede uma subcategoria. O que já está lançado nela fica como está.`;
    }
    dica.innerHTML = frase;
    dica.classList.toggle('hidden', !frase);
  },

  async criar() {
    const nome = document.getElementById('qcNome').value.trim();
    if (!nome) {
      document.getElementById('qcNome').focus();
      return;
    }
    const sub = CategoriaRapida.nivel === 'SUB';
    const corpo = sub
      ? { nome, paiId: Number(document.getElementById('qcPai').value) }
      : { nome, sentido: CategoriaRapida.sentido, cor: CategoriaRapida.cor };

    CategoriaRapida.ocupado = true;
    CategoriaRapida.avisar('');
    CategoriaRapida.desenhar();
    try {
      const criada = await API.criarCategoria(Contexto.ambiente.id, corpo);
      const arvore = (await API.arvoreDeCategorias(Contexto.ambiente.id)).itens;
      CategoriaRapida.arvore = arvore;
      CategoriaRapida.fechar();
      document.dispatchEvent(new CustomEvent('categorias:mudaram', { detail: { arvore, criada } }));
      const pai = sub ? arvore.find((raiz) => raiz.id === criada.paiId) : null;
      CategoriaRapida.anunciar(pai
        ? `Subcategoria ${criada.nome} criada em ${pai.nome}.`
        : `Categoria ${criada.nome} criada.`);
    } catch (erro) {
      if (tratarFalha(erro)) return;
      CategoriaRapida.avisar(erro.paraGente());
    } finally {
      CategoriaRapida.ocupado = false;
      CategoriaRapida.desenhar();
    }
  },

  avisar(mensagem) {
    document.getElementById('qcAviso').innerHTML = mensagem
      ? `<div class="aviso err">${Formato.texto(mensagem)}</div>` : '';
  },

  anunciar(mensagem) {
    const alvo = document.getElementById('qcFeito');
    alvo.textContent = mensagem;
    alvo.hidden = false;
    clearTimeout(CategoriaRapida.relogio);
    CategoriaRapida.relogio = setTimeout(() => { alvo.hidden = true; }, 3500);
  },

  aoTeclar(evento) {
    if (CategoriaRapida.aberto()) {
      if (evento.key === 'Escape') {
        evento.stopPropagation();
        CategoriaRapida.fechar();
      }
      return;
    }
    if (evento.key !== 'c' && evento.key !== 'C') return;
    if (document.body.classList.contains('so-leitura')) return;
    if (evento.metaKey || evento.ctrlKey || evento.altKey) return;
    const foco = document.activeElement;
    if (foco && /^(INPUT|TEXTAREA|SELECT)$/.test(foco.tagName)) return;
    evento.preventDefault();
    CategoriaRapida.abrir();
  },

  ligar() {
    document.getElementById('fabCategoria').addEventListener('click', CategoriaRapida.abrir);
    document.getElementById('qc').addEventListener('click', (evento) => {
      if (evento.target.id === 'qc') CategoriaRapida.fechar();
    });
    document.getElementById('qcNivel').addEventListener('click', (evento) => {
      const botao = evento.target.closest('[data-nivel]');
      if (!botao) return;
      CategoriaRapida.nivel = botao.dataset.nivel;
      CategoriaRapida.desenhar();
      document.getElementById('qcNome').focus();
    });
    document.getElementById('qcSentido').addEventListener('click', (evento) => {
      const botao = evento.target.closest('[data-sentido]');
      if (!botao) return;
      CategoriaRapida.sentido = botao.dataset.sentido;
      CategoriaRapida.desenhar();
    });
    document.getElementById('qcCores').addEventListener('click', (evento) => {
      const botao = evento.target.closest('[data-cor]');
      if (!botao) return;
      CategoriaRapida.cor = botao.dataset.cor;
      CategoriaRapida.desenhar();
    });
    document.getElementById('qcPai').addEventListener('change', CategoriaRapida.explicarPai);
    document.getElementById('fCategoriaRapida').addEventListener('submit', async (evento) => {
      evento.preventDefault();
      await CategoriaRapida.criar();
    });
    document.addEventListener('keydown', CategoriaRapida.aoTeclar, true);
  },
};
