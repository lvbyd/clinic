package com.clinic.module.pharmacy.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.clinic.common.Result;
import com.clinic.module.pharmacy.dto.BatchCreateDTO;
import com.clinic.module.pharmacy.dto.BatchVO;
import com.clinic.module.pharmacy.dto.DispenseDetailVO;
import com.clinic.module.pharmacy.dto.DispenseQueueVO;
import com.clinic.module.pharmacy.dto.MedicineStockVO;
import com.clinic.module.pharmacy.dto.StockLogVO;
import com.clinic.module.pharmacy.service.PharmacyService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/pharmacy")
public class PharmacyController {

    private final PharmacyService service;

    public PharmacyController(PharmacyService service) {
        this.service = service;
    }

    @GetMapping("/dispense/page")
    @PreAuthorize("hasAuthority('pharmacy:view')")
    public Result<IPage<DispenseQueueVO>> dispensePage(@RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "10") long size,
                                                       @RequestParam(required = false) Integer status,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false)
                                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(service.dispensePage(page, size, status, keyword, date));
    }

    @GetMapping("/dispense/{presId}")
    @PreAuthorize("hasAuthority('pharmacy:view')")
    public Result<DispenseDetailVO> dispenseDetail(@PathVariable Long presId) {
        return Result.ok(service.dispenseDetail(presId));
    }

    @PostMapping("/dispense/{presId}")
    @PreAuthorize("hasAuthority('pharmacy:dispense')")
    public Result<Map<String, Object>> dispense(@PathVariable Long presId,
                                                @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.dispense(presId, user == null ? null : user.getId()));
    }

    @GetMapping("/stock/page")
    @PreAuthorize("hasAuthority('stock:view')")
    public Result<IPage<MedicineStockVO>> stockPage(@RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Boolean warnOnly,
                                                    @RequestParam(required = false) String risk) {
        return Result.ok(service.stockPage(page, size, keyword, warnOnly, risk));
    }

    @GetMapping("/stock/summary")
    @PreAuthorize("hasAuthority('stock:view')")
    public Result<Map<String, Object>> stockSummary() {
        return Result.ok(service.stockSummary());
    }

    @GetMapping("/stock/{medicineId}/batches")
    @PreAuthorize("hasAuthority('stock:view')")
    public Result<List<BatchVO>> batches(@PathVariable Long medicineId) {
        return Result.ok(service.batches(medicineId));
    }

    @PostMapping("/stock/batch")
    @PreAuthorize("hasAuthority('stock:edit')")
    public Result<Long> createBatch(@Valid @RequestBody BatchCreateDTO dto,
                                    @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.createBatch(dto, user == null ? null : user.getId()));
    }

    @GetMapping("/stock/logs")
    @PreAuthorize("hasAuthority('stock:view')")
    public Result<IPage<StockLogVO>> logs(@RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestParam(required = false) Long medicineId) {
        return Result.ok(service.logs(page, size, medicineId));
    }

    @GetMapping("/dispense/trace")
    @PreAuthorize("hasAuthority('dispense:trace')")
    public Result<List<Map<String, Object>>> trace(@RequestParam String batchNo) {
        return Result.ok(service.traceByBatch(batchNo));
    }
}
