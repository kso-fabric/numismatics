package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.RulerCoinEntity;
import cz.kso.fabric.numismatics.entities.RulerCoinId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RulerCoinRepository extends JpaRepository<RulerCoinEntity, RulerCoinId> {

    List<RulerCoinEntity> findAllById_CoinId(UUID coinId);

    List<RulerCoinEntity> findAllById_RulerId(UUID rulerId);
}
