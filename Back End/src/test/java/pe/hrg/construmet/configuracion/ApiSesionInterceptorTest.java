package pe.hrg.construmet.configuracion;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class ApiSesionInterceptorTest {
    private final ApiSesionInterceptor interceptor = new ApiSesionInterceptor();

    @Test
    void bloqueaApisSinSesionYDejaPublicoSoloElLogin() throws Exception {
        var apiRequest = new MockHttpServletRequest("GET", "/api/pedidos");
        var apiResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(apiRequest, apiResponse, null));
        assertEquals(401, apiResponse.getStatus());

        var login = new MockHttpServletRequest("POST", "/api/auth/login");
        assertTrue(interceptor.preHandle(login, new MockHttpServletResponse(), null));
    }

    @Test
    void permiteGestionUsuariosALaSesionAutenticadaMientrasSeConfiguranRoles() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/usuarios");
        request.getSession(true).setAttribute(SesionAplicacion.PRINCIPAL,
                new SesionAplicacion.Principal(4L, "operador", "OPERADOR", null, null, false));
        var response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(request, response, null));
    }

    @Test
    void exigeTokenCsrfParaEscriturasYPermiteTokenValido() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/pedidos");
        var session = request.getSession(true);
        session.setAttribute(SesionAplicacion.PRINCIPAL,
                new SesionAplicacion.Principal(1L, "admin", "ADMIN", null, null, false));
        session.setAttribute(SesionAplicacion.CSRF, "token-seguro");
        var response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, null));
        assertEquals(403, response.getStatus());

        request.addHeader("X-HRG-CSRF", "token-seguro");
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), null));
    }
}
