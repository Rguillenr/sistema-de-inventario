package pe.hrg.construmet.dto;

import java.util.List;
import java.util.function.Function;

public record PaginaRespuesta<T>(
        List<T> elementos,
        int pagina,
        int tamanio,
        long totalElementos,
        int totalPaginas) {

    public static <S, T> PaginaRespuesta<T> desde(
            List<S> elementos, int pagina, int tamanio, long totalElementos, int totalPaginas,
            Function<S, T> convertir) {
        return new PaginaRespuesta<>(elementos.stream().map(convertir).toList(), pagina, tamanio,
                totalElementos, totalPaginas);
    }
}
