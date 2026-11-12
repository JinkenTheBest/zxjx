package cn.iocoder.yudao.module.project.service.warehouse;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

class ProjectWarehouseContractTest {
    @Test
    void saveRequestCannotAcceptWarehouseCodeStatusTenantOrAuditFields() {
        Class<?> request = assertDoesNotThrow(() -> Class.forName(
                "cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseSaveReqVO"),
                "仓库保存请求必须存在并只开放编号和名称");
        Set<String> fields = Arrays.stream(request.getDeclaredFields())
                .filter(field -> !field.isSynthetic()).map(java.lang.reflect.Field::getName).collect(Collectors.toSet());
        assertEquals(new java.util.HashSet<>(Arrays.asList("id", "name")), fields);
    }
}
