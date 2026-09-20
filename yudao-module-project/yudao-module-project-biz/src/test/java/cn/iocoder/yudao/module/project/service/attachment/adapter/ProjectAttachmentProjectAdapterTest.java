package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAttachmentProjectAdapterTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectAttachmentProjectAdapter adapter;

    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @Test
    void testFindProjectId() {
        when(projectBaseMapper.selectById(eq(20L))).thenReturn(ProjectBaseDO.builder().id(20L).build());

        assertEquals("project_base", adapter.getObjectCode());
        assertEquals(20L, adapter.findProjectId(20L));
        verify(projectBaseMapper).selectById(eq(20L));
    }

    @Test
    void testFindProjectId_missingRecord() {
        assertNull(adapter.findProjectId(20L));
        verify(projectBaseMapper).selectById(eq(20L));
    }

}
