package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "pedido_detalle")
public class PedidoDetalleEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_detalle")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_pedido", nullable = false)
    private PedidoEntidad pedido;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_producto", nullable = false)
    private ProductoEntidad producto;
    @Column(name = "descripcion_configuracion", length = 200)
    private String descripcionConfiguracion;
    @Column(name = "lleva_componentes_ensamblaje", nullable = false)
    private boolean llevaComponentesEnsamblaje;
    @Column(name = "configuracion_ensamblaje_definida", nullable = false)
    private boolean configuracionEnsamblajeDefinida;
    @Column(name = "cantidad", nullable = false, precision = 19, scale = 4)
    private BigDecimal cantidad;
    @Column(name = "cantidad_atendida", nullable = false, precision = 19, scale = 4)
    private BigDecimal cantidadAtendida = BigDecimal.ZERO;
    @Column(name = "precio_unitario", precision = 19, scale = 6)
    private BigDecimal precioUnitario;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PedidoDetalleEntidad() {
    }

    public static PedidoDetalleEntidad crear(PedidoEntidad pedido, ProductoEntidad producto, BigDecimal cantidad,
                                             BigDecimal precioUnitario, String descripcionConfiguracion,
                                             boolean llevaComponentesEnsamblaje, boolean configuracionEnsamblajeDefinida) {
        var x = new PedidoDetalleEntidad();
        x.pedido = pedido;
        x.producto = producto;
        x.cantidad = cantidad;
        x.precioUnitario = precioUnitario;
        x.descripcionConfiguracion = descripcionConfiguracion;
        x.llevaComponentesEnsamblaje = llevaComponentesEnsamblaje;
        x.configuracionEnsamblajeDefinida = configuracionEnsamblajeDefinida;
        return x;
    }

    public static PedidoDetalleEntidad crear(PedidoEntidad pedido, ProductoEntidad producto, BigDecimal cantidad,
                                             BigDecimal precioUnitario) {
        return crear(pedido, producto, cantidad, precioUnitario, null, false, false);
    }

    public static PedidoDetalleEntidad crear(PedidoEntidad pedido, ProductoEntidad producto, BigDecimal cantidad,
                                             BigDecimal precioUnitario, String descripcionConfiguracion,
                                             boolean llevaComponentesEnsamblaje) {
        return crear(pedido, producto, cantidad, precioUnitario, descripcionConfiguracion, llevaComponentesEnsamblaje, true);
    }

    public Long getId() {
        return id;
    }

    public PedidoEntidad getPedido() {
        return pedido;
    }

    public ProductoEntidad getProducto() {
        return producto;
    }

    public BigDecimal getCantidad() {
        return cantidad;
    }

    public String getDescripcionConfiguracion() { return descripcionConfiguracion; }

    public boolean isLlevaComponentesEnsamblaje() { return llevaComponentesEnsamblaje; }
    public boolean isConfiguracionEnsamblajeDefinida() { return configuracionEnsamblajeDefinida; }

    public BigDecimal getCantidadAtendida() {
        return cantidadAtendida;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public boolean isActivo() {
        return activo;
    }

    public void desactivar() {
        this.activo = false;
    }
}
