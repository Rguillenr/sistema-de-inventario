package pe.hrg.construmet.configuracion;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Permite que el frontend local abierto con Live Server consuma la API en 8080. */
@Configuration
public class CorsLocalConfiguracion implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*", "http://[::1]:*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Content-Type", "X-HRG-CSRF", "X-HRG-BOOTSTRAP-TOKEN")
                .allowCredentials(true)
                .maxAge(3600);
    }
}
