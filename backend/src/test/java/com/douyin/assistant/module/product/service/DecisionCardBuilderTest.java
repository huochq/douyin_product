package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DecisionCardBuilderTest {

    @Test
    void recommendLevel_scoreAbove80_marketAbove70_audienceAbove60_returnsA() {
        assertEquals("A", DecisionCardBuilder.recommendLevel(85, 75, 65));
    }

    @Test
    void recommendLevel_scoreAbove80_marketBelow70_returnsB() {
        assertEquals("B", DecisionCardBuilder.recommendLevel(85, 60, 65));
    }

    @Test
    void recommendLevel_scoreAbove65_returnsB() {
        assertEquals("B", DecisionCardBuilder.recommendLevel(70, 50, 50));
    }

    @Test
    void recommendLevel_scoreAbove45_returnsC() {
        assertEquals("C", DecisionCardBuilder.recommendLevel(50, 50, 50));
    }

    @Test
    void recommendLevel_scoreBelow45_returnsD() {
        assertEquals("D", DecisionCardBuilder.recommendLevel(30, 50, 50));
    }

    @Test
    void recommendLevel_riskRed_returnsD() {
        assertEquals("D", DecisionCardBuilder.recommendLevel(85, 75, 65, "red"));
    }

    @Test
    void portfolioRole_highCommission_highConversion_returnsProfit() {
        assertEquals("利润款", DecisionCardBuilder.portfolioRole(85, 60, 70, 50, "测试品牌"));
    }

    @Test
    void portfolioRole_lowPrice_highConversion_returnsTraffic() {
        assertEquals("引流款", DecisionCardBuilder.portfolioRole(30, 75, 50, 20, ""));
    }

    @Test
    void portfolioRole_highContentFit_returnsTest() {
        assertEquals("测试款", DecisionCardBuilder.portfolioRole(50, 40, 78, 60, ""));
    }

    @Test
    void portfolioRole_highPrice_withBrand_returnsBrand() {
        assertEquals("品牌款", DecisionCardBuilder.portfolioRole(85, 30, 60, 85, "兰蔻"));
    }

    @Test
    void timingSignal_accelerating_goodCompetition_returnsWindowOpen() {
        assertEquals("window_open", DecisionCardBuilder.timingSignal("accelerating", 65));
    }

    @Test
    void timingSignal_accelerating_badCompetition_returnsWindowClosing() {
        assertEquals("window_closing", DecisionCardBuilder.timingSignal("accelerating", 35));
    }

    @Test
    void timingSignal_sustained_returnsStable() {
        assertEquals("stable", DecisionCardBuilder.timingSignal("sustained", 60));
    }

    @Test
    void timingSignal_peaking_returnsLate() {
        assertEquals("late", DecisionCardBuilder.timingSignal("peaking", 60));
    }

    @Test
    void buildActionBrief_containsAllFields() {
        String json = DecisionCardBuilder.buildActionBrief(
                "品类热度上升中", "测评对比", "办公室实测",
                "久坐女性", "竞争窗口宽裕", "店铺评分偏低", "首周测50单");
        assertTrue(json.contains("timingNote"));
        assertTrue(json.contains("contentStrategy"));
        assertTrue(json.contains("contentAngle"));
        assertTrue(json.contains("targetAudience"));
        assertTrue(json.contains("competitiveNote"));
        assertTrue(json.contains("riskNote"));
        assertTrue(json.contains("testSuggestion"));
    }
}
