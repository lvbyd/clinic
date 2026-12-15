package com.clinic.module.record.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("medical_record")
public class MedicalRecord {
    @TableId(type = IdType.AUTO) private Long id;
    private Long regId; private Long patientId; private Long doctorId;
    private String chiefComplaint; private String presentIllness; private String pastHistory;
    private String allergySnapshot; private String physicalExam;
    private BigDecimal temperature; private Integer systolicBp; private Integer diastolicBp;
    private Integer pulse; private Integer respiratoryRate;
    private BigDecimal height; private BigDecimal weight;
    private String diagnosis; private String diagnosisCode; private String advice;
    private Integer status; private LocalDateTime signedTime;
    @TableField(fill = FieldFill.INSERT) private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE) private LocalDateTime updateTime;
    private String createBy;
    @TableLogic private Integer deleted;
}
