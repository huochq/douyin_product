package com.douyin.assistant.module.product.service;

public class ProfitCalculator {

    private static final double W_AMOUNT = 0.30;
    private static final double W_RATE = 0.25;
    private static final double W_CONVERSION = 0.25;
    private static final double W_RISK = 0.20;

    public static int calc(int commissionAmountP, int commissionRateP,
                           Integer conversionRateP, Double returnRate) {
        int conversion = conversionRateP != null ? conversionRateP : 50;
        int riskScore = returnRate != null ? (100 - returnPenalty(returnRate)) : 100;

        double raw = commissionAmountP * W_AMOUNT
                + commissionRateP * W_RATE
                + conversion * W_CONVERSION
                + riskScore * W_RISK;

        return Math.max(0, Math.min(100, (int) Math.round(raw)));
    }

    public static int returnPenalty(double returnRate) {
        if (returnRate <= 5.0) return 0;
        if (returnRate <= 10.0) return 10;
        if (returnRate <= 20.0) return 25;
        return 50;
    }
}
