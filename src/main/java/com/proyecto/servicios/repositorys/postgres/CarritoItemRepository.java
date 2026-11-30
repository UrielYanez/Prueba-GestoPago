package com.proyecto.servicios.repositorys.postgres;

import com.proyecto.servicios.entity.postgres.CarritoItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CarritoItemRepository extends JpaRepository<CarritoItem, Long> {

    List<CarritoItem> findByUsuarioIdOrderByFechaCreacionAscIdAsc(Long usuarioId);

    Optional<CarritoItem> findByUsuarioIdAndIdProducto(Long usuarioId, String idProducto);

    void deleteByUsuarioIdAndIdProductoIn(Long usuarioId, Collection<String> idProductos);

    void deleteByUsuarioId(Long usuarioId);
}
