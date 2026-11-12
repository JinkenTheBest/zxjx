package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectProcessProgressServiceTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectProcessProgressService projectProcessProgressService;

    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @Test
    void testRecalculateProjectProgress_usesTaskWeights() {
        when(projectProcessTaskMapper.selectListByProjectIdForProgressCurrent(eq(10L))).thenReturn(Arrays.asList(
                task("40.0000", "100.0000"),
                task("60.0000", "50.0000")));
        when(projectBaseMapper.updateProgressForProcess(eq(10L), any(BigDecimal.class))).thenReturn(1);

        projectProcessProgressService.recalculateProjectProgress(10L);

        assertProjectProgress("70.0000");
    }

    @Test
    void testRecalculateProjectProgress_fallsBackToAverageWhenTotalWeightIsZero() {
        when(projectProcessTaskMapper.selectListByProjectIdForProgressCurrent(eq(10L))).thenReturn(Arrays.asList(
                task("0.0000", "20.0000"),
                task(null, "80.0000")));
        when(projectBaseMapper.updateProgressForProcess(eq(10L), any(BigDecimal.class))).thenReturn(1);

        projectProcessProgressService.recalculateProjectProgress(10L);

        assertProjectProgress("50.0000");
    }

    @Test
    void testRecalculateProjectProgress_emptyTasksStoresZero() {
        when(projectProcessTaskMapper.selectListByProjectIdForProgressCurrent(eq(10L))).thenReturn(Collections.emptyList());
        when(projectBaseMapper.updateProgressForProcess(eq(10L), any(BigDecimal.class))).thenReturn(1);

        projectProcessProgressService.recalculateProjectProgress(10L);

        assertProjectProgress("0.0000");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testRecalculateProjectProgress_nonSingleProjectUpdateFails(int actualRows) {
        when(projectProcessTaskMapper.selectListByProjectIdForProgressCurrent(eq(10L))).thenReturn(Collections.emptyList());
        when(projectBaseMapper.updateProgressForProcess(eq(10L), any(BigDecimal.class))).thenReturn(actualRows);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectProcessProgressService.recalculateProjectProgress(10L));

        assertEquals("Persistence write failed: operation=recalculate project progress, actualRows=" + actualRows
                + ", expectedRows=1", failure.getMessage());
    }

    private ProjectProcessTaskDO task(String weightPercent, String progressPercent) {
        return ProjectProcessTaskDO.builder()
                .weightPercent(weightPercent == null ? null : new BigDecimal(weightPercent))
                .progressPercent(new BigDecimal(progressPercent))
                .build();
    }

    private void assertProjectProgress(String expected) {
        ArgumentCaptor<BigDecimal> progressCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(projectBaseMapper).updateProgressForProcess(eq(10L), progressCaptor.capture());
        assertEquals(0, new BigDecimal(expected).compareTo(progressCaptor.getValue()));
    }

}
