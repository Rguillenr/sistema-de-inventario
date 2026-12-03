package pe.hrg.construmet.configuracion;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Enforces server-side login and CSRF on API writes. */
@Component
public class ApiSesionInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!request.getRequestURI().startsWith(request.getContextPath() + "/api/")
                || "OPTIONS".equalsIgnoreCase(request.getMethod())) return true;

        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("/api/auth/login".equals(path) || "POST".equalsIgnoreCase(request.getMethod())
                && "/api/auth/bootstrap".equals(path)) return true;

        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SesionAplicacion.PRINCIPAL);
        if (!(stored instanceof SesionAplicacion.Principal))
            return reject(response, HttpServletResponse.SC_UNAUTHORIZED, "Inicia sesión para continuar.");

        String method = request.getMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
            String expected = (String) session.getAttribute(SesionAplicacion.CSRF);
            String supplied = request.getHeader("X-HRG-CSRF");
            if (expected == null || supplied == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
                return reject(response, HttpServletResponse.SC_FORBIDDEN, "Token de seguridad inválido o vencido.");
        }
        return true;
    }

    private boolean reject(HttpServletResponse response, int status, String message) throws Exception {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write("{\"estado\":" + status + ",\"mensaje\":\"" + message + "\"}");
        return false;
    }
}
