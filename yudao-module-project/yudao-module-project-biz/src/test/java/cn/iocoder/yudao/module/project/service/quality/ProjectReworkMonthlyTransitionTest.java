package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.context.ApplicationEventPublisher;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

/** PH2-024：完成只流转，费用已由逐月上报计入。 */
class ProjectReworkMonthlyTransitionTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectReworkServiceImpl service;
    @Mock private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectCustomIndexService projectCustomIndexService;
    @Mock private ProjectCostLedgerService projectCostLedgerService;
    @Mock private ProjectOperationLogService projectOperationLogService;
    @Mock private ProjectStatsService projectStatsService;
    @Mock private ProjectFulfillmentProgressService projectFulfillmentProgressService;
    @Mock private ApplicationEventPublisher applicationEventPublisher;

    @Test void finishWithoutFeeFieldsPreservesMonthlyTotalAndDoesNotPostAgain() {
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().id(20L).projectId(10L)
                .status(ProjectReworkStatusEnum.RECTIFYING.getStatus()).costAmount(new BigDecimal("350.00"))
                .build();
        when(projectReworkRecordMapper.selectById(20L)).thenReturn(record);
        when(projectBaseMapper.selectByIdForApplicationForUpdate(10L)).thenReturn(ProjectBaseDO.builder().id(10L).build());
        when(projectReworkRecordMapper.selectByIdForUpdate(20L)).thenReturn(record);
        when(projectReworkRecordMapper.updateById(any(ProjectReworkRecordDO.class))).thenReturn(1);
        when(projectOperationLogService.createOperationLog(any())).thenReturn(1L);

        service.finishRework(20L, 7L, new ProjectReworkFinishReqVO());

        ArgumentCaptor<ProjectReworkRecordDO> update = ArgumentCaptor.forClass(ProjectReworkRecordDO.class);
        verify(projectReworkRecordMapper).updateById(update.capture());
        assertNull(update.getValue().getCostAmount(), "完成不得覆盖已经保存的有效工费累计");
        assertNull(update.getValue().getFeeDate(), "新月度工费不能设置父费用日期");
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), update.getValue().getStatus());
        verifyNoInteractions(projectCostLedgerService);
        verify(projectFulfillmentProgressService).reconcileAfterRework(10L, 7L);
    }

    @Test void legacyFinishMoneyIncludingZeroIsRejectedExplicitly() {
        ProjectReworkFinishReqVO request = new ProjectReworkFinishReqVO();
        request.setCostAmount(BigDecimal.ZERO);
        ServiceException failure = assertThrows(ServiceException.class, () -> service.finishRework(20L, 7L, request));
        assertTrue(failure.getMessage().contains("先逐月上报工费"));
        verifyNoInteractions(projectReworkRecordMapper, projectCostLedgerService);
    }
}
