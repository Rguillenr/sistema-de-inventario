package pe.hrg.construmet.modelo;

import java.util.List;

public record RegistroInventarioPagina(List<RegistroInventario> elementos, int pagina, int tamanio,
                                       long totalElementos, int totalPaginas) {
}
