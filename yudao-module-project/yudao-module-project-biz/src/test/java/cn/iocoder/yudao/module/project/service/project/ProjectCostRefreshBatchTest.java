package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectCostRefreshBatchTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectStatsServiceImpl service;
    @Mock private ProjectBaseMapper projects;
    @Mock private ProjectCostLedgerMapper costs;

    @Test void sortsAndDeduplicatesProjectsAndUsesReceivedIncome() throws Exception {
        for (long id : new long[]{10, 20}) {
            when(projects.selectByIdForUpdate(id)).thenReturn(ProjectBaseDO.builder().id(id)
                    .status("completed").receivedAmount(new BigDecimal("1000"))
                    .contractAmount(new BigDecimal("9000")).build());
            when(costs.sumAmountByProjectId(id)).thenReturn(new BigDecimal("720"));
        }
        when(projects.updateById(any(ProjectBaseDO.class))).thenReturn(1);
        refresh(Arrays.asList(20L, 10L, 20L));
        InOrder order = inOrder(projects);
        order.verify(projects).selectByIdForUpdate(10L);
        order.verify(projects).updateById(argThat((ProjectBaseDO p) -> p.getId() == 10L
                && p.getTotalCostAmount().compareTo(new BigDecimal("720")) == 0
                && p.getProfitAmount().compareTo(new BigDecimal("280")) == 0));
        order.verify(projects).selectByIdForUpdate(20L);
        order.verify(projects).updateById(any(ProjectBaseDO.class));
        verify(costs, times(2)).sumAmountByProjectId(anyLong());
    }

    @Test void invalidIdentifierIsRejectedBeforeAnyWrites() {
        assertThrows(ServiceException.class, () -> refresh(Arrays.asList(10L, null)));
        verifyNoInteractions(projects, costs);
    }

    @Test void nullCollectionAndNonPositiveIdentifiersAreRejected() {
        assertThrows(ServiceException.class, () -> refresh(null));
        assertThrows(ServiceException.class, () -> refresh(Arrays.asList(0L, -1L)));
        verifyNoInteractions(projects, costs);
    }

    @Test void costFoundationErrorCodesDoNotCollideWithOtherProjectErrors() throws Exception {
        Class<?> constants = cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.class;
        for (String name : Arrays.asList("COST_FACT_INVALID", "COST_REVISION_INVALID",
                "COST_REVISION_CONFLICT", "COST_REFRESH_FAILED")) {
            cn.iocoder.yudao.framework.common.exception.ErrorCode own =
                    (cn.iocoder.yudao.framework.common.exception.ErrorCode) constants.getField(name).get(null);
            for (java.lang.reflect.Field field : constants.getFields()) {
                if (field.getName().equals(name)) continue;
                cn.iocoder.yudao.framework.common.exception.ErrorCode other =
                        (cn.iocoder.yudao.framework.common.exception.ErrorCode) field.get(null);
                assertNotEquals(own.getCode(), other.getCode(), name + " collides with " + field.getName());
            }
        }
    }

    @Test void emptyAffectedSetDoesNotWrite() throws Exception {
        refresh(Collections.emptyList());
        verifyNoInteractions(projects, costs);
    }

    @Test void failedWriteReturnsChineseNodeAndDoesNotContinue() {
        when(projects.selectByIdForUpdate(10L)).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projects.updateById(any(ProjectBaseDO.class))).thenReturn(0);
        ServiceException error = assertThrows(ServiceException.class, () -> refresh(Arrays.asList(10L, 20L)));
        assertTrue(error.getMessage().contains("成本刷新失败"));
        verify(projects, never()).selectByIdForUpdate(20L);
    }

    private void refresh(Collection<Long> ids) throws Exception {
        service.recalculateProjectCosts(ids);
    }
}
