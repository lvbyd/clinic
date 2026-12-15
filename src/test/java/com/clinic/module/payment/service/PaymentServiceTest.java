package com.clinic.module.payment.service;
import com.clinic.module.payment.entity.PaymentTransaction;
import com.clinic.module.payment.mapper.PaymentTransactionMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
class PaymentServiceTest {
    @Test void duplicateIdempotencyKeyReturnsExistingWithoutInsert() {
        PaymentTransactionMapper mapper = mock(PaymentTransactionMapper.class);
        PaymentTransaction existing = new PaymentTransaction(); existing.setId(9L);
        when(mapper.selectOne(any())).thenReturn(existing);
        PaymentTransaction result = new PaymentService(mapper).record(1L,2L,BigDecimal.TEN,1,3L,"same-key");
        assertSame(existing, result); verify(mapper, never()).insert(any(PaymentTransaction.class));
    }
}
