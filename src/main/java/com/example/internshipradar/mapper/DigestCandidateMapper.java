package com.example.internshipradar.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.internshipradar.entity.DigestCandidate;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface DigestCandidateMapper extends BaseMapper<DigestCandidate> {

    @Insert("""
            INSERT IGNORE INTO digest_candidate
                (rule_id, user_id, job_id, matched_at, status)
            VALUES
                (#{ruleId}, #{userId}, #{jobId}, #{matchedAt}, 'PENDING')
            """)
    int insertIgnore(@Param("ruleId") Integer ruleId, @Param("userId") Long userId,
                     @Param("jobId") Long jobId, @Param("matchedAt") LocalDateTime matchedAt);

    @Insert("""
            <script>
            INSERT IGNORE INTO digest_candidate
                (rule_id, user_id, job_id, matched_at, status)
            VALUES
            <foreach collection="candidates" item="item" separator=",">
                (#{item.ruleId}, #{item.userId}, #{item.jobId}, #{item.matchedAt}, 'PENDING')
            </foreach>
            </script>
            """)
    int insertIgnoreBatch(@Param("candidates") List<DigestCandidate> candidates);
}
