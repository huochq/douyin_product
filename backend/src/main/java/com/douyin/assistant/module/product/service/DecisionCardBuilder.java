package com.douyin.assistant.module.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

public class DecisionCardBuilder {

    private static final ObjectMapper OM = new ObjectMapper();

    public static String recommendLevel(int totalScore, int marketHeat, int audienceMatch) {
        return recommendLevel(totalScore, marketHeat, audienceMatch, "green");
    }

    public static String recommendLevel(int totalScore, int marketHeat, int audienceMatch, String riskLevel) {
        if ("red".equals(riskLevel)) return "D";
        if (totalScore >= 80 && marketHeat >= 70 && audienceMatch >= 60) return "A";
        if (totalScore >= 65) return "B";
        if (totalScore >= 45) return "C";
        return "D";
    }

    public static String portfolioRole(int commissionAmountP, int conversionRateP,
                                        int contentFitScore, int priceP, String brandName) {
        if (commissionAmountP >= 80 && conversionRateP >= 50) return "利润款";
        if (priceP <= 30 && conversionRateP >= 70) return "引流款";
        if (contentFitScore >= 75) return "测试款";
        if (priceP >= 80 && brandName != null && !brandName.isEmpty()) return "品牌款";
        return "测试款";
    }

    public static String timingSignal(String trendSignal, int competitivePosition) {
        if ("accelerating".equals(trendSignal) && competitivePosition >= 50) return "window_open";
        if ("accelerating".equals(trendSignal) && competitivePosition < 50) return "window_closing";
        if ("sustained".equals(trendSignal)) return "stable";
        if ("peaking".equals(trendSignal) || "declining".equals(trendSignal)) return "late";
        return "stable";
    }

    public static String buildActionBrief(String timingNote, String contentStrategy,
                                           String contentAngle, String targetAudience,
                                           String competitiveNote, String riskNote,
                                           String testSuggestion) {
        Map<String, String> brief = new LinkedHashMap<>();
        brief.put("timingNote", timingNote);
        brief.put("contentStrategy", contentStrategy);
        brief.put("contentAngle", contentAngle);
        brief.put("targetAudience", targetAudience);
        brief.put("competitiveNote", competitiveNote);
        brief.put("riskNote", riskNote);
        brief.put("testSuggestion", testSuggestion);
        try {
            return OM.writeValueAsString(brief);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }

    public static String buildTimingNote(String trendSignal, int competitivePosition) {
        return switch (timingSignal(trendSignal, competitivePosition)) {
            case "window_open" -> "品类热度加速上升中，竞争尚不饱和，建议7天内上架";
            case "window_closing" -> "品类在升温但竞争涌入快，建议3天内快速测试";
            case "stable" -> "品类热度稳定，按计划推进即可";
            case "late" -> "品类热度已过峰值，谨慎评估后再决定";
            default -> "数据不足，持续观察";
        };
    }

    public static String buildRiskNote(String riskLevel, Double shopScore, Double returnRate) {
        StringBuilder sb = new StringBuilder();
        if ("red".equals(riskLevel)) sb.append("高风险商品");
        else if ("yellow".equals(riskLevel)) sb.append("存在一定风险");
        else sb.append("风险较低");

        if (shopScore != null && shopScore < 4.5) {
            sb.append("，店铺评分").append(String.format("%.1f", shopScore)).append("偏低");
        }
        if (returnRate != null && returnRate > 10) {
            sb.append("，退货率").append(returnRate.intValue()).append("%偏高");
        }
        return sb.toString();
    }

    public static String buildCompetitiveNote(int promoterPercentile) {
        if (promoterPercentile < 30) return "推广人数少，竞争窗口宽裕";
        if (promoterPercentile < 60) return "竞争适中，有一定差异化空间";
        if (promoterPercentile < 80) return "推广人数较多，需要找到差异化角度";
        return "竞争激烈，需谨慎评估差异化空间";
    }

    public static String buildTestSuggestion(String recommendLevel) {
        return switch (recommendLevel) {
            case "A" -> "可直接上架主推，首周目标100单，关注退货率";
            case "B" -> "首周测试50单，关注退货率和转化率，达标后放量";
            case "C" -> "小量测试20-30单，验证受众反馈后再决策";
            default -> "暂不建议投入资源";
        };
    }
}
