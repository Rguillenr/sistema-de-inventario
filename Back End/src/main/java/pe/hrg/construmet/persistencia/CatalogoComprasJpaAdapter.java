package pe.hrg.construmet.persistencia;

import pe.hrg.construmet.repositorio.InventarioJpaRepositorio;
import pe.hrg.construmet.repositorio.PedidoJpaRepositorio;
import pe.hrg.construmet.repositorio.ProveedorJpaRepositorio;
import pe.hrg.construmet.servicio.CatalogoCompras;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import org.springframework.stereotype.Repository;

@Repository
public class CatalogoComprasJpaAdapter implements CatalogoCompras {
    private final PedidoJpaRepositorio pedidos;
    private final ProveedorJpaRepositorio proveedores;
    private final InventarioJpaRepositorio inventario;
    private final ConsultaJpa db;

    public CatalogoComprasJpaAdapter(PedidoJpaRepositorio pedidos, ProveedorJpaRepositorio proveedores,
                                     InventarioJpaRepositorio inventario, ConsultaJpa db) {
        this.pedidos = pedidos;
        this.proveedores = proveedores;
        this.inventario = inventario;
        this.db = db;
    }

    @Override
    public boolean pedidoActivo(Long idPedido) {
        return pedidos.findByIdAndActivoTrue(idPedido).isPresent();
    }

    @Override
    public boolean proveedorActivo(Long idProveedor) {
        return proveedores.existsByIdAndActivoTrue(idProveedor);
    }

    @Override
    public boolean articuloActivo(Long idInventario) {
        return inventario.existsByIdAndActivoTrue(idInventario);
    }

    @Override
    public boolean articuloEnsamblajeActivo(Long id) {
        return id != null && db.escalar("SELECT COUNT(*) FROM inventario WHERE id_inventario=? AND TIP_INV='ENSAMBLAJE' AND activo=TRUE", Integer.class, id) > 0;
    }

    @Override
    public String nombreProveedor(Long idProveedor) {
        return proveedores.findById(idProveedor).map(x -> x.getRazonSocial())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe proveedor con id " + idProveedor + "."));
    }
}
