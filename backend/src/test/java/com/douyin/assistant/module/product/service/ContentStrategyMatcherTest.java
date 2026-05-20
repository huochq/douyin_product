package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ContentStrategyRule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContentStrategyMatcherTest {

    private final List<ContentStrategyRule> rules = List.of(
            makeRule("[\"矫正\",\"护腰\",\"坐垫\"]", "测评对比", "办公室场景实测", "久坐办公女性", 90, 80, 10),
            makeRule("[\"美容\",\"护肤\",\"祛痘\"]", "种草+教程", "28天实测记录", "护肤需求女性", 85, 70, 10),
            makeRule("[\"体重秤\",\"充电器\"]", "开箱测评", "精准度测试", "年轻用户", 60, 90, 5)
    );

    @Test
    void calc_matchingRule_returnsHighScore() {
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "体态矫正坐垫久坐神器", rules);
        assertEquals("测评对比", r.getContentType());
        assertEquals("办公室场景实测", r.getContentAngle());
        assertEquals("久坐办公女性", r.getTargetAudience());
        assertTrue(r.getScore() >= 70);
    }

    @Test
    void calc_noMatch_returnsDefault() {
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "手机壳透明保护套", rules);
        assertEquals("开箱展示", r.getContentType());
        assertTrue(r.getScore() < 50);
    }

    @Test
    void calc_higherPriorityRule_wins() {
        ContentStrategyMatcher.Result r = ContentStrategyMatcher.calc(
                "护腰带体重秤", rules);
        assertEquals("测评对比", r.getContentType());
    }

    private ContentStrategyRule makeRule(String keywords, String type, String angle,
                                         String audience, int visual, int difficulty, int priority) {
        ContentStrategyRule rule = new ContentStrategyRule();
        rule.setCategoryKeywords(keywords);
        rule.setContentType(type);
        rule.setContentAngle(angle);
        rule.setTargetAudience(audience);
        rule.setVisualScore(visual);
        rule.setDifficultyScore(difficulty);
        rule.setPriority(priority);
        return rule;
    }
}
