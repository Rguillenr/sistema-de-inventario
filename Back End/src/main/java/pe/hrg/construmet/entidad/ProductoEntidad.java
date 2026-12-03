package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "producto")
public class ProductoEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_producto")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_inventario")
    private InventarioEntidad inventario;
    @Column(name = "Codigo_SKU", nullable = false, length = 50)
    private String sku;
    @Column(name = "Nombre", nullable = false, length = 150)
    private String nombre;
    @Column(name = "Rubro", nullable = false, length = 50)
    private String rubro;
    @Column(name = "Tipo", nullable = false, length = 50)
    private String tipo;
    @Column(name = "Costo_Produccion", nullable = false, precision = 38, scale = 6)
    private BigDecimal costoProduccion = BigDecimal.ZERO;
    @Column(name = "Precio_Unitario", nullable = false, precision = 19, scale = 6)
    private BigDecimal precioUnitario = BigDecimal.ZERO;
    @Column(name = "Observaciones", length = 500)
    private String observaciones;
    @Column(name = "COD_BOM", length = 50)
    private String codigoBom;
    @Column(name = "COD_Plano", length = 50)
    private String codigoPlano;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ProductoEntidad() {
    }

    public static ProductoEntidad crear(InventarioEntidad inventario, String sku, String nombre, String rubro, String tipo,
                                        BigDecimal costo, BigDecimal precio, String observaciones, String bom, String plano) {
        var entidad = new ProductoEntidad();
        entidad.actualizar(inventario, sku, nombre, rubro, tipo, costo, precio, observaciones, bom, plano);
        return entidad;
    }

    public Long getId() {
        return id;
    }

    public InventarioEntidad getInventario() {
        return inventario;
    }

    public String getSku() {
        return sku;
    }

    public String getNombre() {
        return nombre;
    }

    public String getRubro() {
        return rubro;
    }

    public String getTipo() {
        return tipo;
    }

    public BigDecimal getCostoProduccion() {
        return costoProduccion;
    }

    public void actualizarCostoProduccion(BigDecimal costoProduccion) {
        this.costoProduccion = costoProduccion == null ? BigDecimal.ZERO : costoProduccion;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public String getObservaciones() {
        return observaciones;
    }

    public String getCodigoBom() {
        return codigoBom;
    }

    public String getCodigoPlano() {
        return codigoPlano;
    }

    public boolean isActivo() {
        return activo;
    }

    public void actualizar(InventarioEntidad inventario, String sku, String nombre, String rubro, String tipo,
                           BigDecimal costo, BigDecimal precio, String observaciones, String bom, String plano) {
        this.inventario = inventario;
        this.sku = sku;
        this.nombre = nombre;
        this.rubro = rubro;
        this.tipo = tipo;
        this.costoProduccion = costo;
        this.precioUnitario = precio;
        this.observaciones = observaciones;
        this.codigoBom = bom;
        this.codigoPlano = plano;
    }

    public void desactivar() {
        this.activo = false;
    }
}
