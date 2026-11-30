package com.proyecto.servicios.repositorys.postgres;

import com.proyecto.servicios.entity.postgres.RolEnum;
import com.proyecto.servicios.entity.postgres.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long>, JpaSpecificationExecutor<Usuario> {
    Optional<Usuario> findByCorreo(String correo);
    Optional<Usuario> findByCorreoIgnoreCase(String correo);
    long countByRol(RolEnum rol);
    long countByRolAndActivoTrue(RolEnum rol);
    long countByActivoTrue();

    @Query("SELECT COUNT(u) FROM Usuario u WHERE u.bloqueadoHasta IS NOT NULL AND u.bloqueadoHasta > :ahora")
    long countBloqueados(@Param("ahora") LocalDateTime ahora);

    @Query("SELECT COUNT(u) FROM Usuario u WHERE u.sessionIdActivo IS NOT NULL AND (u.fechaExpiracionSesion IS NULL OR u.fechaExpiracionSesion > :ahora)")
    long countSesionesActivas(@Param("ahora") LocalDateTime ahora);
}
