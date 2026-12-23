package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.RulerEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface RulerRepository extends JpaRepository<RulerEntity, UUID>, JpaSpecificationExecutor<RulerEntity> {

    Optional<RulerEntity> findByNameIgnoreCase(String name);

    Page<RulerEntity> findDistinctByPeriods_Id(UUID periodId, Pageable pageable);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    boolean existsByPeriods_Id(UUID periodId);

    boolean existsByIdAndPeriods_Id(UUID id, UUID periodId);

    boolean existsAllById(Iterable<UUID> ids);
}
