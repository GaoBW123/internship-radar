package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("digest_candidate")
public class DigestCandidate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Integer ruleId;
    private Long userId;
    private Long jobId;
    private LocalDateTime matchedAt;
    private String status;
    private Long deliveryId;
}
