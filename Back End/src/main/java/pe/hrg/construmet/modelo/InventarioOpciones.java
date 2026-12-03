package pe.hrg.construmet.modelo;

import java.util.List;

/** Valores disponibles para los filtros dependientes del inventario activo. */
public record InventarioOpciones(List<String> familias, List<String> categorias, List<String> subcategorias) {
}
