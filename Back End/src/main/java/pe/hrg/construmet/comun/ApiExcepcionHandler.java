package pe.hrg.construmet.comun;
import pe.hrg.construmet.comun.ConflictoNegocioException;
import pe.hrg.construmet.comun.RecursoNoEncontradoException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pe.hrg.construmet.dto.ApiErrorResponse;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class ApiExcepcionHandler {

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ApiErrorResponse> noEncontrado(
            RecursoNoEncontradoException excepcion, HttpServletRequest solicitud) {
        return respuesta(HttpStatus.NOT_FOUND, excepcion.getMessage(), solicitud);
    }

    @ExceptionHandler(ConflictoNegocioException.class)
    public ResponseEntity<ApiErrorResponse> conflicto(
            ConflictoNegocioException excepcion, HttpServletRequest solicitud) {
        return respuesta(HttpStatus.CONFLICT, excepcion.getMessage(), solicitud);
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ObjectOptimisticLockingFailureException.class})
    public ResponseEntity<ApiErrorResponse> conflictoPersistencia(
            RuntimeException excepcion, HttpServletRequest solicitud) {
        return respuesta(HttpStatus.CONFLICT,
                "El registro cambió o incumple una restricción de la base de datos.", solicitud);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> solicitudInvalida(
            MethodArgumentNotValidException excepcion, HttpServletRequest solicitud) {
        String mensaje = excepcion.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return respuesta(HttpStatus.BAD_REQUEST, mensaje, solicitud);
    }

    @ExceptionHandler({ConstraintViolationException.class, IllegalArgumentException.class})
    public ResponseEntity<ApiErrorResponse> parametrosInvalidos(
            RuntimeException excepcion, HttpServletRequest solicitud) {
        return respuesta(HttpStatus.BAD_REQUEST, excepcion.getMessage(), solicitud);
    }

    private ResponseEntity<ApiErrorResponse> respuesta(
            HttpStatus estado, String mensaje, HttpServletRequest solicitud) {
        ApiErrorResponse cuerpo = new ApiErrorResponse(Instant.now(), estado.value(), estado.getReasonPhrase(),
                mensaje, solicitud.getRequestURI());
        return ResponseEntity.status(estado).body(cuerpo);
    }
}
