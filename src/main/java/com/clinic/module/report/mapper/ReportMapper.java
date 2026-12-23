package com.clinic.module.report.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface ReportMapper {

    @Select("""
            SELECT COUNT(*) FROM registration r JOIN schedule s ON s.id=r.schedule_id
            WHERE r.deleted=0 AND s.deleted=0 AND s.work_date=CURDATE()
            """)
    long countTodayRegistrations();

    @Select("SELECT COUNT(*) FROM charge "
            + "WHERE deleted = 0 AND pay_status = 2 AND pay_time >= #{start}")
    long countCharges(@Param("start") LocalDateTime start);

    @Select("SELECT IFNULL(SUM(amount), 0) FROM charge "
            + "WHERE deleted = 0 AND pay_status = 2 AND pay_time >= #{start}")
    BigDecimal sumRevenue(@Param("start") LocalDateTime start);

    @Select("SELECT COUNT(*) FROM prescription WHERE deleted = 0 AND status = 1")
    long countPendingCharge();

    @Select("SELECT COUNT(*) FROM prescription WHERE deleted = 0 AND status = 2")
    long countPendingDispense();

    @Select("SELECT DATE_FORMAT(reg_time, '%m-%d') AS label, COUNT(*) AS value "
            + "FROM registration WHERE deleted = 0 AND reg_time >= #{start} AND visit_status NOT IN (5, 6) "
            + "GROUP BY DATE_FORMAT(reg_time, '%m-%d') ORDER BY MIN(reg_time)")
    List<Map<String, Object>> visitTrend(@Param("start") LocalDateTime start);

    @Select("SELECT d.dept_name AS label, COUNT(*) AS value "
            + "FROM registration r JOIN department d ON d.id = r.dept_id "
            + "WHERE r.deleted = 0 AND r.reg_time >= #{start} AND r.visit_status NOT IN (5, 6) "
            + "GROUP BY d.dept_name ORDER BY value DESC")
    List<Map<String, Object>> deptDistribution(@Param("start") LocalDateTime start);

    @Select("SELECT m.med_name AS label, "
            + "SUM(CASE WHEN l.type = 2 THEN l.quantity WHEN l.type = 3 THEN -l.quantity ELSE 0 END) AS value "
            + "FROM stock_log l JOIN medicine m ON m.id = l.medicine_id "
            + "WHERE l.deleted = 0 AND l.type IN (2, 3) AND l.create_time >= #{start} "
            + "GROUP BY m.med_name HAVING value > 0 ORDER BY value DESC LIMIT #{limit}")
    List<Map<String, Object>> medicineTop(@Param("start") LocalDateTime start,
                                          @Param("limit") int limit);

    @Select("SELECT s.time_slot AS label, COUNT(*) AS value "
            + "FROM registration r JOIN schedule s ON s.id = r.schedule_id "
            + "WHERE r.deleted = 0 AND r.reg_time >= #{start} AND r.visit_status NOT IN (5, 6) "
            + "GROUP BY s.time_slot ORDER BY s.time_slot")
    List<Map<String, Object>> slotHeat(@Param("start") LocalDateTime start);

    @Select("SELECT DATE_FORMAT(pay_time, '%m-%d') AS label, IFNULL(SUM(amount), 0) AS value "
            + "FROM charge WHERE deleted = 0 AND pay_status = 2 AND pay_time >= #{start} "
            + "GROUP BY DATE_FORMAT(pay_time, '%m-%d') ORDER BY MIN(pay_time)")
    List<Map<String, Object>> revenueTrend(@Param("start") LocalDateTime start);
}
