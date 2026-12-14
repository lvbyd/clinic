package com.clinic.module.basic.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.basic.entity.Medicine;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MedicineMapper extends BaseMapper<Medicine> {

    @Update("UPDATE medicine SET stock_total = stock_total - #{quantity} "
            + "WHERE id = #{id} AND stock_total >= #{quantity}")
    int deductStock(@Param("id") Long id, @Param("quantity") Integer quantity);

    @Update("UPDATE medicine SET stock_total = stock_total + #{quantity} WHERE id = #{id}")
    int addStock(@Param("id") Long id, @Param("quantity") Integer quantity);
}
