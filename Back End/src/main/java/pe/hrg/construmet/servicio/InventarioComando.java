package pe.hrg.construmet.servicio;

import java.math.BigDecimal;

/**
 * Datos editables del catálogo. No admite modificar el stock directamente.
 */
public record InventarioComando(
        String codigo,
        String nombre,
        String tipo,
        String familia,
        String categoria,
        String subcategoria,
        String unidad,
        BigDecimal metrosPorUnidad,
        BigDecimal stockMinimo,
        BigDecimal precioUnitario) {
}
