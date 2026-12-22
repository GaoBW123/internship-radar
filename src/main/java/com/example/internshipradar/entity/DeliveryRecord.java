package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "delivery_record", autoResultMap = true)
public class DeliveryRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String idempotencyKey;
    private Long userId;
    private Integer ruleId;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<Long> jobIds;

    private String channel;
    private String notifyTarget;
    private String payloadSummary;
    private String status;
    private Integer retryCount;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime nextRetryAt;

    private String errorMsg;
    private LocalDateTime sentAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
