package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostRespVO;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostSummaryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectCompanyCostServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCompanyCostServiceImpl service;
    @Mock
    private ProjectCompanyCostMapper mapper;
    @Mock
    private ProjectOperationLogService operationLogService;
    @Mock
    private AdminUserApi userApi;
    @Mock
    private ProjectCompanyCostSourceAssembler sourceAssembler;

    @Test
    void calculatesNetFromGrossAndIncludesPriceInAudit() {
        ProjectCompanyCostCreateReqVO request = request("113.00000001", "13.00000000");
        when(mapper.insert(any(ProjectCompanyCostDO.class))).thenAnswer(invocation -> {
            invocation.<ProjectCompanyCostDO>getArgument(0).setId(17L);
            return 1;
        });
        when(operationLogService.createOperationLog(any())).thenReturn(100L);

        assertEquals(17L, service.create(request, 7L, 8L));

        ArgumentCaptor<ProjectCompanyCostDO> record = ArgumentCaptor.forClass(ProjectCompanyCostDO.class);
        verify(mapper).insert(record.capture());
        assertEquals(new BigDecimal("113.00000001"), record.getValue().getAmount());
        assertEquals(new BigDecimal("100.00000001"), record.getValue().getNetAmount());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> audit = ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(operationLogService).createOperationLog(audit.capture());
        assertEquals("13.00000000", audit.getValue().getAfterSnapshot().get("taxRate"));
        assertEquals("100.00000001", audit.getValue().getAfterSnapshot().get("netAmount"));
    }

    @Test
    void replayRequiresSameTaxRateWithoutAnotherAudit() {
        ProjectCompanyCostCreateReqVO request = request("113.00", "13");
        ProjectCompanyCostDO stored = new ProjectCompanyCostDO();
        stored.setId(17L);
        stored.setSourceType("MANUAL");
        stored.setOccurDate(request.getOccurDate());
        stored.setCostType(request.getCostType());
        stored.setAmount(request.getAmount());
        stored.setTaxRate(new BigDecimal("13.00000000"));
        when(mapper.insert(any(ProjectCompanyCostDO.class))).thenThrow(new DuplicateKeyException("重复提交"));
        when(mapper.selectRequestCurrent(7L, request.getRequestId())).thenReturn(stored);

        assertEquals(17L, service.create(request, 7L, 8L));
        request.setTaxRate(BigDecimal.ZERO);
        assertThrows(ServiceException.class, () -> service.create(request, 7L, 8L));
        verifyNoInteractions(operationLogService);
    }

    @Test
    void detailsPreferZeroNetAndFallBackToGrossForHistoricalRows() {
        ProjectCompanyCostDO stored = new ProjectCompanyCostDO();
        stored.setOperatorUserId(7L);
        stored.setAmount(new BigDecimal("0.00000001"));
        stored.setNetAmount(new BigDecimal("0.00000000"));
        when(mapper.selectById(17L)).thenReturn(stored);
        when(userApi.getUserMap(any())).thenReturn(Collections.emptyMap());

        ProjectCompanyCostRespVO detail = service.get(17L);
        assertEquals(stored.getAmount(), detail.getAmount());
        assertEquals(stored.getNetAmount(), detail.getEffectiveAmount());
        Map<?, ?> payload = JsonUtils.parseObject(JsonUtils.toJsonString(detail), Map.class);
        assertEquals("0.00000001", payload.get("amount"));
        assertEquals("0.00000000", payload.get("effectiveAmount"));

        stored.setNetAmount(null);
        assertEquals(stored.getAmount(), service.get(17L).getEffectiveAmount());
    }

    @Test
    void roundsOverallSummaryAfterAddingUnroundedCategoryAmounts() {
        when(mapper.selectSummaryByType(any())).thenReturn(Arrays.asList(category("办公费"), category("水电")));

        ProjectCompanyCostSummaryRespVO summary = service.summary(new ProjectCompanyCostPageReqVO());

        assertEquals(new BigDecimal("0.01"), summary.getTotalAmount());
        assertEquals(2L, summary.getTotalCount());
        assertEquals(new BigDecimal("0.00"), summary.getCategories().get(0).getTotalAmount());
        assertEquals(new BigDecimal("0.00"), summary.getCategories().get(1).getTotalAmount());
    }

    private ProjectCompanyCostCreateReqVO request(String amount, String taxRate) {
        ProjectCompanyCostCreateReqVO result = new ProjectCompanyCostCreateReqVO();
        result.setRequestId("manual-cost");
        result.setOccurDate(LocalDate.of(2026, 11, 20));
        result.setCostType("办公费");
        result.setAmount(new BigDecimal(amount));
        result.setTaxRate(new BigDecimal(taxRate));
        return result;
    }

    private Map<String, Object> category(String costType) {
        Map<String, Object> result = new HashMap<>();
        result.put("costType", costType);
        result.put("totalAmount", new BigDecimal("0.00400001"));
        result.put("totalCount", 1L);
        return result;
    }
}
