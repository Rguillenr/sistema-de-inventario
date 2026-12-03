package pe.hrg.construmet.persistencia;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Acceso JPA para consultas de producción que necesitan bloqueos y operaciones atómicas.
 */
@Repository
public class ConsultaJpa {
    @PersistenceContext
    private EntityManager entityManager;

    @SuppressWarnings("unchecked")
    private static <T> T convertir(Object valor, Class<T> tipo) {
        if (valor == null) return null;
        if (tipo.isInstance(valor)) return (T) valor;
        if (valor instanceof Number n) {
            if (tipo == Long.class) return (T) Long.valueOf(n.longValue());
            if (tipo == Integer.class) return (T) Integer.valueOf(n.intValue());
            if (tipo == BigDecimal.class)
                return (T) (valor instanceof BigDecimal ? valor : new BigDecimal(n.toString()));
        }
        return tipo.cast(valor);
    }

    public <T> List<T> consultar(String consulta, MapeadorFila<T> mapeador, Object... parametros) {
        var query = entityManager.createNativeQuery(preparar(consulta, parametros.length), Tuple.class);
        vincular(query, parametros);
        List<?> filas = query.getResultList();
        List<T> resultado = new ArrayList<>(filas.size());
        int indice = 0;
        for (Object fila : filas) resultado.add(mapeador.mapear(new FilaJpa((Tuple) fila), indice++));
        return resultado;
    }

    public <T> T consultarUno(String consulta, MapeadorFila<T> mapeador, Object... parametros) {
        return consultar(consulta, mapeador, parametros).stream().findFirst().orElse(null);
    }

    public <T> T escalar(String consulta, Class<T> tipo, Object... parametros) {
        var query = entityManager.createNativeQuery(preparar(consulta, parametros.length));
        vincular(query, parametros);
        List<?> resultados = query.getResultList();
        Object valor = resultados.stream().findFirst().orElse(null);
        return convertir(valor, tipo);
    }

    @Transactional
    public int ejecutar(String consulta, Object... parametros) {
        var query = entityManager.createNativeQuery(preparar(consulta, parametros.length));
        vincular(query, parametros);
        return query.executeUpdate();
    }

    @Transactional
    public long insertar(String consulta, Object... parametros) {
        ejecutar(consulta, parametros);
        Number id = (Number) entityManager.createNativeQuery("SELECT LAST_INSERT_ID()").getSingleResult();
        return id.longValue();
    }

    private void vincular(jakarta.persistence.Query query, Object[] parametros) {
        for (int i = 0; i < parametros.length; i++) query.setParameter(i + 1, parametros[i]);
    }

    private String preparar(String consulta, int cantidad) {
        if (cantidad == 0) return consulta;
        StringBuilder sql = new StringBuilder(consulta.length() + cantidad * 2);
        int indice = 1;
        for (int i = 0; i < consulta.length(); i++) {
            char c = consulta.charAt(i);
            if (c == '?') sql.append('?').append(indice++);
            else sql.append(c);
        }
        if (indice - 1 != cantidad)
            throw new IllegalArgumentException("Cantidad de parámetros JPA no coincide con la consulta.");
        return sql.toString();
    }

    @FunctionalInterface
    public interface MapeadorFila<T> {
        T mapear(FilaJpa fila, int indice);
    }

    public static final class FilaJpa {
        private final Tuple fila;

        FilaJpa(Tuple fila) {
            this.fila = fila;
        }

        private Object obtener(String nombre) {
            for (TupleElement<?> e : fila.getElements())
                if (e.getAlias() != null && e.getAlias().equalsIgnoreCase(nombre)) return fila.get(e);
            throw new IllegalArgumentException("La consulta JPA no devolvió la columna " + nombre + ".");
        }

        private Object obtener(int indice) {
            return fila.get(indice - 1);
        }

        public Long getLong(String nombre) {
            Object v = obtener(nombre);
            return v == null ? 0L : ((Number) v).longValue();
        }

        public Integer getInt(String nombre) {
            Object v = obtener(nombre);
            return v == null ? 0 : ((Number) v).intValue();
        }

        public String getString(String nombre) {
            Object v = obtener(nombre);
            return v == null ? null : v.toString();
        }

        public BigDecimal getBigDecimal(String nombre) {
            return (BigDecimal) obtener(nombre);
        }

        public BigDecimal getBigDecimal(int indice) {
            return (BigDecimal) obtener(indice);
        }

        public boolean getBoolean(String nombre) {
            Object v = obtener(nombre);
            return v instanceof Boolean b ? b : ((Number) v).intValue() != 0;
        }

        public LocalDate getDate(String nombre) {
            Object v = obtener(nombre);
            return v == null ? null : v instanceof LocalDate d ? d : LocalDate.parse(v.toString());
        }

        public <T> T getObject(String nombre, Class<T> tipo) {
            return convertir(obtener(nombre), tipo);
        }
    }
}
