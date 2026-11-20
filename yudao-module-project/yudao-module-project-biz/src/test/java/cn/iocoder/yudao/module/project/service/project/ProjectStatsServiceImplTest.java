package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectStatsServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectStatsServiceImpl projectStatsService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Mock
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;

    @org.junit.jupiter.api.BeforeEach void successfulProjectWrite() {
        org.mockito.Mockito.lenient().when(projectBaseMapper.updateById(
                org.mockito.ArgumentMatchers.any(ProjectBaseDO.class))).thenReturn(1);
    }

    @Test
    void testRecalculateAll_usesProjectAmountWithoutRecalculatingHistoricalReceipts() {
        Long projectId = 10L;
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId))).thenReturn(ProjectBaseDO.builder()
                .id(projectId).contractAmount(new BigDecimal("100.00")).receivedAmount(new BigDecimal("15.00")).build());
        when(projectCostLedgerMapper.sumAmountByProjectId(eq(projectId))).thenReturn(new BigDecimal("40.00"));

        projectStatsService.recalculateAll(projectId);

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        ProjectBaseDO updateObj = projectCaptor.getValue();
        assertEquals(projectId, updateObj.getId());
        assertBigDecimal("40.00", updateObj.getTotalCostAmount());
        assertNull(updateObj.getReceivedAmount());
        assertBigDecimal("60.00", updateObj.getProfitAmount());
        assertBigDecimal("0.6000", updateObj.getProfitRate());
        verifyNoInteractions(projectReceiptRecordMapper);
    }

    @Test
    void testRecalculateProjectCost_updatesCostAndProfit() {
        Long projectId = 10L;
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId))).thenReturn(ProjectBaseDO.builder()
                .id(projectId).contractAmount(new BigDecimal("110.00")).receivedAmount(new BigDecimal("20.00")).build());
        when(projectCostLedgerMapper.sumAmountByProjectId(eq(projectId))).thenReturn(new BigDecimal("88.20"));
        when(projectBaseMapper.updateById(org.mockito.ArgumentMatchers.any(ProjectBaseDO.class))).thenReturn(1);

        projectStatsService.recalculateProjectCost(projectId);

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        assertBigDecimal("88.20", projectCaptor.getValue().getTotalCostAmount());
        assertBigDecimal("21.80", projectCaptor.getValue().getProfitAmount());
        assertBigDecimal("0.1982", projectCaptor.getValue().getProfitRate());
    }

    @Test
    void testRecalculateProjectProfit_zeroProjectAmountStoresZeroRate() {
        Long projectId = 10L;
        when(projectBaseMapper.selectByIdForUpdate(eq(projectId))).thenReturn(ProjectBaseDO.builder()
                .id(projectId).contractAmount(BigDecimal.ZERO).receivedAmount(new BigDecimal("30.00"))
                .totalCostAmount(new BigDecimal("20.00")).build());

        projectStatsService.recalculateProjectProfit(projectId);

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        assertBigDecimal("-20.00", projectCaptor.getValue().getProfitAmount());
        assertBigDecimal("0.0000", projectCaptor.getValue().getProfitRate());
    }

    @Test
    void projectProfitReadDoesNotShowRateWhenProjectAmountIsZero() {
        ProjectBaseDO project = ProjectBaseDO.builder().contractAmount(BigDecimal.ZERO)
                .receivedAmount(new BigDecimal("30.00")).totalCostAmount(new BigDecimal("20.00")).build();

        ProjectProfitCalculator.refresh(project);

        assertBigDecimal("-20.00", project.getProfitAmount());
        assertNull(project.getProfitRate());
    }

    @Test
    void testRecalculateAll_projectNotExists() {
        Long projectId = 10L;

        assertServiceException(() -> projectStatsService.recalculateAll(projectId), PROJECT_NOT_EXISTS);
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
