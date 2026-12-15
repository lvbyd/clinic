package com.clinic.module.charge.entity;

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
@TableName("charge")
public class Charge {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String chargeNo;

    private Long patientId;

    private Long regId;

    private Long presId;
    private Long examOrderId;

    private BigDecimal amount;

    private BigDecimal regFee;

    private BigDecimal presAmount;
    private BigDecimal examAmount;

    private Integer payType;

    private Integer channel;

    private Integer payStatus;

    private Long cashierId;

    private LocalDateTime payTime;

    private LocalDateTime refundTime;

    private String refundReason;

    private Long refundBy;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    private String createBy;

    @TableLogic
    private Integer deleted;
}
