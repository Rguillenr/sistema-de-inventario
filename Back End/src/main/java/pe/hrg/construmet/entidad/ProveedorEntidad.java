package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

@Entity
@Table(name = "proveedor")
public class ProveedorEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_proveedor")
    private Long id;
    @Column(name = "ruc", length = 20)
    private String ruc;
    @Column(name = "razon_social", nullable = false, length = 255)
    private String razonSocial;
    @Column(name = "rubro", length = 120)
    private String rubro;
    @Column(name = "contacto", length = 120)
    private String contacto;
    @Column(name = "correo", length = 150)
    private String correo;
    @Column(name = "telefono", length = 30)
    private String telefono;
    @Column(name = "direccion", length = 255)
    private String direccion;
    @Column(name = "activo", nullable = false)
    private boolean activo = true;
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ProveedorEntidad() {
    }

    public static ProveedorEntidad crear(String ruc, String razonSocial, String rubro, String contacto, String correo, String telefono, String direccion) {
        var entidad = new ProveedorEntidad();
        entidad.actualizar(ruc, razonSocial, rubro, contacto, correo, telefono, direccion);
        return entidad;
    }

    public Long getId() {
        return id;
    }

    public String getRuc() {
        return ruc;
    }

    public String getRazonSocial() {
        return razonSocial;
    }

    public String getRubro() {
        return rubro;
    }

    public String getContacto() {
        return contacto;
    }

    public String getCorreo() {
        return correo;
    }

    public String getTelefono() {
        return telefono;
    }

    public String getDireccion() {
        return direccion;
    }

    public boolean isActivo() {
        return activo;
    }

    public void actualizar(String ruc, String razonSocial, String rubro, String contacto, String correo, String telefono, String direccion) {
        this.ruc = ruc;
        this.razonSocial = razonSocial;
        this.rubro = rubro;
        this.contacto = contacto;
        this.correo = correo;
        this.telefono = telefono;
        this.direccion = direccion;
    }

    public void desactivar() {
        this.activo = false;
    }
}
