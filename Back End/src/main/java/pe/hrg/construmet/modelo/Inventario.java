package pe.hrg.construmet.modelo;

import java.math.BigDecimal;

/**
 * Modelo de negocio del catálogo de inventario. El saldo solo cambia mediante movimientos.
 */
public record Inventario(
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
        boolean activo,
        long version) {

    public static Inventario nuevo(String codigo, String nombre, String tipo, String familia,
                                   String categoria, String subcategoria, String unidad,
                                   BigDecimal metrosPorUnidad, BigDecimal stockMinimo,
                                   BigDecimal precioUnitario) {
        return new Inventario(null, codigo, nombre, tipo, familia, categoria, subcategoria,
                unidad, metrosPorUnidad, BigDecimal.ZERO, stockMinimo, precioUnitario, true, 0);
    }

    public Inventario actualizarCatalogo(String codigo, String nombre, String tipo, String familia,
                                         String categoria, String subcategoria, String unidad,
                                         BigDecimal metrosPorUnidad, BigDecimal stockMinimo,
                                         BigDecimal precioUnitario) {
        return new Inventario(id, codigo, nombre, tipo, familia, categoria, subcategoria,
                unidad, metrosPorUnidad, stockActual, stockMinimo, precioUnitario, activo, version);
    }

    public Inventario desactivar() {
        return new Inventario(id, codigo, nombre, tipo, familia, categoria, subcategoria,
                unidad, metrosPorUnidad, stockActual, stockMinimo, precioUnitario, false, version);
    }

    public Inventario actualizarStock(BigDecimal nuevoStock) {
        return new Inventario(id, codigo, nombre, tipo, familia, categoria, subcategoria,
                unidad, metrosPorUnidad, nuevoStock, stockMinimo, precioUnitario, activo, version);
    }
}
