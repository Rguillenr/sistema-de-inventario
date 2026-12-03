package pe.hrg.construmet.entidad;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "usuario")
public class UsuarioEntidad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_trabajador")
    private TrabajadorEntidad trabajador;
    @Column(name = "nombre_usuario", nullable = false, length = 60)
    private String nombreUsuario;
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;
    @Column(name = "rol", nullable = false, length = 30)
    private String rol;
    @Column(name = "ultimo_acceso")
    private LocalDateTime ultimoAcceso;
    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos;
    @Column(name = "bloqueado_hasta")
    private LocalDateTime bloqueadoHasta;
    @Column(name = "password_actualizado_en")
    private LocalDateTime passwordActualizadoEn;
    @Column(name = "debe_cambiar_password", nullable = false)
    private boolean debeCambiarPassword;
    @Column(name = "activo", nullable = false)
    private boolean activo;

    protected UsuarioEntidad() {
    }

    public static UsuarioEntidad crear(TrabajadorEntidad trabajador, String nombreUsuario, String passwordHash, String rol, boolean debeCambiarPassword) {
        UsuarioEntidad u = new UsuarioEntidad();
        u.trabajador = trabajador;
        u.nombreUsuario = nombreUsuario;
        u.passwordHash = passwordHash;
        u.rol = rol;
        u.debeCambiarPassword = debeCambiarPassword;
        u.activo = true;
        return u;
    }

    public Long getId() {
        return id;
    }

    public TrabajadorEntidad getTrabajador() {
        return trabajador;
    }

    public String getNombreUsuario() {
        return nombreUsuario;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getRol() {
        return rol;
    }

    public LocalDateTime getUltimoAcceso() {
        return ultimoAcceso;
    }

    public LocalDateTime getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public boolean isDebeCambiarPassword() {
        return debeCambiarPassword;
    }

    public boolean isActivo() {
        return activo;
    }

    public void actualizarPerfil(TrabajadorEntidad trabajador, String nombreUsuario, String rol, boolean activo, boolean debeCambiarPassword) {
        this.trabajador = trabajador;
        this.nombreUsuario = nombreUsuario;
        this.rol = rol;
        this.activo = activo;
        this.debeCambiarPassword = debeCambiarPassword;
        if (!activo) bloqueadoHasta = null;
    }

    public void cambiarPassword(String passwordHash, boolean debeCambiarPassword) {
        this.passwordHash = passwordHash;
        this.debeCambiarPassword = debeCambiarPassword;
        this.intentosFallidos = 0;
        this.bloqueadoHasta = null;
        this.passwordActualizadoEn = LocalDateTime.now();
    }

    public void desactivar() {
        activo = false;
        bloqueadoHasta = null;
    }

    public boolean estaBloqueado(LocalDateTime ahora) {
        return bloqueadoHasta != null && bloqueadoHasta.isAfter(ahora);
    }

    public void accesoCorrecto(LocalDateTime fecha) {
        ultimoAcceso = fecha;
        intentosFallidos = 0;
        bloqueadoHasta = null;
    }

    public void accesoFallido(LocalDateTime ahora) {
        if (intentosFallidos < Short.MAX_VALUE) intentosFallidos++;
        if (intentosFallidos >= 5) bloqueadoHasta = ahora.plusMinutes(15);
    }
}
