package pe.hrg.construmet.modelo;

import java.util.Optional;
import java.util.List;

/**
 * Puerto de persistencia del catálogo; el dominio no depende de JPA.
 */
public interface InventarioRepositorio {

    InventarioPagina buscar(InventarioFiltro filtro, int pagina, int tamanio);

    List<Inventario> listarActivos();

    InventarioOpciones opciones(String tipo, String familia, String categoria);

    Optional<Inventario> buscarPorId(Long id);

    Optional<Inventario> buscarPorIdParaActualizar(Long id);

    boolean existeCodigo(String codigo);

    boolean existeCodigoEnOtroRegistro(String codigo, Long id);

    Inventario guardar(Inventario inventario);

}
