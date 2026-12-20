package com.clinic.module.record.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.clinic.module.record.dto.MedicalRecordSummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MedicalRecordArchiveMapper {

    @Select("""
            <script>
            SELECT m.id,
                   m.reg_id AS regId,
                   r.reg_no AS regNo,
                   m.patient_id AS patientId,
                   p.name AS patientName,
                   COALESCE(s.work_date, DATE(m.signed_time), DATE(m.create_time)) AS visitDate,
                   m.diagnosis,
                   m.chief_complaint AS chiefComplaint,
                   d.dept_name AS departmentName,
                   e.name AS doctorName,
                   m.status AS recordStatus,
                   r.visit_status AS visitStatus,
                   CASE WHEN EXISTS (
                       SELECT 1 FROM exam_order x
                       WHERE x.reg_id = r.id AND x.deleted = 0 AND x.status = 4
                   ) THEN 1 ELSE 0 END AS hasExamReport,
                   CASE WHEN EXISTS (
                       SELECT 1 FROM prescription x
                       WHERE x.reg_id = r.id AND x.deleted = 0
                   ) THEN 1 ELSE 0 END AS hasPrescription,
                   CASE WHEN EXISTS (
                       SELECT 1 FROM registration f
                       WHERE f.follow_up_of_reg_id = r.id AND f.deleted = 0
                         AND f.visit_status IN (1, 2)
                   ) THEN 1 ELSE 0 END AS followUpScheduled
            FROM medical_record m
            JOIN registration r ON r.id = m.reg_id AND r.deleted = 0
            JOIN patient p ON p.id = m.patient_id AND p.deleted = 0
            LEFT JOIN schedule s ON s.id = r.schedule_id AND s.deleted = 0
            LEFT JOIN department d ON d.id = r.dept_id AND d.deleted = 0
            LEFT JOIN employee e ON e.id = m.doctor_id AND e.deleted = 0
            WHERE m.deleted = 0
              AND m.status = 2
              AND r.visit_status = 4
              AND m.patient_id = #{patientId}
              <if test="year != null">
                AND YEAR(COALESCE(s.work_date, DATE(m.signed_time), DATE(m.create_time))) = #{year}
              </if>
              <if test="keyword != null and keyword != ''">
                AND m.diagnosis LIKE CONCAT('%', #{keyword}, '%')
              </if>
            ORDER BY COALESCE(s.work_date, DATE(m.signed_time), DATE(m.create_time)) DESC, m.id DESC
            </script>
            """)
    IPage<MedicalRecordSummaryVO> selectArchivePage(Page<MedicalRecordSummaryVO> page,
                                                     @Param("patientId") Long patientId,
                                                     @Param("year") Integer year,
                                                     @Param("keyword") String keyword);
}
