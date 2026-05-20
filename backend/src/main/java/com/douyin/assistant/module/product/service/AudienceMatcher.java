package com.douyin.assistant.module.product.service;

import com.douyin.assistant.module.product.model.CreatorProfile;
import com.douyin.assistant.module.product.model.Product;

import java.math.BigDecimal;
import java.util.Set;

public class AudienceMatcher {

    private static final double W_AUDIENCE = 0.30;
    private static final double W_PAIN = 0.25;
    private static final double W_PRICE = 0.25;
    private static final double W_HISTORY = 0.20;

    private static final Set<String> PROVEN_CATEGORIES = Set.of(
            "体态矫正", "矫姿带", "护腰", "坐垫", "健康", "美妆", "护肤",
            "充电器", "体重秤", "足贴", "银饰", "沐浴", "祛痘", "减脂",
            "内衣", "面部美容", "脱毛", "美瞳"
    );

    private static final Set<String> FEMALE_GEN_Z_KEYWORDS = Set.of(
            "美容", "护肤", "美妆", "脱毛", "美瞳", "内衣", "银饰",
            "祛痘", "美肤", "面部", "矫正", "坐垫", "按摩", "体重"
    );

    public static int calc(Product product, CreatorProfile profile) {
        String text = combineText(product);
        double commissionRate = product.getCommissionRate() != null
                ? product.getCommissionRate().doubleValue() : 0;

        int audienceScore = audienceScore(text);
        int painScore = painPointScore(text);
        int priceScore = priceBandScore(product.getPrice(), profile);
        int historyScore = historyMatchScore(text, BigDecimal.valueOf(commissionRate), profile);

        double raw = audienceScore * W_AUDIENCE + painScore * W_PAIN
                + priceScore * W_PRICE + historyScore * W_HISTORY;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    static int audienceScore(String text) {
        int matches = 0;
        for (String kw : FEMALE_GEN_Z_KEYWORDS) {
            if (text.contains(kw)) matches++;
        }
        if (matches >= 3) return 100;
        if (matches >= 2) return 80;
        if (matches >= 1) return 60;
        return 20;
    }

    static int painPointScore(String text) {
        String[] painKeywords = {"矫正", "护腰", "祛痘", "减脂", "瘦身", "修复", "矫正器", "矫姿带"};
        for (String kw : painKeywords) {
            if (text.contains(kw)) return 90;
        }
        String[] mildPainKeywords = {"护肤", "美容", "按摩", "脱毛", "美白", "补水"};
        for (String kw : mildPainKeywords) {
            if (text.contains(kw)) return 65;
        }
        return 30;
    }

    static int priceBandScore(BigDecimal price, CreatorProfile profile) {
        if (price == null) return 30;
        double p = price.doubleValue();
        double idealMin = profile.getPriceRangeIdealMin().doubleValue();
        double idealMax = profile.getPriceRangeIdealMax().doubleValue();
        double acceptMin = profile.getPriceRangeAcceptableMin().doubleValue();
        double acceptMax = profile.getPriceRangeAcceptableMax().doubleValue();

        if (p >= idealMin && p <= idealMax) return 100;
        if (p >= acceptMin && p <= acceptMax) return 70;
        if (p < acceptMin) return 30;
        return 0;
    }

    static int historyMatchScore(String text, BigDecimal commissionRate, CreatorProfile profile) {
        int score = 0;
        for (String cat : PROVEN_CATEGORIES) {
            if (text.contains(cat)) {
                score += 60;
                break;
            }
        }
        if (commissionRate != null) {
            double rate = commissionRate.doubleValue();
            double idealMin = profile.getCommissionRangeIdealMin().doubleValue();
            double idealMax = profile.getCommissionRangeIdealMax().doubleValue();
            if (rate >= idealMin && rate <= idealMax) score += 40;
            else if (rate >= idealMin * 0.75) score += 20;
        }
        return Math.min(100, score);
    }

    private static String combineText(Product p) {
        String title = p.getTitle() != null ? p.getTitle() : "";
        String cat = p.getThirdCategory() != null ? p.getThirdCategory() :
                p.getSecondCategory() != null ? p.getSecondCategory() :
                        p.getFirstCategory() != null ? p.getFirstCategory() : "";
        return title + cat;
    }
}
