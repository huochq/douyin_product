package com.douyin.assistant.module.product.model;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("collect_task")
public class CollectTask {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String spiderName;
    private String status;
    private Integer itemCount;
    private String errorMsg;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
