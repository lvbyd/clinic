package com.clinic.module.pharmacy.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.pharmacy.entity.MedicineBatch;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MedicineBatchMapper extends BaseMapper<MedicineBatch> {

    @Update("UPDATE medicine_batch SET quantity = quantity - #{quantity} "
            + "WHERE id = #{id} AND quantity >= #{quantity}")
    int deduct(@Param("id") Long id, @Param("quantity") Integer quantity);

    @Update("UPDATE medicine_batch SET quantity = quantity + #{quantity} WHERE id = #{id}")
    int restore(@Param("id") Long id, @Param("quantity") Integer quantity);
}
