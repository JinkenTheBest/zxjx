package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class ProjectReworkCostContractTest {
    @Test void responseSerializesLargeAmountAsExactTextForCorrection() throws Exception {
        ProjectReworkRespVO response = new ProjectReworkRespVO();
        response.setCostAmount(new java.math.BigDecimal("9999999999999999.99"));
        response.setTaxRate(new java.math.BigDecimal("0.00000001"));
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.JsonNode serialized = mapper.readTree(mapper.writeValueAsString(response));
        com.fasterxml.jackson.databind.JsonNode amount = serialized.get("costAmount");
        assertTrue(amount.isTextual());
        assertEquals("9999999999999999.99", amount.textValue());
        assertEquals("0.00000001", serialized.get("taxRate").textValue());
    }
    @Test void feeDateIsAnIndependentDateInRequestStorageAndResponse() {
        for (Class<?> type : new Class<?>[]{ProjectReworkFinishReqVO.class, ProjectReworkRecordDO.class,
                ProjectReworkRespVO.class}) {
            assertDoesNotThrow(() -> assertEquals(LocalDate.class, type.getDeclaredField("feeDate").getType()));
        }
    }
}
