package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingReconciliationMapperTest {

    private static final Long RECONCILIATION_ID = 10L;
    private static final Long TENANT_ID = 30L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void selectVisibleByIdIncludingDeleted_passesCurrentTenant() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReconciliationMapper mapper = mock(
                ProjectOutsourcingReconciliationMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReconciliationDO reconciliation =
                ProjectOutsourcingReconciliationDO.builder().id(RECONCILIATION_ID).build();
        doReturn(reconciliation).when(mapper)
                .selectByIdAndTenantIdIncludingDeleted(RECONCILIATION_ID, TENANT_ID);

        assertEquals(reconciliation, mapper.selectVisibleByIdIncludingDeleted(RECONCILIATION_ID));
        verify(mapper).selectByIdAndTenantIdIncludingDeleted(RECONCILIATION_ID, TENANT_ID);
    }

    @Test
    void selectByIdAndTenantIdIncludingDeleted_isExactTenantReadWithoutSoftDeleteFilter()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingReconciliationMapper.class.getMethod(
                "selectByIdAndTenantIdIncludingDeleted", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("WHERE ID = #{ID} AND TENANT_ID = #{TENANTID}"));
        assertTrue(!sql.contains("DELETED = 0"));
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
