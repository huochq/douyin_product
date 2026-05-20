package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.ContentStrategyRule;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class ContentStrategyMatcher {

    private static final ObjectMapper OM = new ObjectMapper();

    private static final double W_TYPE = 0.35;
    private static final double W_VISUAL = 0.30;
    private static final double W_DIFFICULTY = 0.15;
    private static final double W_ANGLE = 0.20;

    public static Result calc(String text, List<ContentStrategyRule> rules) {
        if (text == null) text = "";

        ContentStrategyRule best = null;
        for (ContentStrategyRule rule : rules) {
            List<String> keywords = parseKeywords(rule.getCategoryKeywords());
            for (String kw : keywords) {
                if (text.contains(kw)) {
                    if (best == null || rule.getPriority() > best.getPriority()) {
                        best = rule;
                    }
                    break;
                }
            }
        }

        Result result = new Result();
        if (best != null) {
            result.setContentType(best.getContentType());
            result.setContentAngle(best.getContentAngle());
            result.setTargetAudience(best.getTargetAudience());
            int score = (int) Math.round(
                    80 * W_TYPE + best.getVisualScore() * W_VISUAL
                            + best.getDifficultyScore() * W_DIFFICULTY + 75 * W_ANGLE);
            result.setScore(Math.min(100, score));
        } else {
            result.setContentType("开箱展示");
            result.setContentAngle("常规开箱展示产品特点");
            result.setTargetAudience("通用受众");
            int score = (int) Math.round(
                    30 * W_TYPE + 30 * W_VISUAL + 70 * W_DIFFICULTY + 20 * W_ANGLE);
            result.setScore(Math.max(0, score));
        }
        return result;
    }

    private static List<String> parseKeywords(String json) {
        try {
            return OM.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            log.warn("Failed to parse keywords: {}", json);
            return List.of();
        }
    }

    @Data
    public static class Result {
        private int score;
        private String contentType;
        private String contentAngle;
        private String targetAudience;
    }
}
