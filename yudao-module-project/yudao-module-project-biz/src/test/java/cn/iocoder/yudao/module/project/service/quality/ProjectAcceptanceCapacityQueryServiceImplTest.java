package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceInboundCapacityDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAcceptanceCapacityQueryServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROJECT_ID = 10L;

    @InjectMocks
    private ProjectAcceptanceCapacityQueryServiceImpl queryService;

    @Mock
    private ProjectBaseService projectBaseService;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectProductInboundItemMapper productInboundItemMapper;

    @Test
    void testGetAcceptanceCapacityUsesInitialBatchAggregate() {
        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("100", "partial"));
        when(acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(PROJECT_ID)))
                .thenReturn(decimal("40"));

        ProjectAcceptanceCapacityDTO result = queryService.getAcceptanceCapacity(PROJECT_ID);

        assertEquals(PROJECT_ID, result.getProjectId());
        assertEquals(decimal("100"), result.getProductQty());
        assertEquals(decimal("40"), result.getAcceptedQty());
        assertEquals(decimal("60"), result.getRemainingQty());
        assertEquals("partial", result.getAcceptanceStatus());
    }

    @Test
    void testGetAcceptanceCapacityDefaultsMissingAggregateToZero() {
        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("100", "pending"));
        when(acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(PROJECT_ID))).thenReturn(null);

        ProjectAcceptanceCapacityDTO result = queryService.getAcceptanceCapacity(PROJECT_ID);

        assertEquals(BigDecimal.ZERO, result.getAcceptedQty());
        assertEquals(decimal("100"), result.getRemainingQty());
    }

    @Test
    void testGetAcceptanceCapacityFailsForInvalidOrOverflowingPersistedFacts() {
        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("0", "pending"));

        assertServiceException(() -> queryService.getAcceptanceCapacity(PROJECT_ID),
                PROJECT_PRODUCT_QUANTITY_INVALID);
        verify(acceptanceRecordMapper, never()).sumEffectiveInitialBatchQtyByProjectId(eq(PROJECT_ID));

        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("100", "partial"));
        when(acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(eq(PROJECT_ID)))
                .thenReturn(decimal("100.0001"));

        assertServiceException(() -> queryService.getAcceptanceCapacity(PROJECT_ID),
                ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);
    }

    @Test
    void testGetInboundCapacityListSubtractsOnlyConfirmedInboundQuantity() {
        ProjectAcceptanceRecordDO first = acceptance(101L, "YS-001", "qualified", "40");
        ProjectAcceptanceRecordDO second = acceptance(102L, "YS-002", "mixed", "10");
        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("100", "partial"));
        when(acceptanceRecordMapper.selectInboundEligibleListByProjectId(eq(PROJECT_ID)))
                .thenReturn(Arrays.asList(first, second));
        when(productInboundItemMapper.sumConfirmedQtyByAcceptanceRecordId(eq(101L))).thenReturn(decimal("15"));
        when(productInboundItemMapper.sumConfirmedQtyByAcceptanceRecordId(eq(102L))).thenReturn(decimal("10"));

        List<ProjectAcceptanceInboundCapacityDTO> result = queryService.getInboundCapacityList(PROJECT_ID);

        assertEquals(2, result.size());
        assertEquals(101L, result.get(0).getAcceptanceRecordId());
        assertEquals(decimal("15"), result.get(0).getInboundQty());
        assertEquals(decimal("25"), result.get(0).getAvailableQty());
        assertEquals(BigDecimal.ZERO, result.get(1).getAvailableQty());
    }

    @Test
    void testGetInboundCapacityListFailsWhenConfirmedQuantityExceedsQualifiedFact() {
        ProjectAcceptanceRecordDO acceptance = acceptance(101L, "YS-001", "qualified", "40");
        when(projectBaseService.validateProject(eq(PROJECT_ID))).thenReturn(project("100", "partial"));
        when(acceptanceRecordMapper.selectInboundEligibleListByProjectId(eq(PROJECT_ID)))
                .thenReturn(Collections.singletonList(acceptance));
        when(productInboundItemMapper.sumConfirmedQtyByAcceptanceRecordId(eq(101L))).thenReturn(decimal("40.0001"));

        assertServiceException(() -> queryService.getInboundCapacityList(PROJECT_ID),
                PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
    }

    private ProjectBaseDO project(String productQty, String acceptanceStatus) {
        return ProjectBaseDO.builder().id(PROJECT_ID).productQty(decimal(productQty))
                .acceptanceStatus(acceptanceStatus).build();
    }

    private ProjectAcceptanceRecordDO acceptance(Long id, String acceptanceNo, String result,
            String qualifiedQty) {
        return ProjectAcceptanceRecordDO.builder()
                .id(id)
                .acceptanceNo(acceptanceNo)
                .projectId(PROJECT_ID)
                .acceptanceType("initial")
                .acceptanceDate(LocalDate.of(2026, 7, 14))
                .status(result)
                .result(result)
                .qualifiedQty(decimal(qualifiedQty))
                .build();
    }

    private BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

}
