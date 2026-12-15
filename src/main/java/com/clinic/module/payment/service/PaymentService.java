package com.clinic.module.payment.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.clinic.common.BizException;
import com.clinic.common.ErrorCode;
import com.clinic.module.payment.entity.PaymentTransaction;
import com.clinic.module.payment.mapper.PaymentTransactionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class PaymentService {
    private final PaymentTransactionMapper mapper;
    public PaymentService(PaymentTransactionMapper mapper) { this.mapper = mapper; }

    @Transactional
    public PaymentTransaction record(Long chargeId, Long patientId, BigDecimal amount, Integer channel,
                                     Long operatorId, String idempotencyKey) {
        PaymentTransaction existing = mapper.selectOne(Wrappers.<PaymentTransaction>lambdaQuery()
                .eq(PaymentTransaction::getIdempotencyKey, idempotencyKey).last("LIMIT 1"));
        if (existing != null) return existing;
        PaymentTransaction txn = new PaymentTransaction();
        txn.setTxnNo("T" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 999));
        txn.setChargeId(chargeId); txn.setPatientId(patientId); txn.setAmount(amount);
        txn.setChannel(channel == null ? 1 : channel); txn.setStatus(1);
        txn.setIdempotencyKey(idempotencyKey); txn.setOperatorId(operatorId);
        txn.setPaidTime(LocalDateTime.now()); mapper.insert(txn); return txn;
    }

    @Transactional
    public void refund(Long chargeId, Long patientId, BigDecimal amount, Long operatorId, String reason) {
        PaymentTransaction original = mapper.selectOne(Wrappers.<PaymentTransaction>lambdaQuery()
                .eq(PaymentTransaction::getChargeId, chargeId).eq(PaymentTransaction::getStatus, 1)
                .eq(PaymentTransaction::getAmount, amount).last("LIMIT 1"));
        PaymentTransaction refund = new PaymentTransaction();
        refund.setTxnNo("RF" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 999));
        refund.setChargeId(chargeId); refund.setPatientId(patientId); refund.setAmount(amount);
        refund.setChannel(original == null ? 1 : original.getChannel()); refund.setStatus(3);
        refund.setRefundOfId(original == null ? null : original.getId());
        refund.setIdempotencyKey("refund:" + chargeId + ":" + refund.getTxnNo());
        refund.setOperatorId(operatorId); refund.setPaidTime(LocalDateTime.now()); refund.setRemark(reason);
        mapper.insert(refund);
        if (original != null) {
            original.setStatus(3); mapper.updateById(original);
        }
    }

    public List<PaymentTransaction> byCharge(Long chargeId) {
        return mapper.selectList(Wrappers.<PaymentTransaction>lambdaQuery()
                .eq(PaymentTransaction::getChargeId, chargeId).orderByAsc(PaymentTransaction::getPaidTime));
    }
}
