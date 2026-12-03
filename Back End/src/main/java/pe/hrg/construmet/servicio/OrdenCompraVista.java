package pe.hrg.construmet.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record OrdenCompraVista(Long id, Long idPedido, Long idProveedor, String proveedor,
                               String codigo, LocalDate fecha, String estado, String observacion,
                               List<LineaVista> detalles) {
    public record LineaVista(Long id, Long idInventario, Long idInventarioEnsamblaje, boolean comprado, BigDecimal cantidadSolicitada,
                             BigDecimal cantidadRecibida, BigDecimal pendiente,
                             BigDecimal precioUnitarioEstimado, String observacion,
                             List<RecepcionVista> recepciones) {
    }

    public record RecepcionVista(Long idCompra, LocalDate fecha, String numeroDocumento,
                                 BigDecimal cantidad, BigDecimal precioUnitario,
                                 BigDecimal subtotal, String observacion) {
    }
}
