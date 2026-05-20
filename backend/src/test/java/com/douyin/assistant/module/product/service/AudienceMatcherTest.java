package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.CreatorProfile;
import com.douyin.assistant.module.product.model.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class AudienceMatcherTest {

    private CreatorProfile profile;

    @BeforeEach
    void setup() {
        profile = new CreatorProfile();
        profile.setAvgOrderPrice(new BigDecimal("77"));
        profile.setPriceRangeIdealMin(new BigDecimal("30"));
        profile.setPriceRangeIdealMax(new BigDecimal("150"));
        profile.setPriceRangeAcceptableMin(new BigDecimal("20"));
        profile.setPriceRangeAcceptableMax(new BigDecimal("200"));
        profile.setCommissionRangeIdealMin(new BigDecimal("20"));
        profile.setCommissionRangeIdealMax(new BigDecimal("40"));
    }

    @Test
    void calc_idealPrice_idealCommission_matchingCategory_shouldReturnHigh() {
        Product p = makeProduct("体态矫正护腰坐垫", new BigDecimal("89"), new BigDecimal("30"));
        int result = AudienceMatcher.calc(p, profile);
        assertTrue(result >= 70, "Expected >= 70 but got " + result);
    }

    @Test
    void calc_outsidePriceRange_noCategoryMatch_shouldReturnLow() {
        Product p = makeProduct("汽车配件通用型", new BigDecimal("350"), new BigDecimal("5"));
        int result = AudienceMatcher.calc(p, profile);
        assertTrue(result < 40, "Expected < 40 but got " + result);
    }

    @Test
    void priceBandScore_idealRange_shouldReturnMax() {
        int score = AudienceMatcher.priceBandScore(new BigDecimal("89"), profile);
        assertEquals(100, score);
    }

    @Test
    void priceBandScore_outsideAcceptable_shouldReturnZero() {
        int score = AudienceMatcher.priceBandScore(new BigDecimal("500"), profile);
        assertEquals(0, score);
    }

    @Test
    void historyMatchScore_matchingKeyword_shouldReturnHigh() {
        int score = AudienceMatcher.historyMatchScore("矫正护腰带", new BigDecimal("30"), profile);
        assertTrue(score >= 60);
    }

    private Product makeProduct(String title, BigDecimal price, BigDecimal commissionRate) {
        Product p = new Product();
        p.setTitle(title);
        p.setPrice(price);
        p.setCommissionRate(commissionRate);
        p.setThirdCategory("健康");
        return p;
    }
}
