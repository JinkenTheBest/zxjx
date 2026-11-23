package cn.iocoder.yudao.module.project.service.freight;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.ProjectFreightCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.freight.vo.ProjectFreightRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.ProjectFreightAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.ProjectFreightDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.freight.ProjectFreightAllocationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.freight.ProjectFreightMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostReqDTO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerPostingService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectFreightServiceTest {
    private final ProjectFreightServiceImpl service = new ProjectFreightServiceImpl();
    private final ProjectFreightMapper freight = mock(ProjectFreightMapper.class);
    private final ProjectFreightAllocationMapper allocations = mock(ProjectFreightAllocationMapper.class);
    private final ProjectBaseMapper projects = mock(ProjectBaseMapper.class);
    private final ProjectCostLedgerPostingService costs = mock(ProjectCostLedgerPostingService.class);
    private final ProjectOperationLogService logs = mock(ProjectOperationLogService.class);
    private final AdminUserApi users = mock(AdminUserApi.class);

    ProjectFreightServiceTest() {
        ReflectionTestUtils.setField(service, "freightMapper", freight);
        ReflectionTestUtils.setField(service, "allocationMapper", allocations);
        ReflectionTestUtils.setField(service, "projectMapper", projects);
        ReflectionTestUtils.setField(service, "postingService", costs);
        ReflectionTestUtils.setField(service, "operationLogService", logs);
        ReflectionTestUtils.setField(service, "adminUserApi", users);
        when(projects.selectByIdForUpdate(anyLong())).thenAnswer(invocation -> project(invocation.getArgument(0)));
        when(projects.selectById(anyLong())).thenAnswer(invocation -> project(invocation.getArgument(0)));
    }

    @Test
    void noAttachmentsAreSavedAsEmptyAndRetriesAreIdempotent() {
        ProjectFreightCreateReqVO req = ProjectFreightPolicyTest.request("40", "60");
        req.setAttachmentUrls(null);
        when(freight.insert(any(ProjectFreightDO.class))).thenAnswer(invocation -> {
            invocation.<ProjectFreightDO>getArgument(0).setId(10L);
            return 1;
        });
        when(allocations.insert(any(ProjectFreightAllocationDO.class))).thenAnswer(invocation -> {
            ProjectFreightAllocationDO row = invocation.getArgument(0);
            row.setId(20L + row.getProjectId());
            return 1;
        });
        when(costs.post(any())).thenReturn(30L, 31L);
        when(logs.createOperationLog(any())).thenReturn(40L, 41L);
        assertEquals(10L, service.create(req, 1L, 2L));
        ArgumentCaptor<ProjectFreightDO> header = ArgumentCaptor.forClass(ProjectFreightDO.class);
        verify(freight).insert(header.capture());
        assertEquals(Collections.emptyList(), header.getValue().getAttachmentUrls());
        ArgumentCaptor<ProjectFreightAllocationDO> rows = ArgumentCaptor.forClass(ProjectFreightAllocationDO.class);
        verify(allocations, times(2)).insert(rows.capture());
        when(allocations.selectByFreights(Collections.singleton(10L))).thenReturn(rows.getAllValues());
        when(freight.selectByRequest(1L, "test")).thenReturn(header.getValue());
        req.setAttachmentUrls(null);
        assertEquals(10L, service.create(req, 1L, 2L));
        verify(costs, times(2)).post(any());
    }

    @Test
    void postsEachRowAtItsOwnRateAndRejectsRetryWithDifferentRate() {
        ProjectFreightCreateReqVO req = ProjectFreightPolicyTest.request("113", "106");
        req.setTotalAmount(new BigDecimal("219"));
        req.getAllocations().get(0).setTaxRate(new BigDecimal("13"));
        req.getAllocations().get(1).setTaxRate(new BigDecimal("6"));
        when(freight.insert(any(ProjectFreightDO.class))).thenAnswer(invocation -> {
            invocation.<ProjectFreightDO>getArgument(0).setId(10L);
            return 1;
        });
        when(allocations.insert(any(ProjectFreightAllocationDO.class))).thenAnswer(invocation -> {
            ProjectFreightAllocationDO row = invocation.getArgument(0);
            row.setId(20L + row.getProjectId());
            return 1;
        });
        when(costs.post(any())).thenReturn(30L, 31L);
        when(logs.createOperationLog(any())).thenReturn(40L, 41L);

        assertEquals(10L, service.create(req, 1L, 2L));
        ArgumentCaptor<ProjectFreightDO> header = ArgumentCaptor.forClass(ProjectFreightDO.class);
        verify(freight).insert(header.capture());
        assertEquals(new BigDecimal("219"), header.getValue().getTotalAmount());
        assertEquals(new BigDecimal("200.00000000"), header.getValue().getEffectiveTotalAmount());
        ArgumentCaptor<ProjectFreightAllocationDO> rows = ArgumentCaptor.forClass(ProjectFreightAllocationDO.class);
        verify(allocations, times(2)).insert(rows.capture());
        List<ProjectFreightAllocationDO> persisted = rows.getAllValues();
        ArgumentCaptor<ProjectCostLedgerPostReqDTO> postings = ArgumentCaptor.forClass(ProjectCostLedgerPostReqDTO.class);
        verify(costs, times(2)).post(postings.capture());
        for (int index = 0; index < persisted.size(); index++) {
            assertEquals(0, req.getAllocations().get(index).getTaxRate().compareTo(persisted.get(index).getTaxRate()));
            assertEquals(new BigDecimal("100.00000000"), persisted.get(index).getNetAllocatedAmount());
            assertEquals(persisted.get(index).getNetAllocatedAmount(), postings.getAllValues().get(index).getAmount());
        }

        when(allocations.selectByFreights(Collections.singleton(10L))).thenReturn(persisted);
        when(freight.selectByRequest(1L, "test")).thenReturn(header.getValue());
        assertEquals(10L, service.create(req, 1L, 2L));
        req.getAllocations().get(0).setTaxRate(BigDecimal.ZERO);
        ServiceException failure = assertThrows(ServiceException.class, () -> service.create(req, 1L, 2L));
        assertTrue(failure.getMessage().contains("内容与原单不一致"));
        verifyNoMoreInteractions(costs);

        when(freight.selectById(10L)).thenReturn(header.getValue());
        when(users.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());
        ProjectFreightRespVO detail = service.get(10L);
        assertEquals("200.00000000", detail.getEffectiveTotalAmount());
        assertEquals("100.00000000", detail.getAllocations().get(0).getEffectiveAllocatedAmount());
    }

    private ProjectBaseDO project(Long id) {
        ProjectBaseDO value = new ProjectBaseDO();
        value.setId(id);
        value.setProjectCode("P-" + id);
        value.setProjectName("测试项目" + id);
        return value;
    }
}
