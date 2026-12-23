package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.PeriodEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PeriodRepository extends JpaRepository<PeriodEntity, UUID>, JpaSpecificationExecutor<PeriodEntity> {

    Optional<PeriodEntity> findByNameIgnoreCase(String name);

    Optional<PeriodEntity> findByLegacyKey(String legacyKey);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    boolean existsByLegacyKey(String legacyKey);

    boolean existsByLegacyKeyAndIdNot(String legacyKey, UUID id);

    boolean existsByDefaultRuler(UUID rulerId);

    boolean allExistsById(Iterable<UUID> ids);
}
