package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("creator_profile")
public class CreatorProfile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private BigDecimal audienceFemaleRatio;
    private BigDecimal avgOrderPrice;
    private BigDecimal clothingPreference;
    private BigDecimal priceRangeIdealMin;
    private BigDecimal priceRangeIdealMax;
    private BigDecimal priceRangeAcceptableMin;
    private BigDecimal priceRangeAcceptableMax;
    private BigDecimal commissionRangeIdealMin;
    private BigDecimal commissionRangeIdealMax;
    private Integer active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
