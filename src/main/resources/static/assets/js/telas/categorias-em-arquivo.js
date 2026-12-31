const CategoriasEmArquivo = {
  FORMATO: 'cyberbank-categorias',
  VERSAO: 1,

  ligarOuvintes() {
    const arquivo = document.getElementById('arquivoCategorias');
    document.getElementById('btnExportarCategorias').addEventListener('click', CategoriasEmArquivo.exportar);
    document.getElementById('btnImportarCategorias').addEventListener('click', () => arquivo.click());
    arquivo.addEventListener('change', async () => {
      const [escolhido] = arquivo.files;
      if (escolhido) await CategoriasEmArquivo.importar(escolhido);
      arquivo.value = '';
    });
  },

  conteudo(arvore) {
    return {
      formato: CategoriasEmArquivo.FORMATO,
      versao: CategoriasEmArquivo.VERSAO,
      categorias: arvore.filter((raiz) => !raiz.sistema).map((raiz) => ({
        nome: raiz.nome,
        sentido: raiz.sentido,
        cor: raiz.cor,
        inativa: raiz.inativa,
        subcategorias: raiz.filhas.map(({ nome, inativa }) => ({ nome, inativa })),
      })),
    };
  },

  async exportar() {
    await Cadastro.recarregar();
    if (!Cadastro.arvore.length) {
      Cadastro.avisar('Nenhuma categoria sua para exportar.', 'err');
      return;
    }
    const texto = JSON.stringify(CategoriasEmArquivo.conteudo(Cadastro.arvore), null, 2);
    const endereco = URL.createObjectURL(new Blob([texto], { type: 'application/json' }));
    const link = document.createElement('a');
    link.href = endereco;
    link.download = 'cyberbank-categorias.json';
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(endereco), 1000);
  },

  ler(texto) {
    let dados;
    try {
      dados = JSON.parse(texto);
    } catch {
      return null;
    }
    const nomeado = (item) => Boolean(item) && typeof item.nome === 'string'
      && item.nome.trim() !== '' && item.nome.trim().length <= 80;
    const valido = dados?.formato === CategoriasEmArquivo.FORMATO
      && dados.versao === CategoriasEmArquivo.VERSAO
      && Array.isArray(dados.categorias)
      && dados.categorias.every((raiz) => nomeado(raiz)
        && ['ENTRADA', 'SAIDA'].includes(raiz.sentido)
        && Cadastro.PALETA.includes(raiz.cor)
        && Array.isArray(raiz.subcategorias)
        && raiz.subcategorias.every(nomeado));
    return valido ? dados.categorias : null;
  },

  retirar(disponiveis, serve) {
    const posicao = disponiveis.findIndex(serve);
    return posicao < 0 ? null : disponiveis.splice(posicao, 1)[0];
  },

  async importar(arquivo) {
    const categorias = CategoriasEmArquivo.ler(await arquivo.text());
    if (!categorias) {
      Cadastro.avisar('Este não é um arquivo de categorias exportado pelo Cyberbank. Nada foi criado.', 'err');
      return;
    }

    const ambienteId = Contexto.ambiente.id;
    const botao = document.getElementById('btnImportarCategorias');
    const rotulo = botao.textContent;
    botao.disabled = true;
    botao.textContent = 'Importando…';
    let criadas = 0;
    let existentes = 0;
    try {
      const raizes = [...(await API.arvoreDeCategorias(ambienteId)).itens];
      for (const raiz of categorias) {
        const achada = CategoriasEmArquivo.retirar(raizes, (r) =>
          r.nome === raiz.nome.trim() && r.sentido === raiz.sentido);
        const { id } = achada || await API.criarCategoria(ambienteId, {
          nome: raiz.nome, sentido: raiz.sentido, cor: raiz.cor,
        });
        if (achada) existentes += 1;
        else criadas += 1;

        const filhas = achada ? [...achada.filhas] : [];
        for (const sub of raiz.subcategorias) {
          if (CategoriasEmArquivo.retirar(filhas, (f) => f.nome === sub.nome.trim())) {
            existentes += 1;
            continue;
          }
          const criada = await API.criarCategoria(ambienteId, { nome: sub.nome, paiId: id });
          criadas += 1;
          if (sub.inativa) await API.alterarCategoria(ambienteId, criada.id, { inativa: true });
        }
        if (!achada && raiz.inativa) await API.alterarCategoria(ambienteId, id, { inativa: true });
      }
      await Cadastro.recarregar();
      Cadastro.avisar(`${criadas} categoria${criadas === 1 ? '' : 's'} criada${criadas === 1 ? '' : 's'}${
        existentes ? ` · ${existentes} já existia${existentes === 1 ? '' : 'm'}` : ''}.`, 'ok');
    } catch (erro) {
      if (criadas) await Cadastro.recarregar();
      Cadastro.tratar(erro);
    } finally {
      botao.disabled = false;
      botao.textContent = rotulo;
    }
  },
};
