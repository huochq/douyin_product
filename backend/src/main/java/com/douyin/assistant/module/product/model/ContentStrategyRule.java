package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("content_strategy_rule")
public class ContentStrategyRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String categoryKeywords;
    private String contentType;
    private String contentAngle;
    private String targetAudience;
    private Integer visualScore;
    private Integer difficultyScore;
    private Integer priority;
    private Integer active;
    private LocalDateTime createdAt;
}
