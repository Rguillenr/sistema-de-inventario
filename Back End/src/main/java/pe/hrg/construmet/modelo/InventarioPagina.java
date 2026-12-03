package pe.hrg.construmet.modelo;

import java.util.List;

/**
 * Resultado paginado independiente de Spring Data.
 */
public record InventarioPagina(
        List<Inventario> elementos,
        int pagina,
        int tamanio,
        long totalElementos,
        int totalPaginas) {
}
