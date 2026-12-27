package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.RulerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RulerRepository extends JpaRepository<RulerEntity, UUID>, JpaSpecificationExecutor<RulerEntity> {

}
