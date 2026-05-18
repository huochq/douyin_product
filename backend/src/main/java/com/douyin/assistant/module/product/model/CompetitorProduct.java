package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("competitor_product")
public class CompetitorProduct {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long competitorId;
    private String sourceId;
    private String title;
    private BigDecimal price;
    private BigDecimal commissionRate;
    private String coverUrl;
    private LocalDateTime firstSeenAt;
    private LocalDateTime lastSeenAt;
}
