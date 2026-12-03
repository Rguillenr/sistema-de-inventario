package pe.hrg.construmet.servicio;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.modelo.Inventario;
import pe.hrg.construmet.modelo.InventarioFiltro;
import pe.hrg.construmet.modelo.InventarioOpciones;
import pe.hrg.construmet.modelo.InventarioPagina;
import pe.hrg.construmet.modelo.InventarioRepositorio;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class InventarioServicio {

    private final InventarioRepositorio repositorio;
    public InventarioServicio(InventarioRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Transactional(readOnly = true)
    public InventarioPagina buscar(String texto, String tipo, String familia, String categoria,
                                   String subcategoria, int pagina, int tamanio) {
        if (pagina < 0) {
            throw new IllegalArgumentException("La página debe ser cero o mayor.");
        }
        if (tamanio < 1 || tamanio > 100) {
            throw new IllegalArgumentException("El tamaño de página debe estar entre 1 y 100.");
        }
        return repositorio.buscar(new InventarioFiltro(limpiar(texto), limpiar(tipo), limpiar(familia),
                limpiar(categoria), limpiar(subcategoria)), pagina, tamanio);
    }

    @Transactional(readOnly = true)
    public InventarioOpciones opciones(String tipo, String familia, String categoria) {
        return repositorio.opciones(limpiar(tipo), limpiar(familia), limpiar(categoria));
    }

    @Transactional(readOnly = true)
    public List<Inventario> listarActivos() {
        return repositorio.listarActivos();
    }

    @Transactional(readOnly = true)
    public Inventario obtener(Long id) {
        return repositorio.buscarPorId(id)
                .filter(Inventario::activo)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un artículo activo con id " + id + "."));
    }

    @Transactional
    public Inventario crear(InventarioComando comando) {
        if (repositorio.existeCodigo(comando.codigo())) {
            throw new ConflictoNegocioException("Ya existe un artículo con el código indicado.");
        }
        return repositorio.guardar(construirNuevo(comando));
    }

    @Transactional
    public Inventario actualizar(Long id, InventarioComando comando) {
        Inventario actual = obtener(id);
        if (repositorio.existeCodigoEnOtroRegistro(comando.codigo(), id)) {
            throw new ConflictoNegocioException("El código ya pertenece a otro artículo.");
        }
        Inventario actualizado = actual.actualizarCatalogo(
                comando.codigo(), comando.nombre(), comando.tipo(), comando.familia(), comando.categoria(),
                comando.subcategoria(), comando.unidad(), comando.metrosPorUnidad(), comando.stockMinimo(),
                comando.precioUnitario());
        return repositorio.guardar(actualizado);
    }

    @Transactional
    public void desactivar(Long id) {
        Inventario articulo = obtener(id);
        if (articulo.stockActual().signum() > 0)
            throw new ConflictoNegocioException("No se puede desactivar un artículo con saldo. Registra primero el movimiento de ajuste correspondiente.");
        repositorio.guardar(articulo.desactivar());
    }

    private Inventario construirNuevo(InventarioComando comando) {
        return Inventario.nuevo(comando.codigo(), comando.nombre(), comando.tipo(), comando.familia(),
                comando.categoria(), comando.subcategoria(), comando.unidad(), comando.metrosPorUnidad(),
                comando.stockMinimo(), comando.precioUnitario());
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
