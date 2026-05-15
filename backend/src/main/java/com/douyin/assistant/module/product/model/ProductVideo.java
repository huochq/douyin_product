package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("product_video")
public class ProductVideo {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long productId;
    private String videoId;
    private String videoUrl;
    private String authorName;
    private String authorId;
    private String authorDouyinId;
    private String authorDouyinName;
    private Integer likes;
    private Integer comments;
    private Integer shares;
    private LocalDateTime publishedAt;
    private LocalDateTime createdAt;
}
