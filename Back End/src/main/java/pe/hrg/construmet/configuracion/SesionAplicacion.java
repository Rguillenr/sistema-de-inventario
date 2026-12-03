package pe.hrg.construmet.configuracion;

/** Keys and principal shape stored only in the server-side HTTP session. */
public final class SesionAplicacion {
    public static final String PRINCIPAL = "hrg.principal";
    public static final String CSRF = "hrg.csrf";

    private SesionAplicacion() { }

    public record Principal(Long idUsuario, String nombreUsuario, String rol, Long idTrabajador,
                            String trabajador, boolean debeCambiarPassword) { }
}
