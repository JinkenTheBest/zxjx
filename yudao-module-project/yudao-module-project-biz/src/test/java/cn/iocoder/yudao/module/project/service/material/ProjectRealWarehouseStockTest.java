package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseService;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 真实 Mapper + H2 事务验证；档案可用性由独立仓库档案测试覆盖。 */
class ProjectRealWarehouseStockTest {
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager transactionManager;
    private ProjectStockBalanceService stock;
    private ProjectStockBatchPostingServiceImpl batch;
    private ProjectUnifiedStockService unified;
    private ProjectMaterialMapper materials;
    private ProjectStockLedgerMapper ledgers;
    private ProjectWarehouseService warehouses;

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:warehouse_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        String audit = ", creator varchar(64), updater varchar(64), create_time timestamp, update_time timestamp, deleted bit default 0, tenant_id bigint default 1";
        jdbc.execute("create table project_material (id bigint primary key, material_code varchar(64), material_name varchar(64), spec_model varchar(64), unit varchar(20), safe_stock decimal(24,8), max_stock decimal(24,8), current_stock decimal(24,8), available_stock decimal(24,8), reference_price decimal(24,8), warning_level varchar(32), status int, custom_data varchar(2000)" + audit + ")");
        jdbc.execute("create table project_stock_balance (id bigint auto_increment primary key, material_id bigint, project_id bigint, warehouse_code varchar(64), warehouse_name varchar(64), current_qty decimal(24,8), available_qty decimal(24,8), locked_qty decimal(24,8), unit varchar(20), version int, remark varchar(255)" + audit + ", unique(tenant_id,material_id,project_id,warehouse_code,deleted))");
        jdbc.execute("create table project_stock_ledger (id bigint auto_increment primary key, material_id bigint, project_id bigint, biz_type varchar(64), biz_no varchar(64), biz_id bigint, biz_item_id bigint, direction varchar(16), warehouse_code varchar(64), warehouse_name varchar(64), change_qty decimal(24,8), before_qty decimal(24,8), after_qty decimal(24,8), before_available_qty decimal(24,8), after_available_qty decimal(24,8), quantity_scope varchar(16), total_before_qty decimal(24,8), total_after_qty decimal(24,8), total_before_available_qty decimal(24,8), total_after_available_qty decimal(24,8), scope_changes varchar(4000), unit_price decimal(24,8), amount decimal(24,8), idempotency_key varchar(128) unique, reverse_flag bit, reverse_source_id bigint, creator varchar(64), create_time timestamp, deleted bit default 0, tenant_id bigint default 1)");
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.addMapper(ProjectMaterialMapper.class);
        configuration.addMapper(ProjectStockBalanceMapper.class);
        configuration.addMapper(ProjectStockLedgerMapper.class);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(configuration);
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        factory.setGlobalConfig(globalConfig);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        materials = session.getMapper(ProjectMaterialMapper.class);
        ProjectStockBalanceMapper balances = session.getMapper(ProjectStockBalanceMapper.class);
        ledgers = spy(session.getMapper(ProjectStockLedgerMapper.class));
        warehouses = mock(ProjectWarehouseService.class);
        Map<String, ProjectWarehouseDO> catalog = new LinkedHashMap<>();
        catalog.put("A", warehouse("A"));
        catalog.put("B", warehouse("B"));
        when(warehouses.requireAvailableByCode(any(), anyString())).thenAnswer(invocation -> {
            String code = invocation.getArgument(0);
            if (!catalog.containsKey(code)) throw new IllegalArgumentException("库存记账失败：请选择可用的真实仓库");
            return catalog.get(code);
        });
        when(warehouses.getWarehouseByCode(anyString())).thenAnswer(invocation -> catalog.get(invocation.getArgument(0)));
        when(warehouses.requireAvailable(any(), anyString())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            ProjectWarehouseDO warehouse = catalog.values().stream()
                    .filter(item -> item.getId().equals(id)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("库存记账失败：请选择可用的真实仓库"));
            return warehouses.requireAvailableByCode(warehouse.getCode(), invocation.getArgument(1));
        });
        when(warehouses.requireAvailableInOrder(anyCollection(), anyString())).thenCallRealMethod();
        transactionManager = new DataSourceTransactionManager(dataSource);
        ProjectUnifiedStockService target = new ProjectUnifiedStockService();
        ReflectionTestUtils.setField(target, "materialMapper", materials);
        ReflectionTestUtils.setField(target, "balanceMapper", balances);
        injectWarehouse(target);
        unified = transactional(target, ProjectUnifiedStockService.class);
        ProjectStockBalanceServiceImpl stockTarget = new ProjectStockBalanceServiceImpl();
        ReflectionTestUtils.setField(stockTarget, "projectStockBalanceMapper", balances);
        ReflectionTestUtils.setField(stockTarget, "projectStockLedgerMapper", ledgers);
        ReflectionTestUtils.setField(stockTarget, "unifiedStockService", unified);
        ReflectionTestUtils.setField(stockTarget, "applicationEventPublisher", mock(ApplicationEventPublisher.class));
        injectWarehouse(stockTarget);
        stock = transactional(stockTarget, ProjectStockBalanceService.class);
        batch = new ProjectStockBatchPostingServiceImpl();
        ReflectionTestUtils.setField(batch, "materialMapper", materials);
        ReflectionTestUtils.setField(batch, "balanceMapper", balances);
        ReflectionTestUtils.setField(batch, "ledgerMapper", ledgers);
        ReflectionTestUtils.setField(batch, "unifiedStockService", unified);
        ReflectionTestUtils.setField(batch, "transactionManager", transactionManager);
        injectWarehouse(batch);
        LoginUser user = new LoginUser();
        user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        TenantContextHolder.setTenantId(1L);
        jdbc.update("insert into project_material (id,material_code,material_name,unit,current_stock,available_stock) values(10,'M10','材料','件',30,30)");
        jdbc.update("insert into project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version) values(10,0,'A','仓库A',10,10,0,'件',1),(10,0,'B','仓库B',20,20,0,'件',1)");
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        jdbc.execute("drop all objects");
    }

    @Test
    void increaseAndDecreaseKeepWarehousesSeparateAndTotalsEqual() {
        stock.increaseStock(adjust("A", "in-a", "3"));
        assertQuantity("A", "13");
        assertQuantity("B", "20");
        assertTotal("33");
        stock.decreaseStock(adjust("B", "out-b", "4"));
        assertQuantity("A", "13");
        assertQuantity("B", "16");
        assertTotal("29");
        ProjectStockLedgerDO ledger = ledgers.selectByIdempotencyKey("out-b");
        assertEquals("B", ledger.getWarehouseCode());
        assertEquals("仓库B", ledger.getWarehouseName());
        assertEquals(200L, ledger.getProjectId());
        assertDecimal("20", ledger.getBeforeQty());
        assertDecimal("29", ledger.getTotalAfterQty());
    }

    @Test
    void insufficientSelectedWarehouseCannotBorrowOtherWarehouse() {
        assertThrows(RuntimeException.class, () -> stock.decreaseStock(adjust("A", "too-much", "15")));
        assertQuantity("A", "10");
        assertQuantity("B", "20");
        assertTotal("30");
        assertEquals(0, ledgerCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"warehouse", "material", "quantity", "direction"})
    void sameIdempotencyKeyWithDifferentPayloadIsConflict(String field) {
        stock.increaseStock(adjust("A", "same-key", "3"));
        ProjectStockAdjustReqDTO second = adjust("A", "same-key", "3");
        if ("warehouse".equals(field)) second.setWarehouseCode("B");
        if ("quantity".equals(field)) second.setQty(new BigDecimal("4"));
        if ("material".equals(field)) {
            jdbc.update("insert into project_material(id,unit,current_stock,available_stock) values(11,'件',0,0)");
            second.setMaterialId(11L);
        }
        RuntimeException failure = assertThrows(RuntimeException.class, () -> {
            if ("direction".equals(field)) stock.decreaseStock(second); else stock.increaseStock(second);
        });
        assertTrue(failure.getMessage().contains("幂等"), failure.getMessage());
        assertQuantity("A", "13");
        assertQuantity("B", "20");
        assertTotal("33");
        assertEquals(1, ledgerCount());
    }

    @Test
    void repeatedSamePayloadDoesNotWriteTwice() {
        stock.increaseStock(adjust("A", "repeat", "3"));
        stock.increaseStock(adjust("A", "repeat", "3.0000"));
        assertQuantity("A", "13");
        assertTotal("33");
        assertEquals(1, ledgerCount());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "outsourcing:22", "OUTSOURCING:22", "default", "unknown"})
    void missingVirtualOrUnknownWarehouseCannotWrite(String code) {
        assertThrows(RuntimeException.class, () -> stock.increaseStock(adjust(code, "invalid", "3")));
        assertQuantity("A", "10");
        assertQuantity("B", "20");
        assertTotal("30");
        assertEquals(0, ledgerCount());
    }

    @Test
    void reverseMustUseOriginalWarehouse() {
        stock.increaseStock(adjust("A", "original", "3"));
        ProjectStockAdjustReqDTO reverse = adjust("B", "reverse", "3");
        reverse.setReverseFlag(true);
        reverse.setReverseSourceIdempotencyKey("original");
        RuntimeException failure = assertThrows(RuntimeException.class, () -> stock.decreaseStock(reverse));
        assertTrue(failure.getMessage().contains("冲销"), failure.getMessage());
        assertQuantity("A", "13");
        assertQuantity("B", "20");
        assertEquals(1, ledgerCount());
    }

    @Test
    void failedLedgerInsertRollsBackBalanceAndMaterialTotal() {
        doThrow(new IllegalStateException("模拟流水持久化失败")).when(ledgers).insert(any(ProjectStockLedgerDO.class));
        assertThrows(RuntimeException.class, () -> stock.increaseStock(adjust("A", "failed", "3")));
        assertQuantity("A", "10");
        assertQuantity("B", "20");
        assertTotal("30");
        assertEquals(0, ledgerCount());
    }

    @Test
    void batchTwoWarehousesKeepsCompanyBalanceAndBusinessProject() {
        batch.postBatch(batchRequest(mutation("B", "b", "in", "3", 200L), mutation("A", "a", "out", "4", 300L)));
        assertQuantity("A", "6");
        assertQuantity("B", "23");
        assertTotal("29");
        assertEquals(0, jdbc.queryForObject("select count(*) from project_stock_balance where project_id<>0", Integer.class));
        assertEquals(300L, ledgers.selectByIdempotencyKey("a").getProjectId());
    }

    @Test
    void batchRejectsCrossWarehouseIdempotency() {
        batch.postBatch(batchRequest(mutation("A", "batch-key", "in", "3", 200L)));
        RuntimeException failure = assertThrows(RuntimeException.class, () -> batch.postBatch(batchRequest(mutation("B", "batch-key", "in", "3", 200L))));
        assertTrue(failure.getMessage().contains("幂等"), failure.getMessage());
        assertQuantity("A", "13");
        assertQuantity("B", "20");
        assertTotal("33");
    }

    @Test
    void batchTailFailureRollsBackAllRowsAndTotals() {
        AtomicInteger inserts = new AtomicInteger();
        doAnswer(invocation -> {
            if (inserts.incrementAndGet() == 2) throw new IllegalStateException("模拟尾部流水失败");
            return invocation.callRealMethod();
        }).when(ledgers).insert(any(ProjectStockLedgerDO.class));
        assertThrows(RuntimeException.class, () -> batch.postBatch(batchRequest(mutation("A", "first", "in", "3", 200L), mutation("B", "second", "out", "4", 200L))));
        assertEquals(2, inserts.get());
        assertQuantity("A", "10");
        assertQuantity("B", "20");
        assertTotal("30");
        assertEquals(0, ledgerCount());
    }

    @Test
    void materialChangeWithoutWarehouseRollsBackCallerUpdate() {
        assertThrows(RuntimeException.class, () -> materialChange(null, "25"));
        assertQuantity("A", "10");
        assertQuantity("B", "20");
        assertTotal("30");
    }

    @Test
    void materialChangeUsesOnlyExplicitWarehouse() {
        materialChange("B", "25");
        assertQuantity("A", "10");
        assertQuantity("B", "15");
        assertTotal("25");
    }

    private void materialChange(String code, String total) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            ProjectMaterialDO before = materials.selectByIdForUpdate(10L);
            ProjectMaterialDO after = ProjectMaterialDO.builder().id(10L).unit("件").currentStock(new BigDecimal(total)).availableStock(new BigDecimal(total)).build();
            materials.updateById(after);
            unified.recordMaterialChange(before, after, ProjectStockLedgerDO.builder().materialId(10L).warehouseCode(code).changeQty(new BigDecimal(total).subtract(new BigDecimal("30"))).build());
        });
    }

    private ProjectStockAdjustReqDTO adjust(String code, String key, String quantity) {
        return ProjectStockAdjustReqDTO.builder().materialId(10L).projectId(200L).warehouseCode(code).warehouseName("不可信客户端名称").unit("件").qty(new BigDecimal(quantity)).unitPrice(BigDecimal.ONE).amount(new BigDecimal(quantity)).bizType("TEST").bizId(1L).bizItemId(1L).bizNo("DOC").idempotencyKey(key).build();
    }

    private ProjectStockMutationDTO mutation(String code, String key, String direction, String quantity, Long projectId) {
        return ProjectStockMutationDTO.builder().materialId(10L).projectId(projectId).warehouseCode(code).warehouseName("不可信客户端名称").unit("件").direction(direction).quantity(new BigDecimal(quantity)).unitPrice(BigDecimal.ONE).amount(new BigDecimal(quantity)).idempotencyKey(key).build();
    }

    private ProjectStockBatchPostReqDTO batchRequest(ProjectStockMutationDTO... mutations) {
        return ProjectStockBatchPostReqDTO.builder().requestId("BATCH").action("POST").bizType("TEST").bizId(5L).mutations(Arrays.asList(mutations)).build();
    }

    private ProjectWarehouseDO warehouse(String code) {
        return ProjectWarehouseDO.builder().id("A".equals(code) ? 1L : 2L).code(code).name("仓库" + code).status(0).build();
    }

    private void assertQuantity(String warehouse, String expected) {
        assertDecimal(expected, jdbc.queryForObject("select current_qty from project_stock_balance where material_id=10 and project_id=0 and warehouse_code=?", BigDecimal.class, warehouse));
        assertDecimal(expected, jdbc.queryForObject("select available_qty from project_stock_balance where material_id=10 and project_id=0 and warehouse_code=?", BigDecimal.class, warehouse));
    }

    private void assertTotal(String expected) {
        assertDecimal(expected, materials.selectById(10L).getCurrentStock());
        assertDecimal(expected, materials.selectById(10L).getAvailableStock());
    }

    private int ledgerCount() { return jdbc.queryForObject("select count(*) from project_stock_ledger", Integer.class); }
    private void assertDecimal(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }

    private <T> T transactional(Object target, Class<T> type) {
        ProxyFactory factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        return type.cast(factory.getProxy());
    }

    private void injectWarehouse(Object target) {
        ReflectionTestUtils.setField(target, "warehouseService", warehouses);
    }
}
