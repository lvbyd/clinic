package com.clinic.module.payment.controller;
import com.clinic.common.Result;
import com.clinic.module.payment.entity.PaymentTransaction;
import com.clinic.module.payment.service.PaymentService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/payment")
public class PaymentController {
    private final PaymentService service; public PaymentController(PaymentService service){this.service=service;}
    @GetMapping("/charge/{chargeId}") @PreAuthorize("hasAuthority('payment:view')")
    public Result<List<PaymentTransaction>> byCharge(@PathVariable Long chargeId){return Result.ok(service.byCharge(chargeId));}
}
