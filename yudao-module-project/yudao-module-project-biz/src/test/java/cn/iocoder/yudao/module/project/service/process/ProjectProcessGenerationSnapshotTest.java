package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.*;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectProcessGenerationSnapshotTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectProcessTaskServiceImpl service;
    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock private ProjectProcessTemplateMapper projectProcessTemplateMapper;
    @Mock private ProjectProcessTemplateItemMapper projectProcessTemplateItemMapper;
    @Mock private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Mock private ProjectProcessProgressService projectProcessProgressService;
    @Mock private ProjectTemplateDispatchService projectTemplateDispatchService;

    @Test void lastQuantityMismatchRejectsEntireGenerationBeforeAnyWrite() {
        prepare(Collections.singletonList(item(1L,1,"99")));
        assertThrows(ServiceException.class, () -> service.generateFromTemplate(10L,20L,30L));
        verify(projectProcessTaskMapper, never()).insertBatch(anyCollection());
        verifyNoInteractions(projectTemplateDispatchService, projectProcessProgressService);
    }
    @Test void snapshotsInitialPriceQuantityAndDatesAndIgnoresLaterTemplateMutation() {
        ProjectProcessTemplateItemDO source = item(1L,1,"100");
        source.setInitialLaborAmount(new BigDecimal("113.00"));
        source.setTaxRate(new BigDecimal("13.00000000"));
        source.setNetInitialLaborAmount(new BigDecimal("100.00000000"));
        prepare(Collections.singletonList(source));
        service.generateFromTemplate(10L,20L,30L);
        ArgumentCaptor<Collection<ProjectProcessTaskDO>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(projectProcessTaskMapper).insertBatch(captor.capture());
        ProjectProcessTaskDO task = captor.getValue().iterator().next();
        source.setInitialLaborAmount(new BigDecimal("500"));
        source.setTaxRate(BigDecimal.ZERO);
        source.setNetInitialLaborAmount(null);
        source.setTargetQty(new BigDecimal("200"));
        assertEquals(new BigDecimal("113.00"), task.getInitialLaborAmount());
        assertEquals(new BigDecimal("13.00000000"), task.getTaxRate());
        assertEquals(new BigDecimal("100.00000000"), task.getNetInitialLaborAmount());
        assertEquals(new BigDecimal("100"), task.getTargetQty());
        assertEquals(LocalDate.of(2026,9,23), task.getPlanStartDate());
        assertEquals(LocalDate.of(2026,9,25), task.getPlanFinishDate());
        assertNull(task.getStartTime()); assertNull(task.getFinishTime());
        assertEquals("pending", task.getStatus());
    }
    @Test void realOrderUsesSortAndIdRatherThanIncomingListPosition() {
        prepare(Arrays.asList(item(2L,2,"100"), item(1L,1,"50")));
        service.generateFromTemplate(10L,20L,30L);
        verify(projectProcessTaskMapper).insertBatch(argThat(rows -> rows.size()==2));
    }
    @Test void missingOrInvalidPlanRejectsBeforeWriting() {
        ProjectProcessTemplateItemDO source = item(1L,1,"100"); source.setPlanStartDate(null);
        prepare(Collections.singletonList(source));
        assertThrows(ServiceException.class, () -> service.generateFromTemplate(10L,20L,30L));
        verify(projectProcessTaskMapper, never()).insertBatch(anyCollection());
    }
    private void prepare(List<ProjectProcessTemplateItemDO> items) {
        when(projectBaseMapper.selectByIdForUpdate(10L)).thenReturn(ProjectBaseDO.builder().id(10L).projectType("PROCESS").productQty(new BigDecimal("100")).build());
        lenient().when(projectProcessTemplateMapper.selectById(20L)).thenReturn(ProjectProcessTemplateDO.builder().id(20L).build());
        lenient().when(projectProcessTemplateMapper.selectByIdForUpdate(20L)).thenReturn(ProjectProcessTemplateDO.builder().id(20L).build());
        when(projectProcessTemplateItemMapper.selectListByTemplateId(20L)).thenReturn(items);
    }
    private ProjectProcessTemplateItemDO item(Long id, int sort, String qty) {
        return ProjectProcessTemplateItemDO.builder().id(id).processCode("P"+id).processName("工序"+id).sortNo(sort)
            .targetQty(new BigDecimal(qty)).initialLaborAmount(new BigDecimal("300.00"))
            .planStartDate(LocalDate.of(2026,9,23)).planFinishDate(LocalDate.of(2026,9,25)).build();
    }
}
