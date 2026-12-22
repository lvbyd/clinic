package com.clinic.module.portal.service;

import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.common.PinyinInitials;
import com.clinic.module.hospital.dto.HospitalInfoDTO;
import com.clinic.module.hospital.service.HospitalContentService;
import com.clinic.module.portal.dto.PublicArticleDetailVO;
import com.clinic.module.portal.dto.PublicArticleSummaryVO;
import com.clinic.module.portal.dto.PublicDepartmentVO;
import com.clinic.module.portal.dto.PublicDoctorVO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 公开门户只读查询。这里显式挑选可公开的列，禁止复用带手机号、账号 ID
 * 或患者信息的后台 DTO。
 */
@Service
public class PublicPortalService {
    private final HospitalContentService hospitalContentService;
    private final JdbcTemplate jdbc;

    public PublicPortalService(HospitalContentService hospitalContentService, JdbcTemplate jdbc) {
        this.hospitalContentService = hospitalContentService;
        this.jdbc = jdbc;
    }

    public HospitalInfoDTO hospital() {
        return hospitalContentService.info();
    }

    public List<PublicDepartmentVO> departments() {
        return jdbc.query("""
                SELECT d.id,d.dept_name name,d.location,COUNT(e.id) doctor_count
                FROM department d
                LEFT JOIN employee e ON e.dept_id=d.id AND e.emp_type=1
                  AND e.status=1 AND e.deleted=0
                WHERE d.deleted=0 AND d.status=1 AND d.can_reg=1
                GROUP BY d.id,d.dept_name,d.location,d.sort_no
                ORDER BY d.sort_no,d.id
                """, (rs, rowNum) -> new PublicDepartmentVO(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("location"),
                rs.getInt("doctor_count"),
                "")).stream()
                .map(item -> new PublicDepartmentVO(item.id(), item.name(), item.location(),
                        item.doctorCount(), PinyinInitials.of(item.name())))
                .toList();
    }

    public List<PublicDoctorVO> doctors() {
        return jdbc.query("""
                SELECT e.id,e.emp_no,e.name,e.title,e.dept_id,d.dept_name,e.specialty
                FROM employee e
                JOIN department d ON d.id=e.dept_id AND d.deleted=0
                  AND d.status=1 AND d.can_reg=1
                WHERE e.deleted=0 AND e.status=1 AND e.emp_type=1
                ORDER BY d.sort_no,
                  FIELD(e.title,'主任医师','副主任医师','主治医师','住院医师'),e.id
                """, (rs, rowNum) -> new PublicDoctorVO(
                rs.getLong("id"),
                rs.getString("emp_no"),
                rs.getString("name"),
                rs.getString("title"),
                rs.getLong("dept_id"),
                rs.getString("dept_name"),
                rs.getString("specialty"),
                "")).stream()
                .map(item -> new PublicDoctorVO(item.id(), item.empNo(), item.name(), item.title(),
                        item.deptId(), item.deptName(), item.specialty(),
                        PinyinInitials.of(item.name() + item.deptName())))
                .toList();
    }

    public List<PublicArticleSummaryVO> articles() {
        return articles(null);
    }

    public List<PublicArticleSummaryVO> articles(String category) {
        StringBuilder sql = new StringBuilder("""
                SELECT id,title,summary,category,cover,publish_time,is_top
                FROM hospital_announcement
                WHERE deleted=0 AND publish_status=2
                  AND (expire_time IS NULL OR expire_time>NOW())
                """);
        List<Object> args = new ArrayList<>();
        String trimmed = category == null ? "" : category.trim();
        if (StringUtils.hasText(trimmed) && !"全部".equals(trimmed)) {
            sql.append(" AND category=?");
            args.add(trimmed);
        }
        sql.append(" ORDER BY is_top DESC,publish_time DESC,id DESC");
        return jdbc.query(sql.toString(), (rs, rowNum) -> new PublicArticleSummaryVO(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("category"),
                rs.getString("cover"),
                rs.getObject("publish_time", java.time.LocalDateTime.class),
                rs.getInt("is_top")), args.toArray());
    }

    public PublicArticleDetailVO article(Long id) {
        List<PublicArticleDetailVO> rows = jdbc.query("""
                SELECT id,title,summary,content,category,cover,publish_time
                FROM hospital_announcement
                WHERE id=? AND deleted=0 AND publish_status=2
                  AND (expire_time IS NULL OR expire_time>NOW())
                LIMIT 1
                """, (rs, rowNum) -> new PublicArticleDetailVO(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("content"),
                rs.getString("category"),
                rs.getString("cover"),
                rs.getObject("publish_time", java.time.LocalDateTime.class)), id);
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "文章或公告不存在或已下线");
        }
        return rows.get(0);
    }
}

