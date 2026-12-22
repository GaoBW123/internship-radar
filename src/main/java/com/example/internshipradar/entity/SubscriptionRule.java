package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "subscription_rule", autoResultMap = true)
public class SubscriptionRule {

    @TableId(type = IdType.AUTO)
    private Integer id;

    private Long userId;
    private String ruleName;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> companies;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> jobTypes;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> cities;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> includeTags;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> excludeWords;

    private String notifyChannel;
    private String notifyTarget;
    private Integer aggWindowSec;
    private Boolean enabled;
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
