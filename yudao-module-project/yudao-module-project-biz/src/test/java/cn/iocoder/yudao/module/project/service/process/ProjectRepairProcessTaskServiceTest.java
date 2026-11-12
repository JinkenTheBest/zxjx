package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.*;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectRepairProcessTaskServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectProcessTaskServiceImpl service;
    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Mock private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Mock private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Mock private ProjectDispatchHistoryService projectDispatchHistoryService;
    @Mock private ProjectProcessProgressService projectProcessProgressService;
    @Mock private ProjectTemplateDispatchService projectTemplateDispatchService;
    @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @Mock private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;

    @Test
    void repairGenerationRejectedBeforeTechnicalOrTemplateLookup() {
        when(projectBaseMapper.selectByIdForUpdate(10L))
                .thenReturn(ProjectBaseDO.builder().id(10L).projectType("REPAIR").build());
        ServiceException error = assertThrows(ServiceException.class, () -> service.generateFromTemplate(10L, 20L, 30L));
        assertTrue(error.getMessage().contains("维修"));
        verifyNoInteractions(projectTechnicalPrepareService, projectProcessTemplateMapper,
                projectProcessTemplateItemMapper, projectProcessTaskMapper, projectTemplateDispatchService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"assign", "supplement"})
    void repairDispatchRejectedWithoutWrites(String action) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().id(40L).projectId(10L).status("pending").build();
        lenient().when(projectProcessTaskMapper.selectById(40L)).thenReturn(task);
        lenient().when(projectProcessTaskMapper.selectByIdForUpdate(40L)).thenReturn(task);
        when(projectBaseMapper.selectByIdForUpdate(10L))
                .thenReturn(ProjectBaseDO.builder().id(10L).projectType("REPAIR").build());
        ServiceException error = assertThrows(ServiceException.class, () -> {
            if ("assign".equals(action)) service.assignProcessTask(40L, 1L, 2L, 30L, null);
            else service.supplementProcessTask(40L, 1L, 2L, 30L, null);
        });
        assertTrue(error.getMessage().contains("维修"));
        verifyNoInteractions(projectTechnicalPrepareService, projectDispatchHistoryService);
        verify(projectProcessTaskMapper, never()).updateById(any(ProjectProcessTaskDO.class));
    }

    @Test
    void processGenerationRetainsTechnicalGateAndTemplateDispatch() {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).projectType("PROCESS").productQty(java.math.BigDecimal.TEN).build();
        when(projectBaseMapper.selectByIdForUpdate(10L)).thenReturn(project);
        when(projectProcessTemplateMapper.selectByIdForUpdate(20L)).thenReturn(ProjectProcessTemplateDO.builder().id(20L).build());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(20L)).thenReturn(Collections.singletonList(
                ProjectProcessTemplateItemDO.builder().id(50L).processCode("p1").processName("加工").sortNo(1).initialLaborAmount(java.math.BigDecimal.ZERO).targetQty(java.math.BigDecimal.TEN).planStartDate(java.time.LocalDate.of(2026,9,23)).planFinishDate(java.time.LocalDate.of(2026,9,25)).build()));
        service.generateFromTemplate(10L, 20L, 30L);
        verify(projectTechnicalPrepareService).validateProjectTechnicalConfirmed(10L);
        verify(projectProcessTaskMapper).insertBatch(argThat(tasks -> tasks.size() == 1));
        verify(projectTemplateDispatchService).synchronize(eq(project), any(ProjectProcessTaskDO.class), eq(30L), eq(false));
    }

    @Test
    void missingOperatorIsRejectedBeforeProjectLookup() {
        assertThrows(ServiceException.class, () -> service.generateFromTemplate(10L, 20L, null));
        verifyNoInteractions(projectBaseMapper, projectProcessTaskMapper);
    }
}
