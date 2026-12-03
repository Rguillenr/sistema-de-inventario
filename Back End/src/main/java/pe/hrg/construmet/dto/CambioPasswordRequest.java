package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CambioPasswordRequest(@NotBlank @Size(min = 8, max = 200) String password,
            boolean debeCambiarPassword) {
    }
