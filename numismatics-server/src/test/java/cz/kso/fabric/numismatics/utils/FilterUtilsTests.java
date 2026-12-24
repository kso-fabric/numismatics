package cz.kso.fabric.numismatics.utils;

import cz.kso.fabric.numismatics.api.model.CoinSort;
import cz.kso.fabric.numismatics.api.model.PeriodSort;
import cz.kso.fabric.numismatics.api.model.SortOrder;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import static org.junit.jupiter.api.Assertions.*;

class FilterUtilsTests {

    @Test
    void toCamelCase_EnumName_ConvertsToEntityProperty() {
        assertEquals("mintMaster", FilterUtils.toCamelCase(CoinSort.MINT_MASTER));
        assertEquals("averageDiameter", FilterUtils.toCamelCase(CoinSort.AVERAGE_DIAMETER));
        assertEquals("name", FilterUtils.toCamelCase(PeriodSort.NAME));
    }

    @Test
    void createSort_NullSortAndDirection_UsesDefaultAndStableTieBreaker() {
        var sort = FilterUtils.createSort(null, null, PeriodSort.NAME);
        assertEquals(Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")), sort);
    }

    @Test
    void createSort_Descending_KeepsIdTieBreakerAscending() {
        var sort = FilterUtils.createSort(CoinSort.PURCHASE_PRICE,
                                         SortOrder.DESC, CoinSort.UPDATED_AT);
        assertEquals(Sort.by(Sort.Order.desc("purchasePrice"), Sort.Order.asc("id")), sort);
    }
}
