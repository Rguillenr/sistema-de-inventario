/**
 * HRG Construmet — Cliente API Central
 * Comunicación centralizada con el backend Spring Boot / JPA en el mismo origen.
 * Sin datos ficticios, sin localStorage como respaldo de datos.
 */

const HRG_API = (() => {
  const getBaseUrl = () => {
    const configured = typeof window.HRG_API_BASE === 'string' ? window.HRG_API_BASE.trim() : '';
    if (configured) return configured.replace(/\/+$/, '');

    // If the static UI is opened with Live Server (5500, 5501, etc.),
    // send API requests to the Spring Boot server instead of that static server.
    const localHosts = new Set(['localhost', '127.0.0.1', '::1']);
    if (localHosts.has(window.location.hostname) && window.location.port !== '8080') {
      const backendOrigin = new URL(window.location.origin);
      backendOrigin.port = '8080';
      return backendOrigin.origin;
    }
    return '';
  };

  // No conservar respuestas entre navegaciones: PMP, pedidos e inventario
  // cambian desde varias pantallas y también desde Workbench. Solo se deduplican
  // GET simultáneos para la misma URL.
  const GET_CACHE_TTL_MS = 0;
  const responseCache = new Map();
  const pendingGets = new Map();

  function cloneData(value) {
    if (value === null || value === undefined) return value;
    return JSON.parse(JSON.stringify(value));
  }

  function invalidatePrefixes(prefixes) {
    const selected = new Set(prefixes);
    const matches = (key) => {
      const pathname = new URL(key, window.location.origin).pathname;
      return [...selected].some(prefix => pathname === prefix || pathname.startsWith(`${prefix}/`));
    };
    for (const key of responseCache.keys()) {
      if (matches(key)) responseCache.delete(key);
    }
    for (const key of pendingGets.keys()) {
      if (matches(key)) pendingGets.delete(key);
    }
    window.dispatchEvent(new CustomEvent('hrg:api-cache-invalidated', { detail: { prefixes: [...selected] } }));
  }

  function invalidateAfterMutation(pathname) {
    const root = pathname.match(/^\/api\/[^/]+/)?.[0];
    if (root === '/api/auth') {
      responseCache.clear();
      pendingGets.clear();
      return;
    }
    const related = {
      '/api/usuarios': ['/api/usuarios'],
      '/api/inventario': ['/api/inventario'],
      '/api/productos': ['/api/productos', '/api/produccion'],
      '/api/ensamblaje': ['/api/ensamblaje', '/api/productos', '/api/produccion'],
      '/api/clientes': ['/api/clientes'],
      '/api/proveedores': ['/api/proveedores'],
      '/api/pedidos': ['/api/pedidos', '/api/produccion'],
      '/api/compras': ['/api/compras', '/api/inventario', '/api/ensamblaje', '/api/pedidos'],
      '/api/produccion': ['/api/produccion', '/api/inventario', '/api/productos', '/api/pedidos'],
      '/api/trabajadores': ['/api/trabajadores', '/api/produccion', '/api/inventario']
    };
    invalidatePrefixes(related[root] || (root ? [root] : []));
  }

  async function request(endpoint, options = {}) {
    const url = `${getBaseUrl()}${endpoint}`;
    const method = (options.method || 'GET').toUpperCase();
    const cacheMode = options.cache || 'default';
    const fetchOptions = { ...options };
    delete fetchOptions.cache;
    const headers = { ...(options.headers || {}) };

    if (fetchOptions.body && typeof fetchOptions.body === 'object' && !(fetchOptions.body instanceof FormData)) {
      headers['Content-Type'] = 'application/json';
      fetchOptions.body = JSON.stringify(fetchOptions.body);
    }

    const cacheKey = new URL(url, window.location.origin).href;
    const cacheable = method === 'GET' && cacheMode !== 'no-store';
    if (cacheable && GET_CACHE_TTL_MS > 0 && cacheMode !== 'reload') {
      const cached = responseCache.get(cacheKey);
      if (cached && cached.expiresAt > Date.now()) return cloneData(cached.data);
      if (cached) responseCache.delete(cacheKey);
      if (pendingGets.has(cacheKey)) return cloneData(await pendingGets.get(cacheKey));
    } else if (cacheable) {
      responseCache.delete(cacheKey);
      if (cacheMode !== 'reload' && pendingGets.has(cacheKey)) return cloneData(await pendingGets.get(cacheKey));
    }

    const networkRequest = (async () => {
      let response;
      const controller = new AbortController();
      const timeoutId = setTimeout(() => controller.abort(), 30_000);
      try {
        if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
          const csrf = sessionStorage.getItem('hrg_csrf');
          if (csrf) headers['X-HRG-CSRF'] = csrf;
        }
        response = await fetch(url, { ...fetchOptions, method, headers, credentials: 'include', signal: controller.signal });
      } catch (networkError) {
        if (networkError.name === 'AbortError') {
          const err = new Error('El servidor tardó más de 30 segundos. Comprueba la conexión con MySQL y vuelve a intentar.');
          err.status = 408;
          err.isTimeout = true;
          throw err;
        }
        const err = new Error('No se pudo conectar con el servidor backend (puerto 8080). Comprueba que Spring Boot esté en ejecución.');
        err.status = 0;
        err.isNetworkError = true;
        throw err;
      } finally {
        clearTimeout(timeoutId);
      }

      if (response.status === 204) {
        if (method !== 'GET') invalidateAfterMutation(new URL(url, window.location.origin).pathname);
        return null;
      }

      if (!response.ok) {
        let errorMessage = `Error HTTP ${response.status}`;
        try {
          const errorData = await response.json();
          if (errorData.message) errorMessage = errorData.message;
          else if (errorData.mensaje) errorMessage = errorData.mensaje;
          else if (errorData.error) errorMessage = errorData.error;
          else if (Array.isArray(errorData.errores) && errorData.errores.length > 0) {
            errorMessage = errorData.errores.join(' · ');
          }
        } catch {
          const text = await response.text().catch(() => '');
          if (text && text.trim().length > 0) errorMessage = text.trim();
        }
        const err = new Error(errorMessage);
        err.status = response.status;
        if (response.status === 401 && !endpoint.startsWith('/api/auth/login') && !endpoint.startsWith('/api/auth/bootstrap')) {
          responseCache.clear();
          pendingGets.clear();
          sessionStorage.removeItem('hrg_session');
          sessionStorage.removeItem('hrg_csrf');
          if (!window.location.pathname.endsWith('/index.html') && window.location.pathname !== '/') {
            window.location.replace('index.html');
          }
        }
        throw err;
      }

      const contentType = response.headers.get('content-type') || '';
      const data = contentType.includes('application/json') ? await response.json() : await response.text();
      if (method !== 'GET') invalidateAfterMutation(new URL(url, window.location.origin).pathname);
      return data;
    })();

    if (!cacheable) return networkRequest;
    pendingGets.set(cacheKey, networkRequest);
    try {
      const data = await networkRequest;
      if (GET_CACHE_TTL_MS > 0 && pendingGets.get(cacheKey) === networkRequest) {
        responseCache.set(cacheKey, { data: cloneData(data), expiresAt: Date.now() + GET_CACHE_TTL_MS });
      }
      return cloneData(data);
    } finally {
      if (pendingGets.get(cacheKey) === networkRequest) pendingGets.delete(cacheKey);
    }
  }
  const get = (endpoint, options = {}) => request(endpoint, { ...options, method: 'GET' });
  const post = (endpoint, body) => request(endpoint, { method: 'POST', body });
  const put = (endpoint, body) => request(endpoint, { method: 'PUT', body });
  const del = (endpoint) => request(endpoint, { method: 'DELETE' });

  return {
    get,
    post,
    put,
    delete: del,
    cache: {
      invalidate: (path) => invalidatePrefixes([path]),
      clear: () => {
        responseCache.clear();
        pendingGets.clear();
      }
    },

    // Autenticación y Cuentas
    auth: {
      login: (credenciales) => post('/api/auth/login', credenciales),
      session: () => get('/api/auth/session'),
      logout: () => post('/api/auth/logout', {}),
      bootstrap: (data, token) => request('/api/auth/bootstrap', {
        method: 'POST', body: data, headers: { 'X-HRG-BOOTSTRAP-TOKEN': token }
      }),
    },
    usuarios: {
      listar: () => get('/api/usuarios'),
      obtener: (id) => get(`/api/usuarios/${id}`),
      crear: (data) => post('/api/usuarios', data),
      actualizar: (id, data) => put(`/api/usuarios/${id}`, data),
      cambiarPassword: (id, data) => put(`/api/usuarios/${id}/password`, data),
      desactivar: (id) => del(`/api/usuarios/${id}`)
    },

    // Inventario General (Almacén)
    inventario: {
      listar: (buscar = '', tipo = '', categoria = '', pagina = 0, tamanio = 20, familia = '', subcategoria = '') => {
        const params = new URLSearchParams();
        if (buscar && buscar.trim()) params.set('buscar', buscar.trim());
        if (tipo && tipo !== 'TODOS') params.set('tipo', tipo);
        if (familia) params.set('familia', familia);
        if (categoria) params.set('categoria', categoria);
        if (subcategoria) params.set('subcategoria', subcategoria);
        params.set('pagina', pagina);
        params.set('tamanio', tamanio);
        return get(`/api/inventario?${params.toString()}`);
      },
      todos: () => get('/api/inventario/todos'),
      catalogos: (tipo = '', familia = '', categoria = '') => {
        const params = new URLSearchParams();
        if (tipo && tipo !== 'TODOS') params.set('tipo', tipo);
        if (familia) params.set('familia', familia);
        if (categoria) params.set('categoria', categoria);
        return get(`/api/inventario/catalogos?${params.toString()}`);
      },
      obtener: (id) => get(`/api/inventario/${id}`),
      crear: (data) => post('/api/inventario', data),
      actualizar: (id, data) => put(`/api/inventario/${id}`, data),
      desactivar: (id) => del(`/api/inventario/${id}`),
      movimientos: (id, pagina = 0, tamanio = 20) =>
        get(`/api/inventario/${id}/movimientos?pagina=${pagina}&tamanio=${tamanio}`),
      registrarMovimiento: (id, data) => post(`/api/inventario/${id}/movimientos`, data),
      registrarEntregaConsumible: (id, data) => post(`/api/inventario/${id}/entregas-consumible`, data),
      editarMovimiento: (id, data) => put(`/api/inventario/movimientos/${id}`, data),
      anularMovimiento: (id) => del(`/api/inventario/movimientos/${id}`),
      registros: (filtros = {}) => {
        const params = new URLSearchParams();
        Object.entries(filtros).forEach(([key, value]) => {
          if (value !== null && value !== undefined && value !== '') params.set(key, value);
        });
        const query = params.toString();
        return get(`/api/inventario/registros${query ? `?${query}` : ''}`);
      }
    },

    // Catálogo de Productos y Tiempos Estándar
    productos: {
      listar: (buscar = '') => {
        const q = buscar && buscar.trim() ? `?buscar=${encodeURIComponent(buscar.trim())}` : '';
        return get(`/api/productos${q}`);
      },
      obtener: (id) => get(`/api/productos/${id}`),
      crear: (data) => post('/api/productos', data),
      actualizar: (id, data) => put(`/api/productos/${id}`, data),
      desactivar: (id) => del(`/api/productos/${id}`),
      tiempos: (id) => get(`/api/productos/${id}/tiempos`),
      guardarTiempos: (id, data) => put(`/api/productos/${id}/tiempos`, data)
    },

    // Inventario de Ensamblaje (Motores, Motorreductores, Cabezales)
    ensamblaje: {
      listar: (buscar = '', activo = null) => {
        const params = new URLSearchParams();
        if (buscar && buscar.trim()) params.set('buscar', buscar.trim());
        if (activo !== null) params.set('activo', activo);
        const q = params.toString() ? `?${params.toString()}` : '';
        return get(`/api/ensamblaje/inventario${q}`);
      },
      obtener: (id) => get(`/api/ensamblaje/inventario/${id}`),
      crear: (data) => post('/api/ensamblaje/inventario', data),
      actualizar: (id, data) => put(`/api/ensamblaje/inventario/${id}`, data),
      desactivar: (id) => del(`/api/ensamblaje/inventario/${id}`),
      movimientos: (id) => get(`/api/ensamblaje/inventario/${id}/movimientos`),
      registrarMovimiento: (id, data) => post(`/api/ensamblaje/inventario/${id}/movimientos`, data),
      componentesPorProducto: (idProducto) =>
        get(`/api/ensamblaje/inventario/productos/${idProducto}/componentes`),
      agregarComponente: (idProducto, data) =>
        post(`/api/ensamblaje/inventario/productos/${idProducto}/componentes`, data),
      actualizarComponente: (idProducto, idDetalle, data) =>
        put(`/api/ensamblaje/inventario/productos/${idProducto}/componentes/${idDetalle}`, data),
      quitarComponente: (idProducto, idDetalle) =>
        del(`/api/ensamblaje/inventario/productos/${idProducto}/componentes/${idDetalle}`),
      modelosPorProducto: idProducto => get(`/api/productos/${idProducto}/modelos`, { cache: 'no-store' }),
      crearModelo: (idProducto, data) => post(`/api/ensamblaje/inventario/productos/${idProducto}/modelos`, data),
      actualizarModelo: (idProducto, idModelo, data) => put(`/api/ensamblaje/inventario/productos/${idProducto}/modelos/${idModelo}`, data),
      eliminarModelo: (idProducto, idModelo) => del(`/api/ensamblaje/inventario/productos/${idProducto}/modelos/${idModelo}`)
    },

    // Catálogo de Clientes y Proveedores
    clientes: {
      listar: (buscar = '') => {
        const q = buscar && buscar.trim() ? `?buscar=${encodeURIComponent(buscar.trim())}` : '';
        return get(`/api/clientes${q}`);
      },
      obtener: (id) => get(`/api/clientes/${id}`),
      crear: (data) => post('/api/clientes', data),
      actualizar: (id, data) => put(`/api/clientes/${id}`, data),
      desactivar: (id) => del(`/api/clientes/${id}`)
    },

    proveedores: {
      listar: (buscar = '') => {
        const q = buscar && buscar.trim() ? `?buscar=${encodeURIComponent(buscar.trim())}` : '';
        return get(`/api/proveedores${q}`);
      },
      obtener: (id) => get(`/api/proveedores/${id}`),
      crear: (data) => post('/api/proveedores', data),
      actualizar: (id, data) => put(`/api/proveedores/${id}`, data),
      desactivar: (id) => del(`/api/proveedores/${id}`)
    },

    // Pedidos de Clientes
    pedidos: {
      listar: (estado = '', frescar = false) => {
        const q = estado ? `?estado=${encodeURIComponent(estado)}` : '';
        return request(`/api/pedidos${q}`, { method: 'GET', cache: frescar ? 'reload' : 'default' });
      },
      obtener: (id, frescar = false) => request(`/api/pedidos/${id}`, { method: 'GET', cache: frescar ? 'reload' : 'default' }),
      crear: (data) => post('/api/pedidos', data),
      actualizar: (id, data) => put(`/api/pedidos/${id}`, data),
      importarCsv: (archivo) => {
        const form = new FormData();
        form.append('archivo', archivo);
        return request('/api/pedidos/importar-csv', { method: 'POST', body: form });
      },
      importarExcel: (archivo) => {
        const form = new FormData();
        form.append('archivo', archivo);
        return request('/api/pedidos/importar-excel', { method: 'POST', body: form });
      },
      eliminar: (id) => del(`/api/pedidos/${id}`)
    },

    // Órdenes de Compra y Recepciones Parciales
    compras: {
      listar: (idPedido = null) => {
        const q = idPedido ? `?idPedido=${idPedido}` : '';
        return get(`/api/compras/ordenes${q}`);
      },
      obtener: (id) => get(`/api/compras/ordenes/${id}`),
      crear: (data) => post('/api/compras/ordenes', data),
      actualizarBorrador: (id, data) => put(`/api/compras/ordenes/${id}`, data),
      enviar: (id) => post(`/api/compras/ordenes/${id}/enviar`, {}),
      registrarRecepcion: (id, idDetalle, data) =>
        post(`/api/compras/ordenes/${id}/detalles/${idDetalle}/recepciones`, data)
    },

    // Planificación y Producción de Planta
    produccion: {
      maestras: () => get('/api/produccion/maestras'),
      asignacionesActivas: () => get('/api/produccion/maestras/asignaciones/activas'),
      maestra: (id) => get(`/api/produccion/maestras/${id}`),
      crearMaestra: (data) => post('/api/produccion/maestras', data),
      eliminarMaestra: (id) => del(`/api/produccion/maestras/${id}`),
      actualizarSecuencia: (id, secuencia) =>
        put(`/api/produccion/maestras/${id}/secuencia`, { secuencia }),
      ordenarOPs: (id, idsEnOrden) =>
        put(`/api/produccion/maestras/${id}/ordenes/secuencia`, { idsEnOrden }),
      ordenarLotes: (idMaestra, idOrden, idsEnOrden) =>
        put(`/api/produccion/maestras/${idMaestra}/ordenes/${idOrden}/lotes/secuencia`, { idsEnOrden }),
      dividirLote: (idMaestra, idOrden, idLote, cantidad) =>
        post(`/api/produccion/maestras/${idMaestra}/ordenes/${idOrden}/lotes/${idLote}/dividir`, { cantidad }),
      listarOrdenes: (filtros = {}) => {
        const params = new URLSearchParams();
        Object.entries(filtros).forEach(([key, value]) => {
          if (value !== null && value !== undefined && value !== '') params.set(key, value);
        });
        const q = params.toString() ? `?${params.toString()}` : '';
        return get(`/api/produccion/ordenes${q}`);
      },
      obtenerOrden: (id) => get(`/api/produccion/ordenes/${id}`),
      lineasDespacho: (id) => get(`/api/produccion/ordenes/${id}/lineas-despacho`),
      avances: (id) => get(`/api/produccion/ordenes/${id}/avances`),
      simularCapacidad: (id, data) =>
        post(`/api/produccion/maestras/${id}/simular-capacidad`, data),
      calcularCompras: (idsPmp) => post('/api/produccion/maestras/calcular-compras', idsPmp),
      iniciarOrden: (id) => post(`/api/produccion/ordenes/${id}/iniciar`, {}),
      registrarAvance: (id, data) => post(`/api/produccion/ordenes/${id}/avances`, data)
      ,
      registrarDespacho: (id, data) => post(`/api/produccion/ordenes/${id}/despachos`, data)
    },

    inventarioProduccion: {
      listar: (filtros = {}) => {
        const params = new URLSearchParams();
        Object.entries(filtros).forEach(([key, value]) => {
          if (value !== null && value !== undefined && value !== '') params.set(key, value);
        });
        const q = params.toString() ? `?${params.toString()}` : '';
        return get(`/api/produccion/inventario${q}`);
      },
    },

    registrosProduccion: {
      listar: (filtros = {}) => {
        const params = new URLSearchParams();
        Object.entries(filtros).forEach(([key, value]) => {
          if (value !== null && value !== undefined && value !== '') params.set(key, value);
        });
        const q = params.toString() ? `?${params.toString()}` : '';
        return get(`/api/produccion/registros${q}`);
      }
    },

    // Personal y Trabajadores
    trabajadores: {
      listar: (buscar = '', activo = null) => {
        const params = new URLSearchParams();
        if (buscar && buscar.trim()) params.set('buscar', buscar.trim());
        if (activo !== null) params.set('activo', activo);
        const q = params.toString() ? `?${params.toString()}` : '';
        return get(`/api/trabajadores${q}`);
      },
      obtener: (id) => get(`/api/trabajadores/${id}`),
      crear: (data) => post('/api/trabajadores', data),
      actualizar: (id, data) => put(`/api/trabajadores/${id}`, data),
      desactivar: (id) => del(`/api/trabajadores/${id}`)
    },

  };
})();

// Exponer la API para scripts clásicos del login y del dashboard.
window.HRG_API = HRG_API;
