package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("competitor_video")
public class CompetitorVideo {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long competitorId;
    private String videoId;
    private String title;
    private Integer likes;
    private Integer comments;
    private Integer shares;
    private LocalDateTime publishedAt;
    private LocalDateTime createdAt;
}
