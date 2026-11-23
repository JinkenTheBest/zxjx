package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchRecordReqDTO;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_ALREADY_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_HANDOVER_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_FINAL_HANDOVER_ATTACHMENT_UNSUPPORTED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_OPERATOR_UNAUTHORIZED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_PROGRESS_INCOMPLETE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TASK_TOPOLOGY_FROZEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_ITEM_EMPTY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_TEMPLATE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectProcessLaborDispatchTest extends BaseMockitoUnitTest {
 @InjectMocks private ProjectProcessTaskServiceImpl projectProcessTaskService;
 @Mock private ProjectBaseMapper projectBaseMapper;
 @Mock private ProjectProcessTaskMapper projectProcessTaskMapper;
 @Mock private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
 @Mock private ProjectTechnicalPrepareService projectTechnicalPrepareService;
 @Mock private ProjectDispatchHistoryService projectDispatchHistoryService;
 @Mock private ProjectOperationLogService projectOperationLogService;
 @Mock private cn.iocoder.yudao.module.project.service.labor.ProjectProcessLaborService processLaborService;
 @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
 @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @Test
    void sameOwnerWithAdditionalDoesNotExitBeforeRecordingFee() {
        java.time.LocalDate operationDate = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(88L).projectId(1L)
                .ownerDeptId(2L).ownerUserId(3L).status("pending").build();
        when(projectProcessTaskMapper.selectById(88L)).thenReturn(task);
        when(projectProcessTaskMapper.selectByIdForUpdate(88L)).thenReturn(task);
        ProjectBaseDO project = ProjectBaseDO.builder().id(1L).status("dispatched").projectType("PROCESS").build();
        when(projectBaseMapper.selectById(1L)).thenReturn(project);
        when(projectBaseMapper.selectByIdForUpdate(1L)).thenReturn(project);
        when(projectDispatchHistoryService.hasEffectiveDispatchHistory(88L,2L,3L)).thenReturn(true);
        when(projectDispatchHistoryService.recordDispatch(any())).thenReturn(99L);
        projectProcessTaskService.assignProcessTask(88L,2L,3L,7L,"加费",BigDecimal.TEN,new BigDecimal("13"),operationDate,"a1");
        verify(processLaborService).recordAdditional(task,2L,3L,7L,"assign","加费",BigDecimal.TEN,new BigDecimal("13"),operationDate,"a1",99L,operationDate);
        InOrder locks=inOrder(projectBaseMapper,projectProcessTaskMapper,processLaborService,monthlyExpenseLockService);
        locks.verify(projectProcessTaskMapper).selectById(88L);
        locks.verify(projectBaseMapper).selectById(1L);
        locks.verify(monthlyExpenseLockService).lockForMonths(
                argThat(months -> months.size() == 1 && months.contains(java.time.YearMonth.from(operationDate))),
                argThat(projectIds -> projectIds.size() == 1 && projectIds.contains(1L)));
        locks.verify(projectBaseMapper).selectByIdForUpdate(1L);
        locks.verify(projectProcessTaskMapper).selectByIdForUpdate(88L);
        locks.verify(processLaborService).isRetry(task,2L,3L,7L,"assign","加费",BigDecimal.TEN,new BigDecimal("13"),operationDate,"a1",operationDate);
    }

 @Test void retriedAdditionReturnsBeforeStateOrOwnerMutation(){
  java.time.LocalDate operationDate = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
  ProjectProcessTaskDO task=ProjectProcessTaskDO.builder().id(88L).projectId(1L).status("finished").build();
  when(projectProcessTaskMapper.selectById(88L)).thenReturn(task);
  when(projectProcessTaskMapper.selectByIdForUpdate(88L)).thenReturn(task);
  ProjectBaseDO project=ProjectBaseDO.builder().id(1L).projectType("PROCESS").build();
  when(projectBaseMapper.selectById(1L)).thenReturn(project);
  when(projectBaseMapper.selectByIdForUpdate(1L)).thenReturn(project);
  when(processLaborService.isRetry(task,2L,3L,7L,"assign","a",BigDecimal.TEN,null,operationDate,"r",operationDate)).thenReturn(true);
  projectProcessTaskService.assignProcessTask(88L,2L,3L,7L,"a",BigDecimal.TEN,operationDate,"r");
  verifyNoInteractions(projectDispatchHistoryService,projectOperationLogService,projectTechnicalPrepareService);
 }
}
