package com.clinic.module.hospital.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HospitalInfoDTO(
        @NotBlank(message = "请输入医院名称")
        @Size(max = 128, message = "医院名称过长") String hospitalName,
        @Size(max = 128, message = "副标题过长") String subtitle,
        @Size(max = 64, message = "机构类型过长") String levelName,
        @Size(max = 255, message = "地址过长") String address,
        @Size(max = 32, message = "咨询电话过长") String phone,
        @Size(max = 32, message = "值班电话过长") String emergencyPhone,
        @Size(max = 255, message = "服务时间过长") String serviceHours,
        @Size(max = 255, message = "挂号时间过长") String registrationHours,
        @Size(max = 5000, message = "医院简介过长") String introduction,
        @Size(max = 3000, message = "特色服务过长") String features,
        @Size(max = 500, message = "交通指引过长") String transport
) {
}
