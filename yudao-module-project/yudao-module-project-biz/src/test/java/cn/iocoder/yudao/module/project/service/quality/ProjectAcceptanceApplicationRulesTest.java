package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCreateReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectAcceptanceApplicationRulesTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectAcceptanceApplicationServiceImpl service;
    @InjectMocks private ProjectAcceptanceApplicationCapacityService queryService;
    @Mock private cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper recordMapper;
    @Mock private ProjectAcceptanceApplicationMapper applicationMapper;
    @Mock private ProjectBaseMapper projectMapper;
    @Mock private ProjectRepairInitialSubmissionService repairInitialSubmissionService;
    @Mock private ProjectAcceptanceService acceptanceService;
    @Mock private ProjectAcceptanceCapacityQueryService acceptanceCapacityQueryService;
    @Mock private ProjectOperationLogService operationLogService;

    @Test void manualProcessingInitialMustBeRejected() {
        lenient().when(projectMapper.selectByIdForApplicationForUpdate(10L)).thenReturn(
                ProjectBaseDO.builder().id(10L).projectType("PROCESS").productQty(new BigDecimal("100")).build());
        lenient().when(acceptanceCapacityQueryService.getAcceptanceCapacity(10L)).thenReturn(
                ProjectAcceptanceCapacityDTO.builder().remainingQty(new BigDecimal("100")).build());
        lenient().when(acceptanceService.isAcceptanceEntryEligible(10L)).thenReturn(true);
        lenient().doAnswer(call -> { ((ProjectAcceptanceApplicationDO) call.getArgument(0)).setId(1L); return 1; })
                .when(applicationMapper).insert(any(ProjectAcceptanceApplicationDO.class));
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request("key")));
        verify(applicationMapper, never()).insert(any(ProjectAcceptanceApplicationDO.class));
    }

    @Test void retryKeyCannotReturnAnotherProjectsApplication() {
        when(projectMapper.selectByIdForApplicationForUpdate(10L)).thenReturn(ProjectBaseDO.builder().id(10L).projectType("REPAIR").build());
        when(applicationMapper.selectByRequestIdForUpdate(30L, "key")).thenReturn(
                ProjectAcceptanceApplicationDO.builder().id(1L).projectId(20L).build());
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request("key")));
    }

    @Test void missingRequestKeyMustFailBeforeAnyWrites() {
        lenient().when(acceptanceCapacityQueryService.getAcceptanceCapacity(10L)).thenReturn(
                ProjectAcceptanceCapacityDTO.builder().remainingQty(new BigDecimal("100")).build());
        lenient().when(acceptanceService.isAcceptanceEntryEligible(10L)).thenReturn(true);
        lenient().doAnswer(call -> { ((ProjectAcceptanceApplicationDO) call.getArgument(0)).setId(1L); return 1; })
                .when(applicationMapper).insert(any(ProjectAcceptanceApplicationDO.class));
        assertThrows(ServiceException.class, () -> service.createApplication(30L, request(" ")));
        verify(applicationMapper, never()).insert(any(ProjectAcceptanceApplicationDO.class));
    }

    @Test void existingBusinessErrorCodeIsPreservedWithChineseNode() {
        ProjectAcceptanceApplicationCreateReqVO req = request("quantity-error"); req.setBatchQty(BigDecimal.ZERO);
        ServiceException failure = assertThrows(ServiceException.class, () -> service.createApplication(30L, req));
        assertEquals(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_APPLICATION_QUANTITY_INVALID.getCode(), failure.getCode());
        assertTrue(failure.getMessage().startsWith("验收申请创建失败："));
    }

    @Test void capacityInfrastructureFailureReturnsChineseNodeWithoutDatabaseDetails() {
        when(projectMapper.selectByIdForApplication(10L)).thenThrow(new IllegalStateException("internal SQL password detail"));
        ServiceException failure = assertThrows(ServiceException.class, () -> queryService.getCapacity(10L));
        assertTrue(failure.getMessage().startsWith("验收申请容量查询失败："));
        assertFalse(failure.getMessage().contains("internal SQL"));
        assertFalse(failure.getMessage().contains("password"));
    }

    private ProjectAcceptanceApplicationCreateReqVO request(String key) {
        ProjectAcceptanceApplicationCreateReqVO req = new ProjectAcceptanceApplicationCreateReqVO();
        req.setProjectId(10L); req.setBatchQty(BigDecimal.ONE); req.setRequestId(key); return req;
    }
}
