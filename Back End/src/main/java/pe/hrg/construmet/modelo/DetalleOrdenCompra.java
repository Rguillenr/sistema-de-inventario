package pe.hrg.construmet.modelo;

import java.math.BigDecimal;

public record DetalleOrdenCompra(Long id, Long idOrdenCompra, Long idInventario, Long idInventarioEnsamblaje,
                                 BigDecimal cantidadSolicitada, BigDecimal precioUnitarioEstimado,
                                 String observacion) {
    public DetalleOrdenCompra(Long id, Long idOrdenCompra, Long idInventario, BigDecimal cantidad, BigDecimal precio, String observacion) {
        this(id, idOrdenCompra, idInventario, null, cantidad, precio, observacion);
    }

    public static DetalleOrdenCompra nuevo(Long idOrden, Long idInventario, BigDecimal cantidad,
                                           BigDecimal precioEstimado, String observacion) {
        return new DetalleOrdenCompra(null, idOrden, idInventario, null, cantidad, precioEstimado, observacion);
    }

    public static DetalleOrdenCompra nuevoEnsamblaje(Long idOrden, Long idInventarioEnsamblaje, BigDecimal cantidad, BigDecimal precioEstimado, String observacion) {
        return new DetalleOrdenCompra(null, idOrden, null, idInventarioEnsamblaje, cantidad, precioEstimado, observacion);
    }
}
