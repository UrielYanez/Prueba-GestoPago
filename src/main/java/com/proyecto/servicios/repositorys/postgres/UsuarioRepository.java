package com.proyecto.servicios.repositorys.postgres;

import com.proyecto.servicios.entity.postgres.RolEnum;
import com.proyecto.servicios.entity.postgres.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long>, JpaSpecificationExecutor<Usuario> {
    Optional<Usuario> findByCorreo(String correo);
    Optional<Usuario> findByCorreoIgnoreCase(String correo);
    long countByRol(RolEnum rol);
    long countByRolAndActivoTrue(RolEnum rol);
}
