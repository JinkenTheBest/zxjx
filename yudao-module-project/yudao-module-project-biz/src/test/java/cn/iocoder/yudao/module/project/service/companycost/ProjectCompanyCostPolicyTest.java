package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostCreateReqVO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class ProjectCompanyCostPolicyTest {
    @Test void acceptsPastDateCustomTypeZeroAndOptionalText() {
        ProjectCompanyCostCreateReqVO req = valid();
        req.setAmount(BigDecimal.ZERO);
        assertDoesNotThrow(() -> ProjectCompanyCostPolicy.validate(req));
    }
    @Test void rejectsMissingDateTypeOrRequestIdentity() {
        ProjectCompanyCostCreateReqVO req = valid(); req.setOccurDate(null);
        assertThrows(ServiceException.class, () -> ProjectCompanyCostPolicy.validate(req));
        req.setOccurDate(LocalDate.now()); req.setCostType("  ");
        assertThrows(ServiceException.class, () -> ProjectCompanyCostPolicy.validate(req));
        req.setCostType("公司运营"); req.setRequestId(null);
        assertThrows(ServiceException.class, () -> ProjectCompanyCostPolicy.validate(req));
    }
    @Test void rejectsNegativePrecisionAndOverflowWithoutRounding() {
        for (String amount : new String[]{"-0.01", "1.000000001", "10000000000000000.00"}) {
            ProjectCompanyCostCreateReqVO req = valid(); req.setAmount(new BigDecimal(amount));
            assertThrows(ServiceException.class, () -> ProjectCompanyCostPolicy.validate(req));
        }
        ProjectCompanyCostCreateReqVO req = valid(); req.setAmount(null);
        assertThrows(ServiceException.class, () -> ProjectCompanyCostPolicy.validate(req));
    }
    @Test void acceptsMaximumExactAmountAndDoesNotInventTextLimits() {
        ProjectCompanyCostCreateReqVO req = valid(); req.setAmount(new BigDecimal("9999999999999999.99999999"));
        req.setCostType(String.join("", java.util.Collections.nCopies(300, "公司运营")));
        assertDoesNotThrow(() -> ProjectCompanyCostPolicy.validate(req));
    }
    private ProjectCompanyCostCreateReqVO valid() {
        ProjectCompanyCostCreateReqVO req = new ProjectCompanyCostCreateReqVO();
        req.setRequestId("valid"); req.setOccurDate(LocalDate.of(2020,1,1));
        req.setCostType("临时会务"); req.setAmount(new BigDecimal("100.20")); return req;
    }
}
