package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AutenticacionBootstrapRequest(Long idTrabajador, @NotBlank @Size(max = 60) String nombreUsuario,
                                   @NotBlank @Size(min = 8, max = 200) String password) { }
