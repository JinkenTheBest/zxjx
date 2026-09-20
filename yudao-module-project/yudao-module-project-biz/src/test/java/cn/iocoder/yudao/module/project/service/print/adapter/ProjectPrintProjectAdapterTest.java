package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

class ProjectPrintProjectAdapterTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectPrintProjectAdapter adapter;

    @Mock
    private ProjectBaseMapper projectBaseMapper;

    @Test
    void testLoadFieldData_usesCanonicalProjectObjectAndExplicitFields() {
        Map<String, Object> customData = Collections.singletonMap("serialNo", "SN-001");
        when(projectBaseMapper.selectById(100L)).thenReturn(ProjectBaseDO.builder()
                .id(100L)
                .projectCode("XM-2026-001")
                .customData(customData)
                .build());

        ProjectPrintFieldData fieldData = adapter.loadFieldData(100L);

        assertEquals("project_base", adapter.getObjectCode());
        assertEquals(Collections.singleton("projectNo"), adapter.getFixedFieldCodes());
        assertEquals("XM-2026-001", fieldData.getFixedFields().get("projectNo"));
        assertEquals(customData, fieldData.getCustomFields());
    }

    @Test
    void testLoadFieldData_returnsNullWhenProjectDoesNotExist() {
        when(projectBaseMapper.selectById(404L)).thenReturn(null);

        assertNull(adapter.loadFieldData(404L));
    }

}
