package pe.hrg.construmet.modelo;

import java.time.LocalDate;

public record OrdenCompra(Long id, Long idPedido, Long idProveedor, String codigo, LocalDate fecha,
                          String estado, String observacion, boolean activo, long version) {
    public static OrdenCompra borrador(Long pedido, Long proveedor, String codigo,
                                       LocalDate fecha, String observacion) {
        return new OrdenCompra(null, pedido, proveedor, codigo, fecha, "BORRADOR", observacion, true, 0);
    }

    public OrdenCompra conEstado(String nuevoEstado) {
        return new OrdenCompra(id, idPedido, idProveedor, codigo, fecha, nuevoEstado,
                observacion, activo, version);
    }

    public OrdenCompra actualizarBorrador(Long pedido, Long proveedor, String nuevoCodigo, LocalDate nuevaFecha, String nuevaObservacion) {
        return new OrdenCompra(id, pedido, proveedor, nuevoCodigo, nuevaFecha, estado, nuevaObservacion, activo, version);
    }
}
