package pe.hrg.construmet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record TrabajadorRequest(@NotBlank @Size(max = 40) String codigo, @Size(max = 20) String dni,
                                    @NotBlank @Size(max = 120) String nombres,
                                    @NotBlank @Size(max = 120) String apellidos, @Size(max = 80) String cargo,
                                    @NotBlank @Size(max = 80) String area,
                                    @Size(max = 30) String estadoLaboral,
                                    @Email @Size(max = 180) String correo,
                                    @Size(max = 40) String telefono, LocalDate fechaIngreso) {
    }
