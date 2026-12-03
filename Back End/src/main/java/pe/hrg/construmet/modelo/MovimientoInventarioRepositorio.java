package pe.hrg.construmet.modelo;

import java.util.Optional;
import java.util.List;
import java.time.LocalDateTime;

public interface MovimientoInventarioRepositorio {

    Optional<MovimientoInventario> buscarPorClave(String claveIdempotencia);

    Optional<MovimientoInventario> buscarPorId(Long id);

    Optional<MovimientoInventario> buscarPorIdParaActualizar(Long id);

    List<MovimientoInventario> listarRegistradosPorInventarioAsc(Long idInventario);

    MovimientoInventarioPagina listarPorInventario(Long idInventario, int pagina, int tamanio);

    RegistroInventarioPagina buscarRegistros(Long idTrabajador, Long idInventario, String tipo,
            LocalDateTime desde, LocalDateTime hastaExclusivo, String buscar, int pagina, int tamanio);

    MovimientoInventario guardar(MovimientoInventario movimiento);
}
