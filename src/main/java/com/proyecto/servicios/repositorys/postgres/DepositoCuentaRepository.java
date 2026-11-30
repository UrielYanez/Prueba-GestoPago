package com.proyecto.servicios.repositorys.postgres;

import com.proyecto.servicios.entity.postgres.DepositoCuenta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
public interface DepositoCuentaRepository extends JpaRepository<DepositoCuenta, Long>, JpaSpecificationExecutor<DepositoCuenta> {
    @Query("SELECT COALESCE(SUM(d.monto), 0) FROM DepositoCuenta d")
    BigDecimal sumarMontoTotalDepositos();
}
