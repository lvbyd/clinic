package com.clinic.module.exam.controller;

import com.clinic.common.Result;
import com.clinic.module.exam.dto.*;
import com.clinic.module.exam.entity.ExamItem;
import com.clinic.module.exam.mapper.ExamItemMapper;
import com.clinic.module.exam.service.ExamService;
import com.clinic.security.LoginUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/exam")
public class ExamController {
    private final ExamService service; private final ExamItemMapper itemMapper;
    public ExamController(ExamService service, ExamItemMapper itemMapper) { this.service=service; this.itemMapper=itemMapper; }
    @GetMapping("/items") @PreAuthorize("hasAnyAuthority('exam:view','exam:order')")
    public Result<List<ExamItem>> items() { return Result.ok(itemMapper.selectList(com.baomidou.mybatisplus.core.toolkit.Wrappers.<ExamItem>lambdaQuery().eq(ExamItem::getStatus,1).orderByAsc(ExamItem::getSortNo))); }
    @PostMapping("/order") @PreAuthorize("hasAuthority('clinic:prescribe')")
    public Result<ExamOrderVO> create(@Valid @RequestBody CreateExamOrderDTO dto, @AuthenticationPrincipal LoginUser user) { return Result.ok(service.create(dto,user)); }
    @PostMapping("/order/{id}/pay") @PreAuthorize("hasAuthority('charge:add')")
    public Result<Void> pay(@PathVariable Long id,@RequestParam(required=false) Integer payType,@RequestParam(required=false) String idempotencyKey,@AuthenticationPrincipal LoginUser user){service.pay(id,payType,idempotencyKey,user);return Result.ok();}
    @GetMapping("/workbench") @PreAuthorize("hasAuthority('exam:execute')")
    public Result<List<ExamOrderVO>> workbench(@RequestParam(required=false) Integer status,
                                                @RequestParam(required=false) Boolean overdue){
        return Result.ok(service.queue(status, overdue));
    }
    @GetMapping("/charge/pending") @PreAuthorize("hasAuthority('charge:view')")
    public Result<List<ExamOrderVO>> pendingForCharge(@RequestParam(required=false) String keyword) {
        return Result.ok(service.pendingForCharge(keyword));
    }
    @PostMapping("/order/{id}/result") @PreAuthorize("hasAuthority('exam:execute')")
    public Result<Void> result(@PathVariable Long id,@RequestBody RecordExamItemDTO dto,@AuthenticationPrincipal LoginUser user){service.record(id,dto,user);return Result.ok();}
    @PostMapping("/order/{id}/result/batch") @PreAuthorize("hasAuthority('exam:execute')")
    public Result<Void> resultBatch(@PathVariable Long id, @Valid @RequestBody RecordExamBatchDTO dto,
                                    @AuthenticationPrincipal LoginUser user) {
        service.recordBatch(id, dto.items(), user);
        return Result.ok();
    }
    @GetMapping("/registration/{regId}") @PreAuthorize("hasAnyAuthority('exam:view','record:view','patient:self')")
    public Result<List<ExamOrderVO>> byReg(@PathVariable Long regId,
                                           @AuthenticationPrincipal LoginUser user) {
        return Result.ok(service.byRegistration(regId, user));
    }
    @GetMapping("/patient/mine") @PreAuthorize("hasAuthority('patient:self')")
    public Result<List<ExamOrderVO>> mine(@AuthenticationPrincipal LoginUser user){return Result.ok(service.myOrders(user));}
}
