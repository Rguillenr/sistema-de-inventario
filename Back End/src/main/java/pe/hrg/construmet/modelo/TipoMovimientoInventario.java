package pe.hrg.construmet.modelo;

/**
 * Catálogo de tipos guardados en registro_inv.
 */
public enum TipoMovimientoInventario {
    ENTRADA_COMPRA(true),
    ENTRADA_PRODUCCION(true),
    SALIDA_PRODUCCION(false),
    SALIDA_EPP(false),
    AJUSTE_ENTRADA(true),
    AJUSTE_SALIDA(false),
    DEVOLUCION(true),
    CONSUMO_PINTURA(false),
    SALIDA_ENSAMBLE(false);

    private final boolean sumaStock;

    TipoMovimientoInventario(boolean sumaStock) {
        this.sumaStock = sumaStock;
    }

    public boolean sumaStock() {
        return sumaStock;
    }

}
