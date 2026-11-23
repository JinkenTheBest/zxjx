package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 真实H2、MyBatis Mapper及生产租户插件；不模拟Mapper，不接入生产FIFO、成本或调价。 */
class ProjectStockBatchTraceMapperTest {
    private static final String ROOT = "cn.iocoder.yudao.module.project.";
    private JdbcTemplate jdbc;
    private SqlSessionTemplate session;
    private Object service;

    @BeforeEach void setUp() throws Exception {
        // 反射仅为使缺模型的首轮红测试仍能编译并给出业务能力缺失断言。
        Class<?> serviceType = assertDoesNotThrow(() -> Class.forName(ROOT + "service.material.ProjectStockBatchTraceService"),
                "PH2-031缺少批次追溯模型及内部查询能力");
        TenantContextHolder.setTenantId(1L);
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:ph2031_" + UUID.randomUUID() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(ds);
        String createAudit = ",creator VARCHAR(64),create_time TIMESTAMP,tenant_id BIGINT NOT NULL,deleted BIT DEFAULT 0";
        String fullAudit = createAudit + ",updater VARCHAR(64),update_time TIMESTAMP";
        jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),status INT" + fullAudit + ")");
        jdbc.execute("CREATE TABLE project_operation_log(id BIGINT PRIMARY KEY,object_code VARCHAR(64),biz_id BIGINT,action_type VARCHAR(64),operator_user_id BIGINT,operate_time TIMESTAMP,after_snapshot VARCHAR(2000)" + fullAudit + ")");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'WA','同名仓',0,1),(12,'WB','同名仓',0,1),(21,'WA','同名仓',0,2)");
        jdbc.execute("CREATE TABLE project_stock_batch(id BIGINT PRIMARY KEY,source_type VARCHAR(64),source_id BIGINT,source_document_id BIGINT,purchase_plan_item_id BIGINT,stock_ledger_id BIGINT,warehouse_id BIGINT,warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),material_id BIGINT,material_code VARCHAR(64),material_name VARCHAR(200),spec_model VARCHAR(200),unit VARCHAR(32),inbound_time TIMESTAMP,inbound_qty DECIMAL(18,4),remaining_qty DECIMAL(18,4),original_unit_price DECIMAL(24,8),effective_unit_price DECIMAL(24,8),price_version INT" + fullAudit + ",UNIQUE(tenant_id,source_type,source_id),UNIQUE(tenant_id,stock_ledger_id))");
        jdbc.execute("CREATE TABLE project_stock_batch_consumption(id BIGINT PRIMARY KEY,batch_id BIGINT,stock_ledger_id BIGINT,biz_type VARCHAR(64),biz_id BIGINT,biz_item_id BIGINT,qty DECIMAL(18,4),unit_price DECIMAL(24,8),amount DECIMAL(42,12),price_version INT" + createAudit + ",UNIQUE(tenant_id,stock_ledger_id,batch_id))");
        jdbc.execute("CREATE TABLE project_stock_batch_price_revision(id BIGINT PRIMARY KEY,batch_id BIGINT,version INT,cost_adjustment_id BIGINT,before_unit_price DECIMAL(24,8),after_unit_price DECIMAL(24,8),reason VARCHAR(500)" + createAudit + ",UNIQUE(tenant_id,batch_id,version),UNIQUE(tenant_id,batch_id,cost_adjustment_id))");
        jdbc.execute("CREATE TABLE project_stock_ledger(id BIGINT PRIMARY KEY,material_id BIGINT,project_id BIGINT,biz_type VARCHAR(64),biz_no VARCHAR(64),biz_id BIGINT,biz_item_id BIGINT,direction VARCHAR(16),warehouse_code VARCHAR(64),warehouse_name VARCHAR(200),change_qty DECIMAL(18,4),before_qty DECIMAL(18,4),after_qty DECIMAL(18,4),before_available_qty DECIMAL(18,4),after_available_qty DECIMAL(18,4),quantity_scope VARCHAR(20),total_before_qty DECIMAL(18,4),total_after_qty DECIMAL(18,4),total_before_available_qty DECIMAL(18,4),total_after_available_qty DECIMAL(18,4),scope_changes VARCHAR(2000),unit_price DECIMAL(18,2),amount DECIMAL(18,2),idempotency_key VARCHAR(200),reverse_flag BIT,reverse_source_id BIGINT" + createAudit + ")");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD tax_rate DECIMAL(11,8)");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD net_unit_price DECIMAL(24,8)");
        jdbc.execute("ALTER TABLE project_stock_ledger ADD net_amount DECIMAL(42,12)");
        MybatisConfiguration config = new MybatisConfiguration();
        config.setMapUnderscoreToCamelCase(true);
        for (String suffix : Arrays.asList("", "Consumption", "PriceRevision")) {
            config.addMapper(Class.forName(ROOT + "dal.mysql.material.ProjectStockBatch" + suffix + "Mapper"));
        }
        config.addMapper(ProjectStockLedgerMapper.class);
        config.addMapper(ProjectStockBatchFactsMapper.class);
        config.addMapper(ProjectWarehouseMapper.class);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        GlobalConfig global = new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig()); factory.setGlobalConfig(global);
        session = new SqlSessionTemplate(factory.getObject());
        service = serviceType.newInstance();
        ReflectionTestUtils.setField(service, "batchMapper", mapper(""));
        ReflectionTestUtils.setField(service, "consumptionMapper", mapper("Consumption"));
        ReflectionTestUtils.setField(service, "priceRevisionMapper", mapper("PriceRevision"));
        ReflectionTestUtils.setField(service, "factsMapper", session.getMapper(ProjectStockBatchFactsMapper.class));
        ReflectionTestUtils.setField(service, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        batch(101, 1, 11, "WA", 501, 901, "20", "0", "1.50000000", ProjectBizTypeConstants.PURCHASE_INBOUND);
        batch(102, 1, 11, "WA", 502, 902, "30", "20", "3.00000000", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(801, 1, "WA", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "-30");
        consumption(201, 1, 101, 801, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "20", "1.5");
        consumption(202, 1, 102, 801, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "10", "3");
    }

    @AfterEach void tearDown() {
        TenantContextHolder.clear();
        if (jdbc != null) jdbc.execute("DROP ALL OBJECTS");
    }

    @Test void factsLedgerRetainsTheOriginalTaxSnapshot() {
        ProjectStockBatchFactsMapper facts = session.getMapper(ProjectStockBatchFactsMapper.class);
        assertNull(facts.selectLedger(1L, 801L).getTaxRate());
        jdbc.update("UPDATE project_stock_ledger SET tax_rate=0 WHERE id=801");
        decimal("0", facts.selectLedger(1L, 801L).getTaxRate());
        jdbc.update("UPDATE project_stock_ledger SET tax_rate=13, net_unit_price=0.88495575, net_amount=26.5486725 WHERE id=801");
        ProjectStockLedgerDO row = facts.selectLedger(1L, 801L);
        decimal("13", row.getTaxRate());
        decimal("0.88495575", row.getNetUnitPrice());
        decimal("26.5486725", row.getNetAmount());
        assertNull(facts.selectLedger(2L, 801L));
    }

    @Test void oneLineRetainsTwentyPlusTenAndExistingCostSource() throws Exception {
        List<?> traces = line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711);
        assertEquals(2, traces.size());
        Object first = rows(traces.get(0), "consumptions").get(0);
        Object second = rows(traces.get(1), "consumptions").get(0);
        decimal("20", get(first, "qty")); decimal("10", get(second, "qty"));
        decimal("30", get(first, "amount")); decimal("30", get(second, "amount"));
        assertEquals(101L, get(first, "batchId")); assertEquals(102L, get(second, "batchId"));
        for (Object consumption : Arrays.asList(first, second)) {
            assertEquals(ProjectBizTypeConstants.MATERIAL_REQUISITION, get(consumption, "bizType"));
            assertEquals(701L, get(consumption, "bizId")); assertEquals(711L, get(consumption, "bizItemId"));
            assertEquals(801L, get(consumption, "stockLedgerId"));
        }
        decimal("20", get(get(traces.get(1), "batch"), "remainingQty"));
    }

    @Test void sameNamesInOtherWarehouseNeverJoin() throws Exception {
        batch(103, 1, 12, "WB", 503, 903, "50", "40", "99", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(802, 1, "WB", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 712, "-10");
        consumption(203, 1, 103, 802, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 712, "10", "99");
        assertEquals(2, line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711).size());
        assertEquals(0, line(12, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711).size());
        assertEquals(1, line(12, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 712).size());
    }

    @Test void tenantPluginAppliesToAllThreeRealMappersAndTrace() throws Exception {
        batch(104, 2, 21, "WA", 501, 904, "20", "19", "2", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(804, 2, "WA", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "-1");
        consumption(204, 2, 104, 804, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "1", "2");
        revision(304, 2, 104, 1, 990, "2", "3");
        assertNull(mapper("").selectById(104L)); assertNull(mapper("Consumption").selectById(204L));
        assertNull(mapper("PriceRevision").selectById(304L));
        assertEquals(2, line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711).size());
        TenantContextHolder.setTenantId(2L);
        List<?> traces = line(21, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711);
        assertEquals(1, traces.size()); assertEquals(104L, get(get(traces.get(0), "batch"), "id"));
    }

    @Test void originalConsumptionSurvivesEffectivePriceAndVersionFacts() throws Exception {
        revision(301, 1, 101, 1, 991, "1.5", "2");
        jdbc.update("UPDATE project_stock_batch SET effective_unit_price=2,price_version=1 WHERE id=101");
        Object trace = call("traceBatch", 11L, 101L);
        Object batch = get(trace, "batch"); Object use = rows(trace, "consumptions").get(0);
        decimal("1.5", get(batch, "originalUnitPrice")); decimal("2", get(batch, "effectiveUnitPrice"));
        assertEquals(1, get(batch, "priceVersion")); decimal("1.5", get(use, "unitPrice"));
        decimal("30", get(use, "amount")); assertEquals(0, get(use, "priceVersion"));
        assertEquals(991L, get(rows(trace, "priceRevisions").get(0), "costAdjustmentId"));
        assertEquals(1, rows(call("traceSource", 11L, ProjectBizTypeConstants.PURCHASE_INBOUND, 501L), "consumptions").size());
    }

    @Test void sourceAndPurchasePlanItemUseStableIds() throws Exception {
        List<?> matches = (List<?>) call("tracePurchasePlanItem", 11L, 601L);
        assertEquals(1, matches.size()); assertEquals(101L, get(get(matches.get(0), "batch"), "id"));
        assertTrue(((List<?>) call("tracePurchasePlanItem", 12L, 601L)).isEmpty());
        Object trace = call("traceSource", 11L, ProjectBizTypeConstants.PURCHASE_INBOUND, 502L);
        assertEquals(102L, get(get(trace, "batch"), "id"));
    }

    @Test void costAdjustmentFindsAffectedConsumptionWithinWarehouseAndTenant() throws Exception {
        revision(301, 1, 101, 1, 991, "1.5", "2");
        batch(103, 1, 12, "WB", 503, 903, "20", "19", "3", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(803, 1, "WB", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 703, 713, "-1");
        consumption(203, 1, 103, 803, ProjectBizTypeConstants.MATERIAL_REQUISITION, 703, 713, "1", "3");
        revision(303, 1, 103, 1, 991, "3", "4");
        batch(104, 2, 21, "WA", 501, 904, "20", "19", "2", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(804, 2, "WA", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 704, 714, "-1");
        consumption(204, 2, 104, 804, ProjectBizTypeConstants.MATERIAL_REQUISITION, 704, 714, "1", "2");
        revision(304, 2, 104, 1, 991, "2", "3");
        List<?> traces = (List<?>) assertDoesNotThrow(() -> call("traceCostAdjustment", 11L, 991L),
                "PH2-031缺少从真实成本调整单反查受影响耗用的能力");
        assertEquals(1, traces.size());
        assertEquals(101L, get(get(traces.get(0), "batch"), "id"));
        assertEquals(701L, get(rows(traces.get(0), "consumptions").get(0), "bizId"));
        traces = (List<?>) call("traceCostAdjustment", 12L, 991L);
        assertEquals(1, traces.size()); assertEquals(103L, get(get(traces.get(0), "batch"), "id"));
        TenantContextHolder.setTenantId(2L);
        traces = (List<?>) call("traceCostAdjustment", 21L, 991L);
        assertEquals(1, traces.size()); assertEquals(104L, get(get(traces.get(0), "batch"), "id"));
        assertTrue(((List<?>) call("traceCostAdjustment", 21L, 999L)).isEmpty());
    }

    @Test void forgedBatchWarehouseIdFailsBeforeBusinessWarehouseFiltering() {
        jdbc.update("UPDATE project_stock_batch SET warehouse_id=12 WHERE id=101");
        failure("仓库编号与仓编码", () -> line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711));
    }

    @Test void explicitTenantScopeRemainsWhenCallerIgnoresTenantPlugin() throws Exception {
        batch(104, 2, 21, "WA", 501, 904, "20", "19", "2", ProjectBizTypeConstants.PURCHASE_INBOUND);
        ledger(804, 2, "WA", 71, "out", ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "-1");
        consumption(204, 2, 104, 804, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711, "1", "2");
        TenantContextHolder.setIgnore(true);
        assertEquals(2, line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711).size());
        failure("批次不存在", () -> call("traceBatch", 11L, 104L));
    }

    @Test void logicalDeletionAppliesToConsumptionAndRevisionMappers() throws Exception {
        revision(301, 1, 101, 1, 991, "1.5", "2");
        jdbc.update("UPDATE project_stock_batch_consumption SET deleted=1 WHERE id=201");
        jdbc.update("UPDATE project_stock_batch_price_revision SET deleted=1 WHERE id=301");
        Object trace = call("traceBatch", 11L, 101L);
        assertTrue(rows(trace, "consumptions").isEmpty()); assertTrue(rows(trace, "priceRevisions").isEmpty());
        assertNull(mapper("Consumption").selectById(201L)); assertNull(mapper("PriceRevision").selectById(301L));
    }

    @Test void initializationKeepsIndependentConfirmationSource() throws Exception {
        batch(105, 1, 11, "WA", 505, 905, "4", "4", "1.23456789", "stock_initialization");
        // 真实初始化写入使用大写流水类型，来源和来源主单都是真实确认记录ID。
        jdbc.update("UPDATE project_stock_batch SET source_document_id=505 WHERE id=105");
        jdbc.update("UPDATE project_stock_ledger SET biz_type='STOCK_INITIALIZATION',biz_id=505 WHERE id=905");
        jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,action_type,operator_user_id,operate_time,after_snapshot,tenant_id) VALUES(505,'project_stock_initialization',71,'stock_initialization_confirm',30,'2026-09-05 08:00:00',?,1)",
                "{\"warehouseId\":\"11\",\"warehouseCode\":\"WA\",\"materialId\":\"71\",\"quantity\":\"4\",\"unitPrice\":\"1.23456789\"}");
        Object fact = get(call("traceSource", 11L, "stock_initialization", 505L), "batch");
        assertEquals("stock_initialization", get(fact, "sourceType")); assertEquals(505L, get(fact, "sourceId"));
        assertNull(get(fact, "purchasePlanItemId")); decimal("1.23456789", get(fact, "originalUnitPrice"));
    }

    @Test void productOutboundRetainsItsBusinessKeyWithoutInventingCostSource() throws Exception {
        ledger(805, 1, "WA", 71, "out", ProjectBizTypeConstants.PRODUCT_OUTBOUND, 705, 715, "-1");
        consumption(205, 1, 102, 805, ProjectBizTypeConstants.PRODUCT_OUTBOUND, 705, 715, "1", "3");
        Object use = rows(line(11, ProjectBizTypeConstants.PRODUCT_OUTBOUND, 705, 715).get(0), "consumptions").get(0);
        assertEquals(ProjectBizTypeConstants.PRODUCT_OUTBOUND, get(use, "bizType")); assertEquals(705L, get(use, "bizId"));
    }

    @Test void eightDigitPriceAndTwelveDigitProductRoundTripThroughMappers() throws Exception {
        consumption(206, 1, 102, 806, ProjectBizTypeConstants.PRODUCT_OUTBOUND, 706, 716, "3.0001", "1.23456789");
        Object fact = mapper("Consumption").selectById(206L);
        decimal("1.23456789", get(fact, "unitPrice")); decimal("3.703827126789", get(fact, "amount"));
        assertEquals(12, ((BigDecimal) get(fact, "amount")).scale());
    }

    @Test void crossWarehouseConsumptionLinkFailsInsteadOfBeingFiltered() {
        jdbc.update("UPDATE project_stock_ledger SET warehouse_code='WB' WHERE id=801");
        failure("仓库或物料", () -> line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711));
    }
    @Test void crossMaterialConsumptionLinkFails() {
        jdbc.update("UPDATE project_stock_ledger SET material_id=72 WHERE id=801");
        failure("仓库或物料", () -> call("traceBatch", 11L, 101L));
    }
    @Test void crossTenantConsumptionTargetFailsWithoutLeakingIt() {
        jdbc.update("UPDATE project_stock_ledger SET tenant_id=2 WHERE id=801");
        failure("出库流水", () -> call("traceBatch", 11L, 101L));
    }
    @Test void mismatchedBusinessLineFails() {
        jdbc.update("UPDATE project_stock_ledger SET biz_item_id=999 WHERE id=801");
        failure("业务单或明细", () -> line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711));
    }
    @Test void inboundSourceMismatchFails() {
        jdbc.update("UPDATE project_stock_ledger SET biz_item_id=999 WHERE id=901");
        failure("入库来源", () -> call("traceSource", 11L, ProjectBizTypeConstants.PURCHASE_INBOUND, 501L));
    }
    @Test void logicalDeletedBatchAndLedgerCannotReturnPartialTrace() {
        jdbc.update("UPDATE project_stock_batch SET deleted=1 WHERE id=101");
        failure("批次不存在", () -> line(11, ProjectBizTypeConstants.MATERIAL_REQUISITION, 701, 711));
        assertNull(mapperUnchecked("").selectById(101L));
    }
    @Test void missingTenantAndWarehouseAreExplicitChineseFailures() {
        TenantContextHolder.clear(); failure("租户", () -> call("traceBatch", 11L, 101L));
        TenantContextHolder.setTenantId(1L); failure("仓库", () -> call("traceBatch", 21L, 101L));
    }
    @Test void missingPricesAreNotReplacedByDefaultZero() {
        jdbc.update("UPDATE project_stock_batch_consumption SET unit_price=NULL WHERE id=201");
        failure("价格", () -> call("traceBatch", 11L, 101L));
    }
    @Test void databaseReadErrorHasBusinessNode() {
        jdbc.execute("DROP TABLE project_stock_batch_price_revision");
        failure("批次追溯查询失败", () -> call("traceBatch", 11L, 101L));
    }

    private void batch(long id, long tenant, long warehouse, String code, long source, long ledger,
                       String qty, String remaining, String price, String type) throws Exception {
        Object fact = entity("", "id", id, "sourceType", type, "sourceId", source, "sourceDocumentId", source + 1000,
                "purchasePlanItemId", ProjectBizTypeConstants.PURCHASE_INBOUND.equals(type) ? source + 100 : null,
                "stockLedgerId", ledger, "warehouseId", warehouse, "warehouseCode", code, "warehouseName", "同名仓",
                "materialId", 71L, "materialCode", "M71", "materialName", "同名料", "specModel", "规格", "unit", "件",
                "inboundTime", LocalDateTime.of(2026, 9, (int) (id - 100), 8, 0), "inboundQty", new BigDecimal(qty),
                "remainingQty", new BigDecimal(remaining), "originalUnitPrice", new BigDecimal(price),
                "effectiveUnitPrice", new BigDecimal(price), "priceVersion", 0, "tenantId", tenant, "deleted", false);
        assertEquals(1, mapper("").insert(fact));
        ledger(ledger, tenant, code, 71, "in", type, source + 1000, source, qty);
    }
    private void consumption(long id, long tenant, long batch, long ledger, String type, long biz, long item,
                             String qty, String price) throws Exception {
        assertEquals(1, mapper("Consumption").insert(entity("Consumption", "id", id, "tenantId", tenant,
                "batchId", batch, "stockLedgerId", ledger, "bizType", type, "bizId", biz, "bizItemId", item,
                "qty", new BigDecimal(qty), "unitPrice", new BigDecimal(price),
                "amount", new BigDecimal(qty).multiply(new BigDecimal(price)), "priceVersion", 0, "deleted", false)));
    }
    private void revision(long id, long tenant, long batch, int version, long adjustment, String before, String after) throws Exception {
        assertEquals(1, mapper("PriceRevision").insert(entity("PriceRevision", "id", id, "tenantId", tenant,
                "batchId", batch, "version", version, "costAdjustmentId", adjustment, "beforeUnitPrice", new BigDecimal(before),
                "afterUnitPrice", new BigDecimal(after), "reason", "正式价格确认", "deleted", false)));
    }
    private void ledger(long id, long tenant, String warehouse, long material, String direction, String type,
                        long biz, long item, String qty) {
        jdbc.update("INSERT INTO project_stock_ledger(id,tenant_id,warehouse_code,material_id,direction,biz_type,biz_id,biz_item_id,change_qty,reverse_flag) VALUES(?,?,?,?,?,?,?,?,?,0)",
                id, tenant, warehouse, material, direction, type, biz, item, qty);
    }
    private Object entity(String suffix, Object... fields) throws Exception {
        Object object = Class.forName(ROOT + "dal.dataobject.material.ProjectStockBatch" + suffix + "DO").newInstance();
        BeanWrapperImpl wrapper = new BeanWrapperImpl(object);
        for (int i = 0; i < fields.length; i += 2) wrapper.setPropertyValue((String) fields[i], fields[i + 1]);
        return object;
    }
    @SuppressWarnings("unchecked") private BaseMapper<Object> mapper(String suffix) throws Exception {
        return (BaseMapper<Object>) session.getMapper(Class.forName(ROOT + "dal.mysql.material.ProjectStockBatch" + suffix + "Mapper"));
    }
    private BaseMapper<Object> mapperUnchecked(String suffix) {
        try { return mapper(suffix); } catch (Exception error) { throw new AssertionError(error); }
    }
    private Object call(String name, Object... args) throws Exception {
        Class<?>[] types = Arrays.stream(args).map(Object::getClass).toArray(Class<?>[]::new);
        Method method = service.getClass().getMethod(name, types);
        try { return method.invoke(service, args); }
        catch (InvocationTargetException error) {
            if (error.getCause() instanceof Exception) throw (Exception) error.getCause();
            throw error;
        }
    }
    private List<?> line(long warehouse, String type, long biz, long item) throws Exception {
        return (List<?>) call("traceBusinessLine", warehouse, type, biz, item);
    }
    private Object get(Object object, String field) { return new BeanWrapperImpl(object).getPropertyValue(field); }
    private List<?> rows(Object object, String field) { return (List<?>) get(object, field); }
    private void decimal(String expected, Object actual) {
        assertNotNull(actual); assertEquals(0, new BigDecimal(expected).compareTo((BigDecimal) actual));
    }
    private void failure(String reason, org.junit.jupiter.api.function.Executable action) {
        ServiceException error = assertThrows(ServiceException.class, action);
        assertTrue(error.getMessage().startsWith("批次追溯查询失败"), error.getMessage());
        assertTrue(error.getMessage().contains(reason), error.getMessage());
    }
}
