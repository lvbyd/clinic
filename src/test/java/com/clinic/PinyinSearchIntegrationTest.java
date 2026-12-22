package com.clinic;

import com.clinic.module.basic.service.DepartmentService;
import com.clinic.module.basic.service.EmployeeService;
import com.clinic.module.basic.service.MedicineService;
import com.clinic.module.clinic.service.ClinicService;
import com.clinic.module.pharmacy.service.PharmacyService;
import com.clinic.module.portal.service.PublicPortalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class PinyinSearchIntegrationTest {

    @Autowired MedicineService medicineService;
    @Autowired DepartmentService departmentService;
    @Autowired EmployeeService employeeService;
    @Autowired PharmacyService pharmacyService;
    @Autowired ClinicService clinicService;
    @Autowired PublicPortalService portalService;

    @Test
    void medicineDepartmentDoctorAndStockSearchAcceptPinyinInitials() {
        assertTrue(medicineService.page(1, 200, "blf", null, null).getRecords().stream()
                .anyMatch(row -> row.medName().contains("布洛芬")));
        assertTrue(clinicService.medicines("blf").stream()
                .anyMatch(row -> row.medName().contains("布洛芬")));
        assertTrue(pharmacyService.stockPage(1, 200, "blf", null, null).getRecords().stream()
                .anyMatch(row -> row.medName().contains("布洛芬")));
        assertTrue(departmentService.page(1, 200, "xxg", null).getRecords().stream()
                .anyMatch(row -> "心血管内科".equals(row.deptName())));
        assertTrue(employeeService.page(1, 200, "wjg", 1, null).getRecords().stream()
                .anyMatch(row -> "王建国".equals(row.name())));
    }

    @Test
    void publicPortalExposesSearchInitialsWithoutExtraPrivateFields() {
        assertTrue(portalService.departments().stream()
                .anyMatch(row -> "心血管内科".equals(row.name())
                        && row.searchInitials().contains("xxg")));
        assertTrue(portalService.doctors().stream()
                .anyMatch(row -> "王建国".equals(row.name())
                        && row.searchInitials().contains("wjg")));
    }
}
