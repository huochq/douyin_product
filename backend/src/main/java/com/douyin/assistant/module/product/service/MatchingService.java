package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.Product;
import com.douyin.assistant.module.product.model.ProductScore;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;

/**
 * P2: 达人-商品匹配推荐算法
 *
 * 基于小猴哈哈账号画像（Z世代女性87%、客单价¥77、偏好服装39%）
 * 和历史爆款特征（护腰坐垫、优背、体重秤、慕苏美容仪等）
 * 计算每个商品的推荐指数 0-100
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchingService {

    // 账号画像常量（来自 memory/user-account-analysis.md）
    private static final double AUDIENCE_Z_GEN_FEMALE_RATIO = 0.87;
    private static final double AVG_ORDER_PRICE = 77.0;
    private static final double CLOTHING_PREFERENCE = 0.39;

    // 历史爆款品类特征（来自 memory/product-sales-data.md）
    private static final Set<String> PROVEN_CATEGORIES = Set.of(
            "体态矫正", "矫姿带", "护腰", "坐垫", "健康", "美妆", "护肤",
            "充电器", "体重秤", "足贴", "银饰", "沐浴", "祛痘", "减脂",
            "内衣", "面部美容", "脱毛", "美瞳"
    );

    // 高佣金率品类关键词
    private static final Set<String> HIGH_COMMISSION_KEYWORDS = Set.of(
            "矫姿", "护腰", "矫正", "按摩", "美容仪", "脱毛仪", "美瞳",
            "银饰", "项链", "祛痘", "美肤"
    );

    // 测评对比适配品类（功能性+可视化效果）
    private static final Set<String> REVIEW_FRIENDLY_KEYWORDS = Set.of(
            "矫正", "护腰", "坐垫", "按摩", "美容", "脱毛", "护肤",
            "祛痘", "美瞳", "足贴", "颈枕", "矫正器", "矫姿带"
    );

    // 搜索热度品类（契合抖音搜索流量）
    private static final Set<String> SEARCH_FRIENDLY_KEYWORDS = Set.of(
            "矫正", "护腰", "坐垫", "美容仪", "脱毛", "祛痘", "美瞳",
            "体重秤", "充电器", "洗发水"
    );

    /**
     * 计算商品的推荐指数
     *
     * @param product 商品
     * @param score   评分（含P1的趋势/风险/行动标签）
     * @return 推荐结果
     */
    public MatchResult calculate(Product product, ProductScore score) {
        double audienceMatch = calcAudienceMatch(product);
        double historyMatch = calcHistoryMatch(product);
        double contentFit = calcContentFit(product);
        double algorithmFit = calcAlgorithmFit(product);
        double commissionBonus = calcCommissionBonus(product);
        double riskPenalty = calcRiskPenalty(score);

        // 加权求和
        double raw = audienceMatch * 0.25
                + historyMatch * 0.20
                + contentFit * 0.25
                + algorithmFit * 0.15
                + commissionBonus * 0.15;

        int recommendIndex = Math.max(0, Math.min(100, (int) Math.round(raw * (1 - riskPenalty))));

        MatchResult result = new MatchResult();
        result.setProductId(product.getId());
        result.setRecommendIndex(recommendIndex);
        result.setAudienceMatch((int) Math.round(audienceMatch * 100));
        result.setHistoryMatch((int) Math.round(historyMatch * 100));
        result.setContentFit((int) Math.round(contentFit * 100));
        result.setAlgorithmFit((int) Math.round(algorithmFit * 100));
        result.setCommissionBonus((int) Math.round(commissionBonus * 100));
        result.setMatchLabel(computeMatchLabel(recommendIndex, score != null ? score.getActionLabel() : null));
        return result;
    }

    /**
     * 人群匹配：商品成交人群 vs 账号标签（Z世代女性）
     * 匹配因素：价格带、品类偏好、目标人群重合度
     */
    private double calcAudienceMatch(Product p) {
        double score = 0.3; // 基础分

        // 价格带匹配（账号客单价¥77，最佳范围¥30-150）
        if (p.getPrice() != null) {
            double price = p.getPrice().doubleValue();
            if (price >= 30 && price <= 150) score += 0.3;
            else if (price >= 20 && price <= 200) score += 0.15;
            else if (price > 200) score -= 0.1;
        }

        // 品类与Z世代女性偏好匹配
        String title = p.getTitle() != null ? p.getTitle() : "";
        String category = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() :
                        p.getFirstCategory() != null ? p.getFirstCategory() : "";

        String combined = title + category;
        String[] femaleKeywords = {"美容", "护肤", "美妆", "脱毛", "美瞳", "内衣", "银饰",
                "祛痘", "美肤", "面部", "矫正", "坐垫", "按摩", "体重"};
        for (String kw : femaleKeywords) {
            if (combined.contains(kw)) {
                score += 0.2;
                break;
            }
        }

        // 品类与算法标签匹配
        String[] zGenKeywords = {"脱毛", "美瞳", "面部美容", "内衣", "祛痘", "护肤"};
        for (String kw : zGenKeywords) {
            if (combined.contains(kw)) {
                score += 0.2;
                break;
            }
        }

        return Math.min(1.0, score);
    }

    /**
     * 历史爆单相似度：新品类特征 vs 历史爆款品类特征
     */
    private double calcHistoryMatch(Product p) {
        double score = 0.2;
        String title = p.getTitle() != null ? p.getTitle() : "";
        String category = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() : "";

        String combined = title + category;
        for (String cat : PROVEN_CATEGORIES) {
            if (combined.contains(cat)) {
                score += 0.4;
                break;
            }
        }

        // 佣金率与历史爆款范围匹配（历史最高赚钱品类佣金率20-40%）
        if (p.getCommissionRate() != null) {
            double rate = p.getCommissionRate().doubleValue();
            if (rate >= 20 && rate <= 40) score += 0.3;
            else if (rate >= 15) score += 0.15;
            else if (rate < 5) score -= 0.1;
        }

        return Math.min(1.0, Math.max(0, score));
    }

    /**
     * 内容可行性：是否适合测评对比（功能性、可视化、对比性强）
     */
    private double calcContentFit(Product p) {
        double score = 0.2;
        String title = p.getTitle() != null ? p.getTitle() : "";

        for (String kw : REVIEW_FRIENDLY_KEYWORDS) {
            if (title.contains(kw)) {
                score += 0.4;
                break;
            }
        }

        // 功能性产品（有效果可展示）
        String[] functionalKeywords = {"矫正", "护腰", "按摩", "美容", "脱毛",
                "祛痘", "减脂", "美白", "补水", "修复"};
        for (String kw : functionalKeywords) {
            if (title.contains(kw)) {
                score += 0.2;
                break;
            }
        }

        // 可视化效果（前后对比）
        String[] visualKeywords = {"矫正", "美白", "祛痘", "脱毛", "瘦身", "美肤"};
        for (String kw : visualKeywords) {
            if (title.contains(kw)) {
                score += 0.2;
                break;
            }
        }

        return Math.min(1.0, score);
    }

    /**
     * 算法适配度：是否适合新算法（收藏价值、搜索关键词、适合60-90秒）
     */
    private double calcAlgorithmFit(Product p) {
        double score = 0.2;
        String title = p.getTitle() != null ? p.getTitle() : "";

        // 搜索价值
        for (String kw : SEARCH_FRIENDLY_KEYWORDS) {
            if (title.contains(kw)) {
                score += 0.3;
                break;
            }
        }

        // 收藏价值（测评/对比类内容，用户会收藏参考）
        for (String kw : REVIEW_FRIENDLY_KEYWORDS) {
            if (title.contains(kw)) {
                score += 0.3;
                break;
            }
        }

        // 中长视频适配（复杂产品适合60-90秒深度测评）
        if (p.getPrice() != null && p.getPrice().doubleValue() > 50) {
            score += 0.2;
        }

        return Math.min(1.0, score);
    }

    /**
     * 佣金加成：高佣金率商品优先
     */
    private double calcCommissionBonus(Product p) {
        if (p.getCommissionRate() == null) return 0.3;
        double rate = p.getCommissionRate().doubleValue();
        if (rate >= 30) return 1.0;
        if (rate >= 20) return 0.8;
        if (rate >= 15) return 0.6;
        if (rate >= 10) return 0.5;
        if (rate >= 5) return 0.3;
        return 0.2;
    }

    /**
     * 风险惩罚：基于P1的风险等级
     */
    private double calcRiskPenalty(ProductScore score) {
        if (score == null) return 0;
        return switch (score.getRiskLevel()) {
            case "red" -> 0.6;
            case "yellow" -> 0.2;
            default -> 0;
        };
    }

    /**
     * 生成匹配标签
     */
    private String computeMatchLabel(int index, String actionLabel) {
        if ("别碰".equals(actionLabel)) return "不推荐";
        if (index >= 80) return "强烈推荐";
        if (index >= 60) return "推荐测试";
        if (index >= 40) return "可以关注";
        return "低匹配";
    }

    @Data
    public static class MatchResult {
        private Long productId;
        private int recommendIndex;
        private int audienceMatch;
        private int historyMatch;
        private int contentFit;
        private int algorithmFit;
        private int commissionBonus;
        private String matchLabel;
    }
}
