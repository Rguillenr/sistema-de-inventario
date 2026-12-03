package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ActualizarUsuarioRequest(Long idTrabajador, @NotBlank @Size(max = 60) String nombreUsuario,
            @NotBlank @Size(max = 30) String rol, boolean activo,
            boolean debeCambiarPassword) {
    }
