package com.clinic.module.clinic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("visit_completion_log")
public class VisitCompletionLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long regId;
    private Long doctorId;
    private Long completedBy;
    private LocalDateTime completedTime;
    private Integer acknowledgedUnreported;
    private Integer acknowledgedUnpaid;
    private String unreportedSnapshot;
    private String unpaidSnapshot;
    private BigDecimal totalUnpaid;
}
