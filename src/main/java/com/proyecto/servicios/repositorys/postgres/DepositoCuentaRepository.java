package com.proyecto.servicios.repositorys.postgres;

import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface DepositoCuentaRepository extends JpaRepository<DepositoCuenta, Long>, JpaSpecificationExecutor<DepositoCuenta> {
}
