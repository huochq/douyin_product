package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("competitor")
public class Competitor {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String douyinId;
    private String nickname;
    private String avatar;
    private Integer followerCount;
    private String note;
    private Integer isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
