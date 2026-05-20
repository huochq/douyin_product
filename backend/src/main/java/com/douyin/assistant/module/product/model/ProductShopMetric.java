package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product_shop_metric")
public class ProductShopMetric {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private Integer searchPopularity;
    private Integer searchPopularityIndex;
    private Integer clickIndex;
    private Integer conversionIndex;
    private BigDecimal categoryTrendScore;
    private String categoryTrendDirection;
    private BigDecimal avgCommissionRate;
    private Integer totalCreators;
    private Integer totalVideos;
    private Integer totalLives;
    private String topCreatorsJson;
    private String categoryTrendJson;
    private LocalDateTime snapshotTime;
}
