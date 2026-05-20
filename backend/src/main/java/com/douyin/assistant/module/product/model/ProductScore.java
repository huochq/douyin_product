package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product_score")
public class ProductScore {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Long categoryId;
    private BigDecimal totalScore;
    private String scoreDetail;
    private String productType;
    private String trendSignal;
    private String riskLevel;
    private String riskDetail;
    private String actionLabel;
    private Integer recommendIndex;
    private String matchLabel;
    private String recommendLevel;
    private String portfolioRole;
    private String timingSignal;
    private String actionBrief;
    private LocalDateTime calculatedAt;
}
