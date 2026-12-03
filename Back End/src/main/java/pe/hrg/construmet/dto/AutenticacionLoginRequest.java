package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AutenticacionLoginRequest(@NotBlank @Size(max = 60) String nombreUsuario,
                               @NotBlank @Size(max = 200) String password) {
    }
