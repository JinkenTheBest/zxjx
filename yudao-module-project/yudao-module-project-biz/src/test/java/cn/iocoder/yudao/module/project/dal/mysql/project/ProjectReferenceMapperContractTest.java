package cn.iocoder.yudao.module.project.dal.mysql.project;

import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectReferenceMapperContractTest {

    @Test
    void warrantyCaseIsAnActiveTenantScopedProjectReference() throws NoSuchMethodException {
        Method method = ProjectReferenceMapper.class.getMethod("selectReference", Long.class, Long.class);
        Select select = method.getAnnotation(Select.class);
        String sql = String.join(" ", select.value());

        assertTrue(sql.contains("project_warranty_case"));
        assertTrue(sql.contains("project_id = #{projectId}"));
        assertTrue(sql.contains("tenant_id = #{tenantId}"));
        assertTrue(sql.contains("deleted = 0"));
    }
}
