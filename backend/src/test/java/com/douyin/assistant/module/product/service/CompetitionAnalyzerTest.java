package com.douyin.assistant.module.product.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompetitionAnalyzerTest {

    @Test
    void calc_lowCompetition_shouldReturnHigh() {
        int result = CompetitionAnalyzer.calc(20, 100, 80, 80);
        assertTrue(result >= 75);
    }

    @Test
    void calc_highCompetition_shouldReturnLow() {
        int result = CompetitionAnalyzer.calc(90, 10, 20, 30);
        assertTrue(result < 30);
    }

    @Test
    void competitionTrendScore_mappingCorrect() {
        assertEquals(100, CompetitionAnalyzer.competitionTrendScore("declining"));
        assertEquals(60, CompetitionAnalyzer.competitionTrendScore("stable"));
        assertEquals(30, CompetitionAnalyzer.competitionTrendScore("increasing"));
        assertEquals(10, CompetitionAnalyzer.competitionTrendScore("surging"));
        assertEquals(60, CompetitionAnalyzer.competitionTrendScore(null));
    }

    @Test
    void diffSpaceScore_levelsCorrect() {
        assertEquals(80, CompetitionAnalyzer.diffSpaceScore(20));
        assertEquals(50, CompetitionAnalyzer.diffSpaceScore(65));
        assertEquals(20, CompetitionAnalyzer.diffSpaceScore(90));
    }

    @Test
    void priceAdvantageScore_levelsCorrect() {
        assertEquals(80, CompetitionAnalyzer.priceAdvantageScore(70));
        assertEquals(50, CompetitionAnalyzer.priceAdvantageScore(100));
        assertEquals(30, CompetitionAnalyzer.priceAdvantageScore(150));
    }
}
