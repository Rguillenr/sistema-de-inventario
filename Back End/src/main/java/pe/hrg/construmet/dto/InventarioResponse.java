package pe.hrg.construmet.dto;
import pe.hrg.construmet.modelo.Inventario;

import java.math.BigDecimal;

public record InventarioResponse(
        Long id,
        String codigo,
        String nombre,
        String tipo,
        String familia,
        String categoria,
        String subcategoria,
        String unidad,
        BigDecimal metrosPorUnidad,
        BigDecimal stockActual,
        BigDecimal stockMinimo,
        BigDecimal precioUnitario,
        String precioUnitarioExacto,
        boolean activo,
        long version) {

    public static InventarioResponse desde(Inventario item) {
        return new InventarioResponse(item.id(), item.codigo(), item.nombre(), item.tipo(), item.familia(),
                item.categoria(), item.subcategoria(), item.unidad(), item.metrosPorUnidad(), item.stockActual(),
                item.stockMinimo(), item.precioUnitario(), item.precioUnitario().toPlainString(), item.activo(), item.version());
    }
}
