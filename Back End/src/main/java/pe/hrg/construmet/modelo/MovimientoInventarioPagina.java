package pe.hrg.construmet.modelo;

import java.util.List;

public record MovimientoInventarioPagina(
        List<MovimientoInventario> elementos,
        int pagina,
        int tamanio,
        long totalElementos,
        int totalPaginas) {
}
