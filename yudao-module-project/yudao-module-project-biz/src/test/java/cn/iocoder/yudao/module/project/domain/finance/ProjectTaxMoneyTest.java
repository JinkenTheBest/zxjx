package cn.iocoder.yudao.module.project.domain.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProjectTaxMoneyTest {

    @Test
    void preservesEightPlacesAndUsesStoredZero() {
        assertEquals(new BigDecimal("247.78761062"), ProjectTaxMoney.net(new BigDecimal("280"), new BigDecimal("13")));
        assertEquals(new BigDecimal("10.87779270"), ProjectTaxMoney.net(new BigDecimal("11"), new BigDecimal("1.12345678")));
        assertEquals(BigDecimal.ZERO, ProjectTaxMoney.effective(new BigDecimal("0.01"), BigDecimal.ZERO));
        assertNull(ProjectTaxMoney.net(new BigDecimal("113"), BigDecimal.ZERO));
    }

    @Test
    void positiveSavedRateIsLockedAcrossDifferentDecimalRepresentations() {
        BigDecimal saved = new BigDecimal("13.00000000");
        assertEquals(saved, ProjectTaxMoney.resolveRate(saved, null, "费用申请"));
        assertEquals(saved, ProjectTaxMoney.resolveRate(saved, new BigDecimal("13"), "费用申请"));
        assertThrows(ServiceException.class, () -> ProjectTaxMoney.resolveRate(saved, BigDecimal.ZERO, "费用申请"));
        assertThrows(ServiceException.class, () -> ProjectTaxMoney.rate(new BigDecimal("13.000000001"), "费用申请"));
        assertEquals(BigDecimal.ZERO, ProjectTaxMoney.rate(null, "费用申请"));
    }
}
