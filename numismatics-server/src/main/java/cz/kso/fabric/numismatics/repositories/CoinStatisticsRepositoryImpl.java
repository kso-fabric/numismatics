package cz.kso.fabric.numismatics.repositories;

import cz.kso.fabric.numismatics.entities.CoinEntity;
import cz.kso.fabric.numismatics.entities.RulerEntity;
import cz.kso.fabric.numismatics.repositories.enums.CoinGroupBy;
import cz.kso.fabric.numismatics.repositories.projections.CoinGroupStatisticsPage;
import cz.kso.fabric.numismatics.repositories.projections.CoinGroupStatisticsResult;
import cz.kso.fabric.numismatics.repositories.projections.CollectionSummaryResult;
import cz.kso.fabric.numismatics.repositories.projections.RulerStatisticsResult;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
public class CoinStatisticsRepositoryImpl implements CoinStatisticsRepository {

    private final EntityManager entityManager;

    @Override
    public CoinGroupStatisticsPage getGroupedStatistics(Specification<CoinEntity> specification,
                                                        Pageable pageable,
                                                        CoinGroupBy groupBy) {

        var cb = entityManager.getCriteriaBuilder();

        // Count query

        var countQuery = cb.createTupleQuery();
        var countRoot = countQuery.from(CoinEntity.class);

        var countGroup = countRoot.get(groupBy.getProperty());

        countQuery.select(cb.tuple(
                cb.countDistinct(countGroup).alias("groups"),
                cb.count(countRoot).alias("records"),
                cb.count(countGroup).alias("nonNullRecords"),
                cb.coalesce(
                        cb.sum(countRoot.get("quantity")),
                        0L
                ).alias("totalCoinCount")
        ));

        countQuery.where(
                specification.toPredicate(countRoot, countQuery, cb)
        );

        var counts = entityManager.createQuery(countQuery)
                .getSingleResult();

        var total = counts.get("groups", Long.class);
        var records = counts.get("records", Long.class);
        var nonNullRecords = counts.get("nonNullRecords", Long.class);
        var totalCoinCount = counts.get("totalCoinCount", Long.class);

        // Include the null group if present

        if (records > nonNullRecords) {
            total++;
        }

        // Skip aggregation if the requested page is empty

        if (pageable.getOffset() >= total) {
            return new CoinGroupStatisticsPage(
                    new PageImpl<>(List.of(), pageable, total),
                    totalCoinCount
            );
        }

        // Grouped statistics query

        var query = cb.createQuery(CoinGroupStatisticsResult.class);
        var root = query.from(CoinEntity.class);

        var group = root.<String>get(groupBy.getProperty());
        var recordCount = cb.count(root);
        var coinCount = cb.sum(root.<Long>get("quantity"));
        var pricedRecordCount = cb.count(root.get("purchasePrice"));
        var totalPurchasePrice = cb.coalesce(
                cb.sum(root.get("purchasePrice")),
                BigDecimal.ZERO
        );

        query.select(cb.construct(
                CoinGroupStatisticsResult.class,
                group,
                recordCount,
                coinCount,
                pricedRecordCount,
                totalPurchasePrice
        ));

        query.where(
                specification.toPredicate(root, query, cb)
        );

        query.groupBy(group);

        query.orderBy(
                cb.desc(coinCount),
                cb.asc(group)
        );

        var items = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return new CoinGroupStatisticsPage(new PageImpl<>(items, pageable, total),
                                           totalCoinCount);
    }

    @Override
    public Page<RulerStatisticsResult> getRulerStatistics(Specification<CoinEntity> specification,
                                                          Pageable pageable) {
        var cb = entityManager.getCriteriaBuilder();

        // Count query

        var countQuery = cb.createQuery(Long.class);
        var countRoot = countQuery.from(CoinEntity.class);
        var countRuler = countRoot.<CoinEntity, RulerEntity>join("rulers");

        countQuery.select(
                cb.countDistinct(countRuler.get("id"))
        );

        countQuery.where(
                specification.toPredicate(countRoot, countQuery, cb)
        );

        var total = entityManager.createQuery(countQuery)
                .getSingleResult();

        if (pageable.getOffset() >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }

        // Grouped statistics query

        var query = cb.createQuery(RulerStatisticsResult.class);
        var root = query.from(CoinEntity.class);
        var ruler = root.<CoinEntity, RulerEntity>join("rulers");

        var rulerId = ruler.<UUID>get("id");
        var rulerName = ruler.<String>get("name");

        var recordCount = cb.count(root);
        var coinCount = cb.sum(root.<Long>get("quantity"));
        var pricedRecordCount = cb.count(root.get("purchasePrice"));
        var totalPurchasePrice = cb.coalesce(
                cb.sum(root.get("purchasePrice")),
                BigDecimal.ZERO
        );

        query.select(cb.construct(
                RulerStatisticsResult.class,
                rulerId,
                rulerName,
                recordCount,
                coinCount,
                pricedRecordCount,
                totalPurchasePrice
        ));

        query.where(
                specification.toPredicate(root, query, cb)
        );

        query.groupBy(rulerId, rulerName);

        query.orderBy(
                cb.desc(coinCount),
                cb.asc(rulerName),
                cb.asc(rulerId)
        );

        var items = entityManager.createQuery(query)
                .setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize())
                .getResultList();

        return new PageImpl<>(items, pageable, total);
    }

    @Override
    public CollectionSummaryResult getSummaryStatistics(Specification<CoinEntity> specification) {
        var cb = entityManager.getCriteriaBuilder();

        // Coin summary

        var coinQuery = cb.createTupleQuery();
        var coinRoot = coinQuery.from(CoinEntity.class);

        coinQuery.select(cb.tuple(
                cb.count(coinRoot).alias("recordCount"),

                cb.coalesce(
                        cb.sum(coinRoot.get("quantity")),
                        0L
                ).alias("coinCount"),

                cb.count(coinRoot.get("purchasePrice"))
                        .alias("pricedRecordCount"),

                cb.countDistinct(coinRoot.get("mint"))
                        .alias("mintCount"),

                cb.count(coinRoot.get("photoFileId"))
                        .alias("coinPhotoCount"),

                cb.count(coinRoot.get("mintMarkFileId"))
                        .alias("mintMarkPhotoCount"),

                cb.coalesce(
                        cb.sum(coinRoot.get("purchasePrice")),
                        BigDecimal.ZERO
                ).alias("totalPurchasePrice")
        ));

        coinQuery.where(
                specification.toPredicate(coinRoot, coinQuery, cb)
        );

        var coins = entityManager.createQuery(coinQuery)
                .getSingleResult();

        // Ruler summary

        var rulerQuery = cb.createTupleQuery();
        var rulerRoot = rulerQuery.from(CoinEntity.class);
        var ruler = rulerRoot.<CoinEntity, RulerEntity>join("rulers");

        var rulerId = ruler.<UUID>get("id");

        var rulerWithPortrait = cb.<UUID>selectCase()
                .when(
                        cb.isNotNull(ruler.get("portraitFileId")),
                        rulerId
                )
                .otherwise(cb.nullLiteral(UUID.class));

        rulerQuery.select(cb.tuple(
                cb.countDistinct(rulerId)
                        .alias("rulerCount"),

                cb.countDistinct(rulerWithPortrait)
                        .alias("rulerPortraitCount")
        ));

        rulerQuery.where(
                specification.toPredicate(rulerRoot, rulerQuery, cb)
        );

        var rulers = entityManager.createQuery(rulerQuery)
                .getSingleResult();

        return new CollectionSummaryResult(coins.get("recordCount", Long.class),
                                           coins.get("coinCount", Long.class),
                                           coins.get("pricedRecordCount", Long.class),
                                           rulers.get("rulerCount", Long.class),
                                           coins.get("mintCount", Long.class),
                                           coins.get("coinPhotoCount", Long.class),
                                           rulers.get("rulerPortraitCount", Long.class),
                                           coins.get("mintMarkPhotoCount", Long.class),
                                           coins.get("totalPurchasePrice", BigDecimal.class)
        );
    }
}
