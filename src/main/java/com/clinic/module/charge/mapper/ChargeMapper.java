package com.clinic.module.charge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.clinic.module.charge.entity.Charge;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface ChargeMapper extends BaseMapper<Charge> {

    @Select("SELECT IFNULL(SUM(amount), 0) FROM charge "
            + "WHERE deleted = 0 AND pay_status = 2 AND pay_time >= #{start}")
    BigDecimal sumPaidSince(@Param("start") LocalDateTime start);

    @Select("SELECT IFNULL(SUM(amount), 0) FROM charge "
            + "WHERE deleted = 0 AND pay_status = 3 AND refund_time >= #{start}")
    BigDecimal sumRefundedSince(@Param("start") LocalDateTime start);
}
