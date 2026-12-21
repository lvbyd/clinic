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
@TableName("hospital_announcement")
public class HospitalAnnouncement {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String noticeCode;

    private String title;

    private String category;

    private String summary;

    private String content;

    private String cover;

    private Integer isTop;

    private Integer publishStatus;

    private LocalDateTime publishTime;

    private LocalDateTime expireTime;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    private String createBy;

    @TableLogic
    private Integer deleted;
}
