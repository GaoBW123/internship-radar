package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName(value = "job_posting", autoResultMap = true)
public class JobPosting {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String companyCode;
    private String externalJobId;
    private String title;
    private String department;
    private String jobType;
    private String category;
    private String cityDisplay;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> cities;

    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<String> techTags;

    private String description;
    private String requirement;
    private String applyUrl;
    private LocalDateTime publishTime;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime sortTime;

    private String contentHash;
    private String status;
    private LocalDateTime firstSeenAt;
    private LocalDateTime lastSeenAt;
    private Integer missCount;
}
