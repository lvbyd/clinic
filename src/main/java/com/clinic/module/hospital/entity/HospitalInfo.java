package com.clinic.module.hospital.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("hospital_info")
public class HospitalInfo {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String hospitalName;

    private String subtitle;

    private String levelName;

    private String address;

    private String phone;

    private String emergencyPhone;

    private String serviceHours;

    private String registrationHours;

    private String introduction;

    private String features;

    private String transport;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
