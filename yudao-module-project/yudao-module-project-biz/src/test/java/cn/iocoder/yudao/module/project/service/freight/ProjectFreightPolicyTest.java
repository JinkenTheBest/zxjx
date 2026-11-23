package cn.iocoder.yudao.module.project.service.freight;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.ProjectFreightCreateReqVO;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class ProjectFreightPolicyTest {
    @Test void exactSumAndPastDateAreAccepted() {
        assertDoesNotThrow(() -> ProjectFreightPolicy.validate(request("40", "60")));
        assertDoesNotThrow(() -> ProjectFreightPolicy.validate(request("0.10", "99.90")));
    }
    @Test void mismatchedTotalIsRejected() {
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(request("40", "50")));
    }
    @Test void missingDateProjectAndDirectionAreRejected() {
        ProjectFreightCreateReqVO req = request("40", "60"); req.setOccurDate(null);
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
        req.setOccurDate(LocalDate.now()); req.setAttachmentUrls(Collections.emptyList());
        assertDoesNotThrow(() -> ProjectFreightPolicy.validate(req));
        req.setAttachmentUrls(null);
        assertDoesNotThrow(() -> ProjectFreightPolicy.validate(req));
        req.setAttachmentUrls(Arrays.asList(" "));
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
        req.setAttachmentUrls(Arrays.asList("/file/freight.pdf")); req.setDirection("OTHER");
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
        req.setDirection("OUTBOUND"); req.getAllocations().get(0).setProjectId(null);
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
    }
    @Test void negativeOverPrecisionDuplicateProjectAndRequestAreRejected() {
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(request("-1", "101")));
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(request("40.001", "59.999")));
        ProjectFreightCreateReqVO req = request("40", "60");
        req.getAllocations().get(1).setProjectId(1L);
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
        req.getAllocations().get(1).setProjectId(2L); req.setRequestId("");
        assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
    }
    @Test void taxRateAllowsEightDecimalPlacesButRejectsNine() {
        ProjectFreightCreateReqVO req = request("40", "60");
        req.getAllocations().get(0).setTaxRate(new BigDecimal("13.12345678"));
        assertDoesNotThrow(() -> ProjectFreightPolicy.validate(req));
        req.getAllocations().get(0).setTaxRate(new BigDecimal("13.123456789"));
        ServiceException failure = assertThrows(ServiceException.class, () -> ProjectFreightPolicy.validate(req));
        assertTrue(failure.getMessage().contains("税率"));
    }
    static ProjectFreightCreateReqVO request(String a, String b) {
        ProjectFreightCreateReqVO req = new ProjectFreightCreateReqVO();
        req.setRequestId("test"); req.setOccurDate(LocalDate.of(2026,9,1)); req.setDirection("INBOUND");
        req.setTotalAmount(new BigDecimal("100")); req.setAttachmentUrls(Arrays.asList("/file/freight.pdf"));
        ProjectFreightCreateReqVO.Allocation first = new ProjectFreightCreateReqVO.Allocation();
        first.setProjectId(1L); first.setAllocatedAmount(new BigDecimal(a));
        ProjectFreightCreateReqVO.Allocation second = new ProjectFreightCreateReqVO.Allocation();
        second.setProjectId(2L); second.setAllocatedAmount(new BigDecimal(b));
        req.setAllocations(Arrays.asList(first, second)); return req;
    }
}

