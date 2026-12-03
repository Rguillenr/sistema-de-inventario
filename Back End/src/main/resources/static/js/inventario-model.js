/** Modelo del inventario: filtros y paginación en memoria, sin llamadas HTTP. */
(() => {
  'use strict';

  const normalizar = valor => String(valor || '').trim().toLocaleLowerCase('es');
  const unicosOrdenados = valores => [...new Set(valores.filter(Boolean))]
    .sort((a, b) => a.localeCompare(b, 'es'));

  function catalogos(items, tipo = '', familia = '', categoria = '') {
    const esTipo = item => !tipo || normalizar(item.tipo) === normalizar(tipo);
    const porTipo = items.filter(esTipo);

    return {
      familias: unicosOrdenados(porTipo.map(item => item.familia)),
      categorias: unicosOrdenados(porTipo.map(item => item.categoria)),
      subcategorias: unicosOrdenados(porTipo.map(item => item.subcategoria))
    };
  }

  function consultar(items, filtros, pagina, tamanio) {
    const facets = catalogos(items, filtros.tipo === 'TODOS' ? '' : filtros.tipo,
      filtros.familia, filtros.categoria);
    const termino = normalizar(filtros.buscar);
    const filtrados = items.filter(item =>
      (!filtros.tipo || filtros.tipo === 'TODOS' || item.tipo === filtros.tipo) &&
      (!filtros.familia || item.familia === filtros.familia) &&
      (!filtros.categoria || item.categoria === filtros.categoria) &&
      (!filtros.subcategoria || item.subcategoria === filtros.subcategoria) &&
      (!termino || [item.codigo, item.nombre, item.tipo, item.familia, item.categoria, item.subcategoria]
        .some(valor => normalizar(valor).includes(termino)))
    );
    const totalPaginas = Math.max(1, Math.ceil(filtrados.length / tamanio));
    const paginaActual = Math.min(pagina, totalPaginas - 1);
    const inicio = paginaActual * tamanio;

    return {
      facets,
      data: {
        elementos: filtrados.slice(inicio, inicio + tamanio),
        pagina: paginaActual,
        tamanio,
        totalElementos: filtrados.length,
        totalPaginas
      }
    };
  }

  window.HRGInventarioModel = Object.freeze({ catalogos, consultar });
})();
