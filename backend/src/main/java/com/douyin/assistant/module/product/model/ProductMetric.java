package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product_metric")
public class ProductMetric {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Integer salesCount;
    private BigDecimal salesGrowthRate;
    private BigDecimal conversionRate;
    private Integer competitionScore;
    private Integer promoterCount;
    private LocalDateTime snapshotTime;
}
