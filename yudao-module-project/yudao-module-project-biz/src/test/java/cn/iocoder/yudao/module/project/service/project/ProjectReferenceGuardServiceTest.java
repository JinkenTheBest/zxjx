package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectReferenceMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;

class ProjectReferenceGuardServiceTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReferenceGuardService projectReferenceGuardService;

    @Mock
    private ProjectReferenceMapper projectReferenceMapper;

    @Test
    void hasBlockingReference_delegatesToReferenceMapper() {
        when(projectReferenceMapper.existsByProjectId(eq(100L))).thenReturn(true);

        assertTrue(projectReferenceGuardService.hasBlockingReference(100L));

        verify(projectReferenceMapper).existsByProjectId(eq(100L));
    }

    @Test
    void hasBlockingReference_propagatesReferenceQueryFailure() {
        RuntimeException queryFailure = new RuntimeException("reference query failed");
        when(projectReferenceMapper.existsByProjectId(eq(100L))).thenThrow(queryFailure);

        assertThrows(RuntimeException.class,
                () -> projectReferenceGuardService.hasBlockingReference(100L));
    }
}
