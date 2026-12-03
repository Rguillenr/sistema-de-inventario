package pe.hrg.construmet.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CrearOrdenCompraCommand(Long idPedido, Long idProveedor, String codigo, LocalDate fecha,
                                      String observacion, List<LineaCommand> detalles) {
    public record LineaCommand(Long idInventario, Long idInventarioEnsamblaje, BigDecimal cantidad,
                               BigDecimal precioEstimado,
                               String observacion) {
        public LineaCommand(Long idInventario, BigDecimal cantidad, BigDecimal precioEstimado, String observacion) {
            this(idInventario, null, cantidad, precioEstimado, observacion);
        }
    }
}
