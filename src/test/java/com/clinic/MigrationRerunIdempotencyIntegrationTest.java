package com.clinic;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class MigrationRerunIdempotencyIntegrationTest {

    private static final List<String> MIGRATIONS = List.of(
            "m29_doctor_accounts.sql",
            "m30_admin_user_provisioning.sql",
            "m30_schedule_allday.sql",
            "m31_account_unique_keys.sql",
            "m32_medicine_seed_expansion.sql",
            "m33_role_permission_self_heal.sql",
            "m34_fee_integrity_and_demo_expansion.sql",
            "m35_prescription_exam_integrity.sql",
            "m36_patient_portal_consistency.sql",
            "m37_hospital_demo_identity.sql");

    @Autowired JdbcTemplate jdbc;

    @Test
    void rerunningM29ThroughM37TwiceLeavesAllTablesUnchanged() {
        applyAll();
        Map<String, String> afterFirst = snapshot();
        applyAll();
        Map<String, String> afterSecond = snapshot();
        // m33/m34 are intentionally in-place repair migrations. The first run may
        // repair legacy permission labels or roll the demo batch into the current
        // 30-day window. A second run must be byte-for-byte stable.
        assertEquals(afterFirst, afterSecond, "再次重跑迁移后数据发生了变化");
    }

    @Test
    void m37ReplacesDemoPlaceholdersAndPreservesMaintainedContactDetails() {
        jdbc.update("""
                UPDATE hospital_info SET hospital_name='社区卫生服务中心', subtitle='居民身边的健康守门人',
                    address='地址请以医院最新公告为准', phone='请管理员在后台维护咨询电话',
                    emergency_phone='请管理员在后台维护值班电话' WHERE id=1
                """);
        applyOne("m37_hospital_demo_identity.sql");
        assertEquals("北京协和医院（东单院区）",
                jdbc.queryForObject("SELECT hospital_name FROM hospital_info WHERE id=1", String.class));
        assertEquals("北京市东城区帅府园一号",
                jdbc.queryForObject("SELECT address FROM hospital_info WHERE id=1", String.class));
        assertEquals("010-69151188", jdbc.queryForObject("SELECT phone FROM hospital_info WHERE id=1", String.class));
        jdbc.update("UPDATE hospital_info SET phone='管理员维护的电话' WHERE id=1");
        applyOne("m37_hospital_demo_identity.sql");
        assertEquals("管理员维护的电话", jdbc.queryForObject("SELECT phone FROM hospital_info WHERE id=1", String.class));
    }

    @Test
    void m29KeepsMisboundNonDoctorAccountAndEmployeeBindingUntouched() {
        Long employeeId = jdbc.queryForObject("""
                SELECT e.id FROM employee e JOIN sys_user u ON u.id = e.user_id
                WHERE u.username = 'doctor41'
                """, Long.class);
        Long patientUserId = jdbc.queryForObject(
                "SELECT id FROM sys_user WHERE username = '13900000001'", Long.class);
        jdbc.update("UPDATE employee SET user_id = ? WHERE id = ?", patientUserId, employeeId);

        applyOne("m29_doctor_accounts.sql");

        Map<String, Object> misbound = jdbc.queryForMap(
                "SELECT username, real_name, role_id FROM sys_user WHERE id = ?", patientUserId);
        assertEquals("13900000001", misbound.get("username"));
        assertEquals("陈国强", misbound.get("real_name"));
        assertEquals("patient", jdbc.queryForObject(
                "SELECT role_code FROM sys_role WHERE id = ?", String.class, misbound.get("role_id")));
        assertEquals(patientUserId, jdbc.queryForObject(
                "SELECT user_id FROM employee WHERE id = ?", Long.class, employeeId));
        assertEquals("D041", jdbc.queryForObject(
                "SELECT emp_no FROM employee WHERE id = ?", String.class, employeeId));
    }

    private void applyAll() {
        for (String file : MIGRATIONS) {
            applyOne(file);
        }
    }

    private void applyOne(String file) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            EncodedResource resource = new EncodedResource(
                    new FileSystemResource(Path.of("sql", file)), StandardCharsets.UTF_8);
            ScriptUtils.executeSqlScript(connection, resource);
            return null;
        });
    }

    private Map<String, String> snapshot() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("sys_user", digest("sys_user",
                "id,username,password,real_name,IFNULL(phone,''),role_id,status,must_change_password,"
                        + "IFNULL(create_by,''),IFNULL(DATE_FORMAT(create_time,'%Y%m%d%H%i%s'),''),"
                        + "IFNULL(DATE_FORMAT(update_time,'%Y%m%d%H%i%s'),''),deleted"));
        data.put("employee", digest("employee",
                "id,emp_no,name,emp_type,IFNULL(dept_id,0),IFNULL(phone,''),IFNULL(user_id,0),status,"
                        + "IFNULL(DATE_FORMAT(update_time,'%Y%m%d%H%i%s'),''),deleted"));
        data.put("schedule", digest("schedule",
                "id,doctor_id,dept_id,work_date,time_slot,total_num,remain_num,reg_fee,version,status,"
                        + "IFNULL(DATE_FORMAT(update_time,'%Y%m%d%H%i%s'),''),deleted"));
        data.put("hospital_info", digest("hospital_info",
                "id,hospital_name,IFNULL(subtitle,''),IFNULL(address,''),IFNULL(phone,''),IFNULL(emergency_phone,''),"
                        + "IFNULL(service_hours,''),IFNULL(registration_hours,''),"
                        + "IFNULL(DATE_FORMAT(update_time,'%Y%m%d%H%i%s'),''),deleted"));
        data.put("hospital_announcement", digest("hospital_announcement",
                "id,notice_code,title,category,IFNULL(summary,''),IFNULL(content,''),is_top,publish_status,"
                        + "IFNULL(DATE_FORMAT(update_time,'%Y%m%d%H%i%s'),''),deleted"));
        data.put("operation_audit_log", digest("operation_audit_log",
                "id,module_code,action_code,biz_type,IFNULL(biz_id,0),IFNULL(biz_no,''),"
                        + "IFNULL(summary,''),deleted"));
        data.put("sys_role_permission", digest("sys_role_permission",
                "role_id,permission_id,deleted"));
        data.put("sys_role", digest("sys_role",
                "id,role_code,customized"));
        data.put("sys_permission", digest("sys_permission",
                "id,perm_code,perm_name,perm_type"));
        data.put("medicine", digest("medicine",
                "id,med_code,med_name,IFNULL(generic_name,''),IFNULL(manufacturer,''),"
                        + "IFNULL(prescription_type,0),price,warn_stock,stock_total,status,deleted"));
        data.put("medicine_batch", digest("medicine_batch",
                "id,medicine_id,batch_no,production_date,expire_date,quantity,deleted"));
        data.put("patient", digest("patient",
                "id,IFNULL(name,''),IFNULL(gender,0),IFNULL(id_card,''),IFNULL(phone,''),"
                        + "IFNULL(create_by,''),deleted"));
        data.put("prescription", digest("prescription",
                "id,total_amount,status,deleted"));
        data.put("prescription_item", digest("prescription_item",
                "id,quantity,unit_price,subtotal,deleted"));
        data.put("exam_item", digest("exam_item",
                "id,item_code,unit,IFNULL(result_unit,''),IFNULL(reference_range,''),deleted"));
        data.put("exam_order_item", digest("exam_order_item",
                "id,IFNULL(reference_range,''),IFNULL(result_unit,''),deleted"));
        data.put("registration", digest("registration",
                "id,reg_no,patient_id,doctor_id,schedule_id,reg_fee,visit_status,active_flag,checkin_time,deleted"));
        data.put("medical_record", digest("medical_record",
                "id,reg_id,patient_id,doctor_id,IFNULL(diagnosis,''),status,deleted"));
        data.put("charge", digest("charge",
                "id,charge_no,reg_id,amount,reg_fee,pay_status,pay_time,deleted"));
        data.put("payment_transaction", digest("payment_transaction",
                "id,txn_no,charge_id,amount,status,idempotency_key,paid_time,deleted"));
        data.put("stock_log", digest("stock_log",
                "id,medicine_id,type,quantity,biz_no,create_time,deleted"));
        return data;
    }

    private String digest(String table, String columns) {
        return jdbc.queryForObject(
                "SELECT CONCAT(COUNT(*), ':', COALESCE(SUM(CRC32(CONCAT_WS('#', " + columns + "))), 0)) FROM " + table,
                String.class);
    }
}
