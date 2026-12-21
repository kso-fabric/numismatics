package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.CoinEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CoinRepository extends JpaRepository<CoinEntity, UUID>, JpaSpecificationExecutor<CoinEntity> {

    Page<CoinEntity> findDistinctByPeriods_Id(UUID periodId, Pageable pageable);

    Page<CoinEntity> findDistinctByRulers_Ruler_Id(UUID rulerId, Pageable pageable);

    boolean existsByPeriods_Id(UUID periodId);

    boolean existsByRulers_Ruler_Id(UUID rulerId);
}
