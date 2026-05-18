package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("product")
public class Product {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long categoryId;
    private String sourceId;
    private String title;
    private BigDecimal price;
    private BigDecimal commissionRate;
    private String coverUrl;
    private BigDecimal shopScore;
    private BigDecimal productRating;
    private BigDecimal returnRate;
    private String source;
    private String shopName;
    private String shopId;
    private String brandName;
    private String firstCategory;
    private String secondCategory;
    private String thirdCategory;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
