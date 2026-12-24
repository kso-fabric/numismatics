package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.services.imports.ValidatedBackup;
import cz.kso.fabric.numismatics.utils.MapperUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ImportRepository {

    private final JdbcTemplate jdbcTemplate;

    private static UUID remapFile(Map<UUID, UUID> fileIds, UUID sourceId) {
        if (sourceId == null) {
            return null;
        }

        var targetId = fileIds.get(sourceId);
        if (targetId == null) {
            throw new IllegalStateException("Image not staged: " + sourceId);
        }

        return targetId;
    }

    public void lockCollection() {
        jdbcTemplate.execute("""
                                     LOCK TABLE period, ruler, coin,
                                                period_ruler, period_coin, ruler_coin
                                     IN SHARE ROW EXCLUSIVE MODE
                                     """);
    }

    public boolean isEmpty() {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                                                                       SELECT NOT (
                                                                           EXISTS (SELECT 1 FROM period)
                                                                           OR EXISTS (SELECT 1 FROM ruler)
                                                                           OR EXISTS (SELECT 1 FROM coin)
                                                                       )
                                                                       """, Boolean.class));
    }

    // Called exclusively inside the restore transaction, after locking.
    public void restore(ValidatedBackup backup,
                        Map<UUID, UUID> fileIds,
                        Map<UUID, UUID> rulerDirectories,
                        Map<UUID, UUID> coinDirectories) {

        for (var period : backup.periods()) {
            jdbcTemplate.update("""
                                        INSERT INTO period (
                                            id, name, short_name, default_mint, default_metal,
                                            default_ruler, default_nominal, "order", created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?)
                                        """,
                                period.getId(),
                                period.getName(),
                                period.getShortName(),
                                period.getDefaultMint(),
                                period.getDefaultMetal(),
                                period.getDefaultNominal(),
                                period.getOrder(),
                                period.getCreatedAt(),
                                period.getUpdatedAt());
        }

        for (var ruler : backup.rulers()) {
            jdbcTemplate.update("""
                                        INSERT INTO ruler (
                                            id, name, life_span, reign, monetary_reform,
                                            portrait_file_id, storage_directory_id, created_at, updated_at
                                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                                        """,
                                ruler.getId(),
                                ruler.getName(),
                                ruler.getLifeSpan(),
                                ruler.getReign(),
                                ruler.getMonetaryReform(),
                                remapFile(fileIds, MapperUtils.unwrap(ruler.getPortraitFileId())),
                                rulerDirectories.get(ruler.getId()),
                                ruler.getCreatedAt(),
                                ruler.getUpdatedAt());

            for (var periodId : ruler.getPeriodIds()) {
                jdbcTemplate.update("""
                                            INSERT INTO period_ruler (period_id, ruler_id)
                                            VALUES (?, ?)
                                            """, periodId, ruler.getId());
            }
        }

        // Default ruler references an existing period_ruler membership.
        for (var period : backup.periods()) {
            if (period.getDefaultRuler() != null) {
                jdbcTemplate.update("""
                                            UPDATE period
                                            SET default_ruler = ?
                                            WHERE id = ?
                                            """, period.getDefaultRuler(), period.getId());
            }
        }

        for (var coin : backup.coins()) {
            jdbcTemplate.update("""
                                        INSERT INTO coin (
                                            id, denomination, fraction, mint_year, mint,
                                            mint_master, mint_mark, catalog_reference, condition,
                                            defect_description, metal, prescribed_fineness,
                                            weight, average_weight, diameter, average_diameter,
                                            purchase_price, purchase_source, quantity, notes,
                                            photo_file_id, mint_mark_file_id, storage_directory_id,
                                            created_at, updated_at
                                        ) VALUES (
                                            ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                                            ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?
                                        )
                                        """,
                                coin.getId(),
                                coin.getDenomination(),
                                coin.getFraction(),
                                coin.getMintYear(),
                                coin.getMint(),
                                coin.getMintMaster(),
                                coin.getMintMark(),
                                coin.getCatalogReference(),
                                coin.getCondition(),
                                coin.getDefectDescription(),
                                coin.getMetal(),
                                coin.getPrescribedFineness(),
                                coin.getWeight(),
                                coin.getAverageWeight(),
                                coin.getDiameter(),
                                coin.getAverageDiameter(),
                                coin.getPurchasePrice(),
                                coin.getPurchaseSource(),
                                coin.getQuantity(),
                                coin.getNotes(),
                                remapFile(fileIds, MapperUtils.unwrap(coin.getPhotoFileId())),
                                remapFile(fileIds, MapperUtils.unwrap(coin.getMintMarkFileId())),
                                coinDirectories.get(coin.getId()),
                                coin.getCreatedAt(),
                                coin.getUpdatedAt());

            for (var periodId : coin.getPeriodIds()) {
                jdbcTemplate.update("""
                                            INSERT INTO period_coin (coin_id, period_id)
                                            VALUES (?, ?)
                                            """, coin.getId(), periodId);
            }

            for (var rulerId : coin.getRulerIds()) {
                jdbcTemplate.update("""
                                            INSERT INTO ruler_coin (coin_id, ruler_id)
                                            VALUES (?, ?)
                                            """, coin.getId(), rulerId);
            }
        }
    }
}
