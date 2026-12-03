package pe.hrg.construmet.servicio;

public interface CatalogoCompras {
    boolean pedidoActivo(Long idPedido);

    boolean proveedorActivo(Long idProveedor);

    boolean articuloActivo(Long idInventario);

    boolean articuloEnsamblajeActivo(Long idInventarioEnsamblaje);

    String nombreProveedor(Long idProveedor);
}
