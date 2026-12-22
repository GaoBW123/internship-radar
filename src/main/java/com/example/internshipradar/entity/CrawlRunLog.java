package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("crawl_run_log")
public class CrawlRunLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String companyCode;
    private String triggerType;
    private String status;
    private Integer fetchedCount = 0;
    private Integer insertedCount = 0;
    private Integer updatedCount = 0;
    private Integer offlinedCount = 0;
    private Integer durationMs = 0;
    private String errorCode = "";
    private String errorMsg = "";
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
}
