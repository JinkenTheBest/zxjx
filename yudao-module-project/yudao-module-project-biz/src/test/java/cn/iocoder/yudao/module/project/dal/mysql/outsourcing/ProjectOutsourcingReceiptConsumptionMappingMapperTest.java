package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingReceiptConsumptionMappingMapperTest {

    private static final Long RECEIPT_ID = 10L;
    private static final Long TENANT_ID = 20L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByReceiptId_passesCurrentTenantAndReturnsStableMappingOrder() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptConsumptionMappingMapper mapper = mock(
                ProjectOutsourcingReceiptConsumptionMappingMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingReceiptConsumptionMappingDO first = row(1L, 100L, 0);
        ProjectOutsourcingReceiptConsumptionMappingDO second = row(2L, 100L, 1);
        ProjectOutsourcingReceiptConsumptionMappingDO third = row(3L, 200L, 0);
        doReturn(Arrays.asList(third, second, first)).when(mapper)
                .selectListByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);

        assertEquals(Arrays.asList(first, second, third), mapper.selectListByReceiptId(RECEIPT_ID));
        verify(mapper).selectListByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);
    }

    @Test
    void testSelectListByReceiptIdAndTenantIdForUpdate_hasStrictTenantStableLockSql()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingReceiptConsumptionMappingMapper.class.getMethod(
                "selectListByReceiptIdAndTenantIdForUpdate", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.contains("FROM PROJECT_OUTSOURCING_RECEIPT_CONSUMPTION_MAPPING"));
        assertTrue(sql.contains(
                "WHERE RECEIPT_ID = #{RECEIPTID} AND TENANT_ID = #{TENANTID} AND DELETED = 0"));
        assertTrue(sql.endsWith("ORDER BY OUTPUT_RECEIPT_ITEM_ID ASC, SORT_NO ASC, ID ASC FOR UPDATE"));
    }

    @Test
    void testDeleteByReceiptId_usesTenantScopedPhysicalDeleteSoDraftCanRebuildSameUniqueKeys()
            throws NoSuchMethodException {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingReceiptConsumptionMappingMapper mapper = mock(
                ProjectOutsourcingReceiptConsumptionMappingMapper.class, CALLS_REAL_METHODS);
        doReturn(2).when(mapper).physicalDeleteByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);

        assertEquals(2, mapper.deleteByReceiptId(RECEIPT_ID));
        verify(mapper).physicalDeleteByReceiptIdAndTenantId(RECEIPT_ID, TENANT_ID);

        Method method = ProjectOutsourcingReceiptConsumptionMappingMapper.class.getMethod(
                "physicalDeleteByReceiptIdAndTenantId", Long.class, Long.class);
        String sql = String.join(" ", method.getAnnotation(Delete.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
        assertEquals("DELETE FROM PROJECT_OUTSOURCING_RECEIPT_CONSUMPTION_MAPPING "
                + "WHERE RECEIPT_ID = #{RECEIPTID} AND TENANT_ID = #{TENANTID}", sql);
    }

    private static ProjectOutsourcingReceiptConsumptionMappingDO row(
            Long id, Long outputReceiptItemId, Integer sortNo) {
        return ProjectOutsourcingReceiptConsumptionMappingDO.builder().id(id).receiptId(RECEIPT_ID)
                .outputReceiptItemId(outputReceiptItemId).sortNo(sortNo).build();
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

}
