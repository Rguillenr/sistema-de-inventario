package pe.hrg.construmet.dto;

import pe.hrg.construmet.servicio.AutenticacionServicio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AutenticacionSesionRespuesta(AutenticacionServicio.SesionVista usuario, String csrfToken) { }
