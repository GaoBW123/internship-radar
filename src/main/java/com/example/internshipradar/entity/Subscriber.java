package com.example.internshipradar.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("subscriber")
public class Subscriber {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String email;
    private String token;
    private String status;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime tokenExpiresAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime confirmedAt;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime unsubscribedAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
