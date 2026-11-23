package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import cn.iocoder.yudao.module.project.integration.ProjectProductInboundBatchMySqlSupport;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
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
import javax.sql.DataSource;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;
import static org.mockito.Mockito.*;

/** 验收入库真实业务、Mapper、目录、库存及事务；履约容量/日志作为外部依赖替身。 */
class ProjectProductInboundWarehouseTest {
    private JdbcTemplate jdbc;
    private DataSourceTransactionManager tx;
    private ProjectProductInboundService service;
    private ProjectStockBalanceService stockService;
    private ProjectFulfillmentProgressService fulfillment;
    private ProjectCustomIndexService indexes;

    @BeforeEach void setup() throws Exception {
        TenantContextHolder.setTenantId(1L);
        LoginUser user = new LoginUser(); user.setId(7L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        DataSource ds = ProjectProductInboundBatchMySqlSupport.legacyDocumentDataSource();
        jdbc = new JdbcTemplate(ds);
        String audit = ",creator varchar(64),updater varchar(64),create_time timestamp,update_time timestamp,deleted bit default 0,tenant_id bigint default 1";
        jdbc.execute("create table project_warehouse(id bigint primary key,code varchar(64),name varchar(200),status int" + audit + ")");
        jdbc.execute("create table project_material(id bigint primary key,material_code varchar(64),material_name varchar(200),spec_model varchar(200),unit varchar(20),safe_stock decimal(18,4),max_stock decimal(18,4),current_stock decimal(18,4),available_stock decimal(18,4),reference_price decimal(18,2),tax_rate decimal(11,8),net_reference_price decimal(24,8),warning_level varchar(32),status int,custom_data varchar(2000)" + audit + ")");
        jdbc.execute("create table project_stock_balance(id bigint auto_increment primary key,material_id bigint,project_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),current_qty decimal(18,4),available_qty decimal(18,4),locked_qty decimal(18,4),unit varchar(20),version int,remark varchar(255)" + audit + ",unique(tenant_id,material_id,project_id,warehouse_code,deleted))");
        jdbc.execute("create table project_stock_ledger(id bigint auto_increment primary key,material_id bigint,project_id bigint,biz_type varchar(64),biz_no varchar(64),biz_id bigint,biz_item_id bigint,direction varchar(16),warehouse_code varchar(64),warehouse_name varchar(200),change_qty decimal(18,4),before_qty decimal(18,4),after_qty decimal(18,4),before_available_qty decimal(18,4),after_available_qty decimal(18,4),quantity_scope varchar(16),total_before_qty decimal(18,4),total_after_qty decimal(18,4),total_before_available_qty decimal(18,4),total_after_available_qty decimal(18,4),scope_changes varchar(4000),unit_price decimal(18,2),amount decimal(18,2),tax_rate decimal(11,8),net_unit_price decimal(24,8),net_amount decimal(42,12),idempotency_key varchar(128) unique,reverse_flag bit,reverse_source_id bigint,creator varchar(64),create_time timestamp,deleted bit default 0,tenant_id bigint default 1)");
        jdbc.execute("create table project_product_inbound(id bigint auto_increment primary key,inbound_no varchar(64),project_id bigint,delivery_unit varchar(200),inbound_date date,warehouse_code varchar(64),warehouse_name varchar(200),total_qty decimal(18,4),status varchar(32),confirm_user_id bigint,confirm_time timestamp,reversed bit,reverse_source_id bigint,reverse_reason varchar(500),idempotency_key varchar(128),custom_data varchar(2000),remark varchar(500)" + audit + ")");
        jdbc.execute("create table project_product_inbound_item(id bigint auto_increment primary key,inbound_id bigint,acceptance_record_id bigint,material_id bigint,warehouse_id bigint,warehouse_code varchar(64),warehouse_name varchar(200),product_name varchar(200),spec_model varchar(200),unit varchar(20),qty decimal(18,4),unit_price decimal(18,2),amount decimal(18,2),tax_rate decimal(11,8),net_unit_price decimal(24,8),net_amount decimal(38,8),remark varchar(500),deleted bit default 0,tenant_id bigint default 1)");
        String schema = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("db/schema.sql")), java.nio.charset.StandardCharsets.UTF_8);
        java.util.regex.Matcher batchDdl = java.util.regex.Pattern.compile("CREATE TABLE IF NOT EXISTS project_stock_batch \\([\\s\\S]+?;").matcher(schema);
        assertTrue(batchDdl.find()); jdbc.execute(batchDdl.group());
        MybatisConfiguration config = new MybatisConfiguration();
        GlobalConfig global = new GlobalConfig();
        global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config, global);
        for (Class<?> mapper : Arrays.asList(ProjectWarehouseMapper.class, ProjectMaterialMapper.class, ProjectStockBalanceMapper.class,
                ProjectStockLedgerMapper.class, ProjectProductInboundMapper.class, ProjectProductInboundItemMapper.class,
                ProjectStockBatchMapper.class, ProjectStockFifoMapper.class, ProjectStockInboundBatchMapper.class)) config.addMapper(mapper);
        MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
        plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds); factory.setConfiguration(config); factory.setPlugins(plugins);
        factory.setGlobalConfig(global);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        ProjectMaterialMapper materials = session.getMapper(ProjectMaterialMapper.class);
        ProjectStockBalanceMapper balances = session.getMapper(ProjectStockBalanceMapper.class);
        ProjectWarehouseServiceImpl warehouses = new ProjectWarehouseServiceImpl();
        ReflectionTestUtils.setField(warehouses, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        tx = new DataSourceTransactionManager(ds);
        ProjectUnifiedStockService unified = new ProjectUnifiedStockService();
        ReflectionTestUtils.setField(unified, "materialMapper", materials);
        ReflectionTestUtils.setField(unified, "balanceMapper", balances);
        ReflectionTestUtils.setField(unified, "warehouseService", warehouses);
        ProjectStockBalanceServiceImpl stock = new ProjectStockBalanceServiceImpl();
        ReflectionTestUtils.setField(stock, "projectStockBalanceMapper", balances);
        ReflectionTestUtils.setField(stock, "projectStockLedgerMapper", session.getMapper(ProjectStockLedgerMapper.class));
        ReflectionTestUtils.setField(stock, "unifiedStockService", proxy(unified));
        ReflectionTestUtils.setField(stock, "warehouseService", warehouses);
        ReflectionTestUtils.setField(stock, "applicationEventPublisher", mock(ApplicationEventPublisher.class));
        ProjectProductInboundServiceImpl inbound = new ProjectProductInboundServiceImpl();
        ReflectionTestUtils.setField(inbound, "projectProductInboundMapper", session.getMapper(ProjectProductInboundMapper.class));
        ReflectionTestUtils.setField(inbound, "projectProductInboundItemMapper", session.getMapper(ProjectProductInboundItemMapper.class));
        ReflectionTestUtils.setField(inbound, "projectMaterialMapper", materials);
        stockService = proxy(stock);
        ReflectionTestUtils.setField(inbound, "projectStockBalanceService", stockService);
        ProjectStockInboundBatchService batchService = new ProjectStockInboundBatchService();
        ReflectionTestUtils.setField(batchService, "sourceMapper", session.getMapper(ProjectStockInboundBatchMapper.class));
        ReflectionTestUtils.setField(batchService, "batchMapper", session.getMapper(ProjectStockBatchMapper.class));
        ReflectionTestUtils.setField(batchService, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        ReflectionTestUtils.setField(batchService, "warehouseService", warehouses);
        ReflectionTestUtils.setField(batchService, "unifiedStockService", proxy(unified));
        ReflectionTestUtils.setField(inbound, "inboundBatchService", proxy(batchService));
        fulfillment = mock(ProjectFulfillmentProgressService.class);
        ReflectionTestUtils.setField(inbound, "projectFulfillmentProgressService", fulfillment);
        indexes = mock(ProjectCustomIndexService.class);
        ReflectionTestUtils.setField(inbound, "projectCustomIndexService", indexes);
        ReflectionTestUtils.setField(inbound, "projectOperationLogService", mock(ProjectOperationLogService.class));
        if (org.springframework.util.ReflectionUtils.findField(inbound.getClass(), "warehouseService") != null)
            ReflectionTestUtils.setField(inbound, "warehouseService", warehouses);
        service = proxy(inbound);
        jdbc.update("insert into project_warehouse(id,code,name,status,tenant_id) values(11,'A','物料库',0,1),(12,'B','成品库',0,1),(13,'C','停用库',1,1),(14,'D','外租户',0,2)");
        jdbc.update("insert into project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price) values(20,'M20','物料','件',30,30,5)");
        jdbc.update("insert into project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,locked_qty,unit,version) values(20,0,'A','物料库',10,10,0,'件',1),(20,0,'B','成品库',20,20,0,'件',1)");
    }

    @AfterEach void cleanup() throws Exception {
        TenantContextHolder.clear(); SecurityContextHolder.clearContext();
        if (jdbc != null) ProjectProductInboundBatchMySqlSupport.cleanLegacyDocumentDatabase(jdbc);
    }

    @Test void createStoresCurrentWarehouseAndIgnoresClientHeader() {
        Long id = service.createProductInbound(request(11L, 11L));
        assertNull(service.getProductInbound(id).getWarehouseCode());
        assertNull(service.getProductInbound(id).getWarehouseName());
        List<ProjectProductInboundItemDO> items = service.getProductInboundItemList(id);
        assertEquals(2, items.size());
        assertEquals(Collections.singleton("A"), items.stream().map(ProjectProductInboundItemDO::getWarehouseCode).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Collections.singleton("物料库"), items.stream().map(ProjectProductInboundItemDO::getWarehouseName).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, items.stream().map(ProjectProductInboundItemDO::getId).distinct().count());
        assertStock("10", "20", "30", 0);
    }

    @Test void updateChangesRowsAndActuallyClearsLegacyHeader() {
        Long id = service.createProductInbound(request(11L, 11L));
        jdbc.update("update project_product_inbound set warehouse_code='legacy',warehouse_name='旧主单仓' where id=?", id);
        ProjectProductInboundSaveReqVO edit = request(11L, 11L); edit.setId(id);
        service.updateProductInbound(edit);
        assertNull(jdbc.queryForObject("select warehouse_code from project_product_inbound where id=?", String.class, id));
        assertNull(jdbc.queryForObject("select warehouse_name from project_product_inbound where id=?", String.class, id));
        assertEquals(11L, jdbc.queryForObject("select warehouse_id from project_product_inbound_item where inbound_id=? and remark='first' and deleted=0", Long.class, id));
    }

    @ParameterizedTest @NullSource @ValueSource(longs = {0, -1, 13, 14, 99})
    void invalidSecondWarehouseCannotPersistPartialDraft(Long warehouse) {
        ServiceException error = assertThrows(ServiceException.class, () -> service.createProductInbound(request(11L, warehouse)));
        assertTrue(error.getMessage().contains("仓库"));
        assertEquals(0, count("project_product_inbound")); assertEquals(0, count("project_product_inbound_item"));
        assertStock("10", "20", "30", 0);
    }

    @Test void confirmOnlySelectedRowsAndRepeatedConfirmDoesNotPostAgain() {
        Long id = service.createProductInbound(request(11L, 11L));
        service.confirmProductInbound(id, 7L); service.confirmProductInbound(id, 7L);
        assertStock("15", "20", "35", 2);
        assertEquals("confirmed", service.getProductInbound(id).getStatus());
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger where project_id=200", Integer.class));
    }

    @Test void disabledWarehouseAtConfirmStopsBeforeAnyPosting() {
        Long id = service.createProductInbound(request(11L, 11L));
        jdbc.update("update project_warehouse set status=1 where id=11");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductInbound(id, 7L)).getMessage().contains("已停用"));
        assertStock("10", "20", "30", 0); assertEquals("draft", service.getProductInbound(id).getStatus());
    }

    @Test void inconsistentStoredWarehouseCodeFailsInsteadOfSwitchingWarehouse() {
        Long id = service.createProductInbound(request(11L, 11L));
        jdbc.update("update project_product_inbound_item set warehouse_code='B' where warehouse_id=11");
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductInbound(id, 7L)).getMessage().contains("不一致"));
        assertStock("10", "20", "30", 0);
    }

    @Test void failureAfterStockRowsRollsBackAllBalancesLedgersAndStatus() {
        Long id = service.createProductInbound(request(11L, 11L));
        doAnswer(call -> { assertStock("15", "20", "35", 2); throw new IllegalStateException("履约结果保存失败"); })
                .when(fulfillment).reconcileAfterInbound(200L, 7L);
        assertThrows(IllegalStateException.class, () -> service.confirmProductInbound(id, 7L));
        assertStock("10", "20", "30", 0); assertEquals("draft", service.getProductInbound(id).getStatus());
    }

    @Test void failedEditAfterRowWritesRestoresOriginalDocumentAndItems() {
        Long id = service.createProductInbound(request(11L, 11L));
        jdbc.update("update project_product_inbound set warehouse_code='A',warehouse_name='原头仓' where id=?", id);
        List<Map<String, Object>> beforeDoc = jdbc.queryForList("select * from project_product_inbound order by id");
        List<Map<String, Object>> beforeItems = jdbc.queryForList("select * from project_product_inbound_item order by id");
        doAnswer(call -> {
            assertNull(jdbc.queryForObject("select warehouse_code from project_product_inbound where id=?", String.class, id));
            assertDecimal("11", jdbc.queryForObject("select sum(qty) from project_product_inbound_item where deleted=0", BigDecimal.class));
            throw new IllegalStateException("入库索引保存失败");
        }).when(indexes).refreshIndex(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(id), org.mockito.ArgumentMatchers.any());
        ProjectProductInboundSaveReqVO edit = request(11L, 11L); edit.setId(id); edit.getItems().get(0).setQty(new BigDecimal("8"));
        assertThrows(IllegalStateException.class, () -> service.updateProductInbound(edit));
        assertEquals(beforeDoc, jdbc.queryForList("select * from project_product_inbound order by id"));
        assertEquals(beforeItems, jdbc.queryForList("select * from project_product_inbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @ValueSource(ints = {1, 2})
    void reverseRechecksAvailabilityAndTenantBeforeAnyStockChanges(int invalidState) {
        Long id = service.createProductInbound(request(11L, 11L)); service.confirmProductInbound(id, 7L);
        jdbc.update(invalidState == 1 ? "update project_warehouse set status=1 where id=11" : "update project_warehouse set tenant_id=2 where id=11");
        ServiceException error = assertThrows(ServiceException.class, () -> service.reverseProductInbound(id, 7L, "原单录错"));
        assertTrue(error.getMessage().contains(invalidState == 1 ? "已停用" : "不属于当前租户"));
        assertStock("15", "20", "35", 2); assertEquals("confirmed", service.getProductInbound(id).getStatus());
    }

    @Test void reverseUsesEachOriginalWarehouseAndLinksOriginalLedger() {
        Long id = service.createProductInbound(request(11L, 11L)); service.confirmProductInbound(id, 7L);
        service.reverseProductInbound(id, 7L, "原单数量有误");
        assertStock("10", "20", "30", 4);
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and r.warehouse_code=s.warehouse_code and r.biz_item_id=s.biz_item_id", Integer.class));
        assertThrows(ServiceException.class, () -> service.reverseProductInbound(id, 7L, "重试"));
        assertStock("10", "20", "30", 4);
    }

    @ParameterizedTest @NullSource @ValueSource(strings = {"", " ", "abc", "11.0", "9223372036854775808", "0", "-1", "13", "14", "99"})
    void invalidCurrentWarehouseCannotCreateOrEditDraft(String currentWarehouse) {
        int expectedCode = "13".equals(currentWarehouse) ? WAREHOUSE_DISABLED.getCode()
                : "14".equals(currentWarehouse) || "99".equals(currentWarehouse) ? WAREHOUSE_NOT_EXISTS.getCode()
                : WAREHOUSE_PARAMETER_INVALID.getCode();
        Long id = service.createProductInbound(request(11L, 11L));
        List<Map<String, Object>> originalDoc = jdbc.queryForList("select * from project_product_inbound order by id");
        List<Map<String, Object>> originalItems = jdbc.queryForList("select * from project_product_inbound_item order by id");
        ProjectProductInboundSaveReqVO req = request(11L, 11L); req.setInboundNo("RK-INVALID"); req.setWarehouseId(currentWarehouse);
        ServiceException createError = assertThrows(ServiceException.class, () -> service.createProductInbound(req));
        assertEquals(expectedCode, createError.getCode()); assertTrue(createError.getMessage().contains("验收入库"));
        req.setId(id); req.setInboundNo("RK-TEST");
        ServiceException editError = assertThrows(ServiceException.class, () -> service.updateProductInbound(req));
        assertEquals(expectedCode, editError.getCode()); assertTrue(editError.getMessage().contains("验收入库"));
        assertEquals(originalDoc, jdbc.queryForList("select * from project_product_inbound order by id"));
        assertEquals(originalItems, jdbc.queryForList("select * from project_product_inbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @ParameterizedTest @ValueSource(longs = {11, 12})
    void currentWarehouseRejectsMixedOrAllForeignRows(Long firstWarehouse) {
        ServiceException error = assertThrows(ServiceException.class, () -> service.createProductInbound(request(firstWarehouse, 12L)));
        assertTrue(error.getMessage().contains("仓库"));
        assertEquals(0, count("project_product_inbound")); assertEquals(0, count("project_product_inbound_item"));
    }

    @Test void editCannotRebindExistingDocumentToAnotherCurrentWarehouse() {
        Long id = service.createProductInbound(request(11L, 11L));
        List<Map<String, Object>> original = jdbc.queryForList("select * from project_product_inbound_item order by id");
        ProjectProductInboundSaveReqVO edit = request(12L, 12L); edit.setWarehouseId("12"); edit.setId(id);
        assertTrue(assertThrows(ServiceException.class, () -> service.updateProductInbound(edit)).getMessage().contains("仓库"));
        assertEquals(original, jdbc.queryForList("select * from project_product_inbound_item order by id"));
        assertStock("10", "20", "30", 0);
    }

    @Test void historicalMixedDocumentCannotBeEditedOrConfirmed() {
        Long id = service.createProductInbound(request(11L, 11L));
        jdbc.update("update project_product_inbound_item set warehouse_id=12,warehouse_code='B',warehouse_name='成品库' where remark='second'");
        List<Map<String, Object>> original = jdbc.queryForList("select * from project_product_inbound_item order by id");
        ProjectProductInboundSaveReqVO edit = request(11L, 11L); edit.setId(id);
        assertTrue(assertThrows(ServiceException.class, () -> service.updateProductInbound(edit)).getMessage().contains("仓库"));
        assertTrue(assertThrows(ServiceException.class, () -> service.confirmProductInbound(id, 7L)).getMessage().contains("仓库"));
        assertEquals(original, jdbc.queryForList("select * from project_product_inbound_item order by id"));
        assertEquals("draft", service.getProductInbound(id).getStatus()); assertStock("10", "20", "30", 0);
    }

    @Test void separateWarehouseDocumentsPostAndReverseIndependently() {
        Long first = service.createProductInbound(request(11L, 11L));
        ProjectProductInboundSaveReqVO secondReq = request(12L, 12L); secondReq.setWarehouseId("12"); secondReq.setInboundNo("RK-B");
        Long second = service.createProductInbound(secondReq);
        service.confirmProductInbound(first, 7L); assertStock("15", "20", "35", 2);
        service.confirmProductInbound(second, 7L); assertStock("15", "25", "40", 4);
        service.reverseProductInbound(second, 7L, "撤销成品库入库"); assertStock("15", "20", "35", 6);
        service.reverseProductInbound(first, 7L, "撤销物料库入库"); assertStock("10", "20", "30", 8);
    }

    @Test void historicalConfirmedMixedDocumentCanReverseOriginalWarehouseRows() {
        Long id = service.createProductInbound(request(11L, 11L));
        // 仅构造旧规则已确认事实；新规则不能确认这种混仓草稿。
        jdbc.update("update project_product_inbound_item set warehouse_id=12,warehouse_code='B',warehouse_name='成品库' where remark='second'");
        new TransactionTemplate(tx).execute(status -> {
            for (ProjectProductInboundItemDO item : service.getProductInboundItemList(id)) {
                stockService.increaseStock(ProjectStockAdjustReqDTO.builder().materialId(item.getMaterialId())
                        .projectId(200L).bizType(ProjectBizTypeConstants.PRODUCT_INBOUND).bizNo("RK-TEST")
                        .bizId(id).bizItemId(item.getId()).warehouseCode(item.getWarehouseCode())
                        .warehouseName(item.getWarehouseName()).unit(item.getUnit()).qty(item.getQty())
                        .unitPrice(item.getUnitPrice()).amount(item.getAmount())
                        .idempotencyKey(ProjectBizTypeConstants.PRODUCT_INBOUND + ":" + id + ":" + item.getId()).build());
            }
            jdbc.update("update project_product_inbound set status='confirmed' where id=?", id);
            return null;
        });
        assertStock("12", "23", "35", 2);
        List<Map<String, Object>> original = jdbc.queryForList("select * from project_product_inbound_item order by id");
        service.reverseProductInbound(id, 7L, "历史入库取消");
        assertStock("10", "20", "30", 4);
        assertEquals("reversed", service.getProductInbound(id).getStatus());
        assertEquals(original, jdbc.queryForList("select * from project_product_inbound_item order by id"));
        assertEquals(2, jdbc.queryForObject("select count(*) from project_stock_ledger r join project_stock_ledger s on r.reverse_source_id=s.id where r.reverse_flag=1 and r.warehouse_code=s.warehouse_code and r.biz_item_id=s.biz_item_id", Integer.class));
    }

    private ProjectProductInboundSaveReqVO request(Long a, Long b) {
        ProjectProductInboundSaveReqVO req = new ProjectProductInboundSaveReqVO();
        req.setInboundNo("RK-TEST"); req.setProjectId(200L); req.setInboundDate(LocalDate.of(2026,10,22));
        req.setWarehouseId("11"); req.setWarehouseCode("forged"); req.setWarehouseName("伪造头仓");
        req.setItems(Arrays.asList(item(a, "2", "first"), item(b, "3", "second"))); return req;
    }
    private ProjectProductInboundSaveReqVO.Item item(Long warehouse, String qty, String remark) {
        ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
        item.setWarehouseId(warehouse); item.setAcceptanceRecordId(500L); item.setMaterialId(20L); item.setProductName("产品");
        item.setUnit("件"); item.setQty(new BigDecimal(qty)); item.setUnitPrice(new BigDecimal("5.00")); item.setRemark(remark); return item;
    }
    private int count(String table) { return jdbc.queryForObject("select count(*) from " + table, Integer.class); }
    private void assertStock(String a, String b, String total, int ledgers) {
        assertDecimal(a, jdbc.queryForObject("select current_qty from project_stock_balance where warehouse_code='A'", BigDecimal.class));
        assertDecimal(b, jdbc.queryForObject("select current_qty from project_stock_balance where warehouse_code='B'", BigDecimal.class));
        assertDecimal(total, jdbc.queryForObject("select current_stock from project_material where id=20", BigDecimal.class));
        assertEquals(ledgers, count("project_stock_ledger"));
    }
    private void assertDecimal(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
    @SuppressWarnings("unchecked") private <T> T proxy(T target) {
        ProxyFactory factory = new ProxyFactory(target); factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(tx, new AnnotationTransactionAttributeSource())); return (T) factory.getProxy();
    }
}
