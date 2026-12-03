package pe.hrg.construmet.repositorio;

import pe.hrg.construmet.entidad.TrabajadorEntidad;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TrabajadorJpaRepositorio extends JpaRepository<TrabajadorEntidad, Long> {
    boolean existsByIdAndActivoTrue(Long id);

    boolean existsByCodigo(String codigo);

    boolean existsByDni(String dni);

    boolean existsByCodigoAndIdNot(String codigo, Long id);

    boolean existsByDniAndIdNot(String dni, Long id);

    @Query("select t from TrabajadorEntidad t where (:buscar is null or lower(t.codigo) like lower(concat('%',:buscar,'%')) or lower(t.dni) like lower(concat('%',:buscar,'%')) or lower(t.nombres) like lower(concat('%',:buscar,'%')) or lower(t.apellidos) like lower(concat('%',:buscar,'%')) or lower(t.area) like lower(concat('%',:buscar,'%'))) and (:activo is null or t.activo = :activo) order by t.apellidos,t.nombres")
    List<TrabajadorEntidad> buscar(@Param("buscar") String buscar, @Param("activo") Boolean activo);
}
