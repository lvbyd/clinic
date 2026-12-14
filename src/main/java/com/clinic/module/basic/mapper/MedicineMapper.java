package com.clinic.module.basic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.basic.entity.Medicine;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MedicineMapper extends BaseMapper<Medicine> {
}
