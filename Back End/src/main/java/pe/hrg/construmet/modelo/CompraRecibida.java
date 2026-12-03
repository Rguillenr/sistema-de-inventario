package pe.hrg.construmet.modelo;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CompraRecibida(Long id, Long idDetalleOrden, Long idProveedor, LocalDate fecha,
                             String numeroDocumento, String claveIdempotencia,
                             BigDecimal cantidad, BigDecimal precioUnitario,
                             BigDecimal subtotal, String observacion, boolean activo, long version) {
    public static CompraRecibida nueva(Long idDetalle, Long proveedor, LocalDate fecha, String documento,
                                       String claveIdempotencia, BigDecimal cantidad, BigDecimal precio,
                                       String observacion) {
        BigDecimal subtotal = cantidad.multiply(precio).setScale(2, java.math.RoundingMode.HALF_UP);
        return new CompraRecibida(null, idDetalle, proveedor, fecha, documento, claveIdempotencia, cantidad,
                precio, subtotal, observacion, true, 0);
    }
}
