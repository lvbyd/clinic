package com.clinic.module.registration.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("registration")
public class Registration {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String regNo;

    private Long patientId;

    private Long doctorId;

    private Long deptId;

    private Long scheduleId;

    private BigDecimal regFee;

    private Integer source;

    private Integer visitStatus;

    private Long followUpOfRegId;

    private String followUpReason;

    private LocalDateTime completedTime;

    private LocalDateTime validUntil;

    private LocalDateTime paymentDeadline;

    private Integer rescheduleCount;

    private Long completedBy;

    private Integer activeFlag;

    private LocalDateTime regTime;

    private LocalDateTime cancelTime;

    private String cancelReason;

    private Long operatorId;

    private LocalDateTime checkinTime;

    private Integer queueNo;

    private Integer callStatus;

    private LocalDateTime callTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    private String createBy;

    @TableLogic
    private Integer deleted;
}
