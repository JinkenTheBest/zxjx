package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockFifoMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectStockLedgerServiceImpl;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.DataBinder;

import javax.validation.Validation;
import javax.validation.ValidatorFactory;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectWarehouseStockQueryServiceTest {
    private Object query;
    private JdbcTemplate jdbc;
    private ProjectWarehouseServiceImpl warehouses;
    private ProjectStockLedgerMapper ledgerMapper;

    @BeforeEach
    void setup() throws Exception {
        Class<?> serviceType = assertDoesNotThrow(() -> Class.forName(
                "cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseStockQueryService"),
                "PH2-030 所选仓库库存查询服务尚未实现");
        query = serviceType.newInstance();
        TenantContextHolder.setTenantId(1L);
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:stock_query_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        String audit = ", creator varchar(64), updater varchar(64), create_time timestamp, update_time timestamp, deleted bit default 0, tenant_id bigint";
        jdbc.execute("create table project_warehouse (id bigint primary key, code varchar(64), name varchar(200), initial_price_required bit default 1, status int" + audit + ")");
        jdbc.execute("create table project_material (id bigint primary key, material_code varchar(64), material_name varchar(200), spec_model varchar(200), unit varchar(20), safe_stock decimal(24,8), max_stock decimal(24,8), current_stock decimal(24,8), available_stock decimal(24,8), reference_price decimal(24,8), warning_level varchar(32), status int, custom_data varchar(2000)" + audit + ")");
        jdbc.execute("create table project_stock_balance (id bigint primary key, material_id bigint, project_id bigint, warehouse_code varchar(64), warehouse_name varchar(200), current_qty decimal(24,8), available_qty decimal(24,8), locked_qty decimal(24,8), unit varchar(20), version int, remark varchar(255)" + audit + ")");
        jdbc.execute("create table project_stock_batch (id bigint primary key, warehouse_id bigint, warehouse_code varchar(64), material_id bigint, inbound_time timestamp, remaining_qty decimal(24,8), effective_unit_price decimal(24,8), price_version int" + audit + ")");
        jdbc.execute("create table project_stock_ledger (id bigint primary key, material_id bigint, project_id bigint, biz_type varchar(64), biz_no varchar(64), biz_id bigint, biz_item_id bigint, direction varchar(16), warehouse_code varchar(64), warehouse_name varchar(200), change_qty decimal(24,8), before_qty decimal(24,8), after_qty decimal(24,8), before_available_qty decimal(24,8), after_available_qty decimal(24,8), quantity_scope varchar(16), total_before_qty decimal(24,8), total_after_qty decimal(24,8), total_before_available_qty decimal(24,8), total_after_available_qty decimal(24,8), scope_changes varchar(4000), unit_price decimal(24,8), amount decimal(24,8), idempotency_key varchar(128), reverse_flag bit, reverse_source_id bigint, creator varchar(64), create_time timestamp, deleted bit default 0, tenant_id bigint)");
        MybatisConfiguration config = new MybatisConfiguration();
        config.addMapper(ProjectWarehouseMapper.class);
        config.addMapper(ProjectMaterialMapper.class);
        config.addMapper(ProjectStockBalanceMapper.class);
        config.addMapper(ProjectStockFifoMapper.class);
        config.addMapper(ProjectStockLedgerMapper.class);
        MybatisPlusInterceptor pagination = new MybatisPlusInterceptor();
        pagination.addInnerInterceptor(new PaginationInnerInterceptor());
        config.addInterceptor(pagination);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setConfiguration(config);
        SqlSessionTemplate session = new SqlSessionTemplate(factory.getObject());
        warehouses = new ProjectWarehouseServiceImpl();
        ledgerMapper = session.getMapper(ProjectStockLedgerMapper.class);
        ReflectionTestUtils.setField(warehouses, "warehouseMapper", session.getMapper(ProjectWarehouseMapper.class));
        ReflectionTestUtils.setField(query, "warehouseService", warehouses);
        ReflectionTestUtils.setField(query, "materialMapper", session.getMapper(ProjectMaterialMapper.class));
        ReflectionTestUtils.setField(query, "balanceMapper", session.getMapper(ProjectStockBalanceMapper.class));
        ReflectionTestUtils.setField(query, "fifoMapper", session.getMapper(ProjectStockFifoMapper.class));
        jdbc.update("insert into project_warehouse (id,code,name,status,tenant_id) values (7,'A','原料仓',0,1),(8,'B','成品仓',0,1),(9,'C','新仓',0,1),(10,'D','停用仓',1,1),(11,'E','其他租户仓',0,2)");
        jdbc.update("insert into project_material (id,material_name,unit,current_stock,available_stock,tenant_id) values (20,'钢板','张',999,888,1),(21,'异租户物料','件',100,100,2)");
        jdbc.update("insert into project_stock_balance (id,material_id,project_id,warehouse_code,current_qty,available_qty,unit,tenant_id) values (1,20,0,'A',10.125,8.5,'张',1),(2,20,0,'B',20,19,'张',1),(3,20,5,'A',700,700,'张',1),(4,20,0,'A',900,900,'张',2)");
        jdbc.update("insert into project_stock_ledger (id,material_id,project_id,warehouse_code,warehouse_name,biz_type,biz_id,change_qty,create_time,tenant_id) values (1,20,5,'A','旧仓名','product_inbound',31,10,'2026-10-22 08:00:00',1),(2,20,7,'A','旧仓名','product_outbound',32,-2,'2026-10-22 09:00:00',1),(3,20,5,'B','其他仓','product_inbound',33,20,'2026-10-22 10:00:00',1),(4,20,5,'A','异租户仓','product_inbound',34,900,'2026-10-22 11:00:00',2)");
    }

    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test
    void requisitionStockUsesOnlyTheUsableFifoPrefixAndKeepsTheWarehouseBalance() throws Exception {
        ProjectWarehouseStockQueryService service = (ProjectWarehouseStockQueryService) query;
        assertQuantity(service.getRequisitionStock(7L, 20L), "AvailableStock", "0");
        jdbc.update("insert into project_stock_batch (id,warehouse_id,warehouse_code,material_id,inbound_time,remaining_qty,effective_unit_price,price_version,deleted,tenant_id) values "
                + "(1,7,'A',20,'2026-10-21 08:00:00',4,0,0,0,1),"
                + "(2,7,'A',20,'2026-10-21 09:00:00',3,null,0,0,1),"
                + "(3,7,'A',20,'2026-10-21 10:00:00',10,2,0,0,1),"
                + "(4,8,'B',20,'2026-10-21 08:00:00',9,2,0,0,1),"
                + "(5,7,'A',20,'2026-10-21 08:00:00',30,2,0,0,2),"
                + "(6,7,'A',20,'2026-10-21 08:00:00',40,2,0,1,1)");
        assertQuantity(service.getRequisitionStock(7L, 20L), "AvailableStock", "4");
        Object request = stockPageRequest(7L, 1, 20, null);
        ReflectionTestUtils.setField(request, "requisition", true);
        PageResult<?> selectable = ReflectionTestUtils.invokeMethod(query, "getStockPage", request);
        assertEquals(1L, selectable.getTotal());
        assertQuantity(selectable.getList().get(0), "AvailableStock", "4");
        assertQuantity(stock(7L, 20L), "AvailableStock", "8.5");
        jdbc.update("update project_stock_batch set effective_unit_price=2 where id=2");
        assertQuantity(service.getRequisitionStock(7L, 20L), "AvailableStock", "8.5");
    }

    @Test
    void readsOnlySelectedWarehouseAndSharedProjectScopeWithoutWriting() {
        Object a = stock(7L, 20L);
        Object b = stock(8L, 20L);
        assertQuantity(a, "CurrentStock", "10.125");
        assertQuantity(a, "AvailableStock", "8.5");
        assertQuantity(b, "CurrentStock", "20");
        assertQuantity(b, "AvailableStock", "19");
        assertEquals(7L, value(a, "WarehouseId"));
        assertEquals("A", value(a, "WarehouseCode"));
        assertEquals("原料仓", value(a, "WarehouseName"));
        assertEquals(20L, value(a, "MaterialId"));
        assertEquals("钢板", value(a, "MaterialName"));
        assertEquals("张", value(a, "Unit"));
        assertEquals(4, jdbc.queryForObject("select count(*) from project_stock_balance", Integer.class));
        assertEquals(0, new BigDecimal("999").compareTo(jdbc.queryForObject(
                "select current_stock from project_material where id=20", BigDecimal.class)));
    }

    @Test
    void stockPagesReturnTheSameMaterialThresholdWithoutReplacingWarehouseQuantities() throws Exception {
        jdbc.update("update project_material set safe_stock=35.6789 where id=20");

        Object firstWarehouse = stockPage(7L, 1, 10).getList().get(0);
        Object secondWarehouse = stockPage(8L, 1, 10).getList().get(0);

        assertQuantity(firstWarehouse, "SafeStock", "35.6789");
        assertQuantity(secondWarehouse, "SafeStock", "35.6789");
        assertQuantity(firstWarehouse, "AvailableStock", "8.5");
        assertQuantity(secondWarehouse, "AvailableStock", "19");
    }

    @Test
    void legitimateNewWarehouseHasZeroStockAndMaterialUnitWithoutCreatingBalance() {
        Object result = stock(9L, 20L);
        assertQuantity(result, "CurrentStock", "0");
        assertQuantity(result, "AvailableStock", "0");
        assertEquals("张", value(result, "Unit"));
        assertEquals(0, jdbc.queryForObject("select count(*) from project_stock_balance where warehouse_code='C'", Integer.class));
    }

    @Test
    void foreignMissingAndDisabledWarehousesAreRejectedBeforeMaterialRead() {
        ProjectMaterialMapper materials = mock(ProjectMaterialMapper.class);
        ReflectionTestUtils.setField(query, "materialMapper", materials);
        assertFailure(11L, 20L, "仓库不存在");
        assertFailure(99L, 20L, "仓库不存在");
        assertFailure(10L, 20L, "仓库已停用");
        verifyNoInteractions(materials);
    }

    @Test
    void missingOrForeignMaterialDoesNotBecomeZeroStock() {
        assertFailure(7L, 999L, "物料不存在");
        assertFailure(7L, 21L, "物料不存在");
    }

    @Test
    void missingTenantAndNonpositiveIdsFailWithChineseNode() {
        assertFailure(0L, 20L, "仓库");
        assertFailure(7L, 0L, "物料编号");
        assertFailure(7L, null, "物料编号");
        TenantContextHolder.clear();
        assertFailure(7L, 20L, "租户");
    }

    @Test
    void failedBalanceReadIsChineseErrorNotZeroOrDriverDetails() {
        ProjectStockBalanceMapper balances = mock(ProjectStockBalanceMapper.class);
        when(balances.selectOne(any())).thenThrow(new DataAccessResourceFailureException("driver secret"));
        ReflectionTestUtils.setField(query, "balanceMapper", balances);
        ServiceException error = assertFailure(7L, 20L, "库存数据读取失败");
        assertFalse(error.getMessage().contains("driver secret"));
    }

    @Test
    void failedMaterialReadIsChineseErrorNotMissingMaterial() {
        ProjectMaterialMapper materials = mock(ProjectMaterialMapper.class);
        when(materials.selectById(20L)).thenThrow(new DataAccessResourceFailureException("driver secret"));
        ReflectionTestUtils.setField(query, "materialMapper", materials);
        ServiceException error = assertFailure(7L, 20L, "库存数据读取失败");
        assertFalse(error.getMessage().contains("driver secret"));
    }

    @Test
    void incompleteBalanceNeverMasksDataFailureWithZero() {
        jdbc.update("update project_stock_balance set available_qty=null where id=1");
        assertFailure(7L, 20L, "库存余额数据不完整");
    }

    @Test
    void stockPageFiltersBeforeCountingAndPagingAndIncludesMaterialDetails() throws Exception {
        jdbc.update("update project_material set material_code='MAT20',spec_model='20mm' where id=20");
        jdbc.update("insert into project_material (id,material_code,material_name,spec_model,unit,tenant_id) values (22,'MAT22','螺丝','M8','颗',1),(23,'MAT23','轴承','30mm','个',1)");
        jdbc.update("insert into project_stock_balance (id,material_id,project_id,warehouse_code,current_qty,available_qty,tenant_id) values (5,22,0,'A',0,0,1),(6,23,0,'A',3,2,1)");
        PageResult<?> first = stockPage(7L, 1, 1);
        PageResult<?> second = stockPage(7L, 2, 1);
        assertEquals(3L, first.getTotal());
        assertEquals(1, first.getList().size());
        assertEquals("MAT20", value(first.getList().get(0), "MaterialCode"));
        assertEquals("20mm", value(first.getList().get(0), "SpecModel"));
        assertEquals(7L, value(first.getList().get(0), "WarehouseId"));
        assertEquals("原料仓", value(first.getList().get(0), "WarehouseName"));
        assertEquals(22L, value(second.getList().get(0), "MaterialId"));
        assertQuantity(second.getList().get(0), "CurrentStock", "0");
        assertEquals(1L, stockPage(8L, 1, 10).getTotal());
        assertEquals(6, jdbc.queryForObject("select count(*) from project_stock_balance", Integer.class));
    }

    @Test
    void emptyAndDisabledWarehousePagesRemainReadableButForeignWarehouseIsRejected() throws Exception {
        assertTrue(stockPage(9L, 1, 10).getList().isEmpty());
        assertEquals(0L, stockPage(10L, 1, 10).getTotal());
        assertThrows(ServiceException.class, () -> stockPage(11L, 1, 10));
        assertThrows(ServiceException.class, () -> stockPage(0L, 1, 10));
    }

    @Test
    void stockPageMissingMaterialAndDatabaseFailureAreNotEmptySuccess() throws Exception {
        jdbc.update("delete from project_material where id=20");
        ServiceException missing = assertThrows(ServiceException.class, () -> stockPage(7L, 1, 10));
        assertTrue(missing.getMessage().contains("仓库库存查询失败"));
        jdbc.execute("drop table project_stock_balance");
        ServiceException failed = assertThrows(ServiceException.class, () -> stockPage(7L, 1, 10));
        assertTrue(failed.getMessage().contains("库存数据读取失败"));
        assertFalse(failed.getMessage().contains("SELECT"));
    }

    @Test
    void keywordNameFiltersTenantAndWarehouseBeforeCountingAndKeepsSameNamedMaterialIds() throws Exception {
        insertSearchFixtures();
        PageResult<?> first = stockPage(7L, 1, 1, " 钢板 ");
        PageResult<?> second = stockPage(7L, 2, 1, "钢板");
        assertEquals(2L, first.getTotal());
        assertEquals(1, first.getList().size());
        assertEquals(20L, value(first.getList().get(0), "MaterialId"));
        assertEquals(2L, second.getTotal());
        assertEquals(22L, value(second.getList().get(0), "MaterialId"));
        assertEquals("DUP22", value(second.getList().get(0), "MaterialCode"));
        assertEquals("M8", value(second.getList().get(0), "SpecModel"));
        assertQuantity(second.getList().get(0), "AvailableStock", "0");
        assertEquals(2L, stockPage(8L, 1, 10, "钢板").getTotal());
        assertTrue(stockPage(9L, 1, 10, "钢板").getList().isEmpty());
        assertThrows(ServiceException.class, () -> stockPage(11L, 1, 10, "钢板"));
    }

    @Test
    void keywordMatchesMaterialCodeAndDoesNotExposeForeignMaterialOrAnotherWarehouse() throws Exception {
        insertSearchFixtures();
        PageResult<?> page = stockPage(7L, 1, 10, "AX23");
        assertEquals(1L, page.getTotal());
        assertEquals(23L, value(page.getList().get(0), "MaterialId"));
        assertEquals("铜管", value(page.getList().get(0), "MaterialName"));
        assertEquals(0L, stockPage(8L, 1, 10, "AX23").getTotal());
        assertEquals(0L, stockPage(7L, 1, 10, "FOREIGN25").getTotal());
        assertEquals(0L, stockPage(7L, 1, 10, "OTHER26").getTotal());
    }

    @Test
    void unmatchedKeywordReturnsEmptyPageWithoutReadingAllWarehouseBalances() throws Exception {
        ProjectStockBalanceMapper balances = mock(ProjectStockBalanceMapper.class);
        when(balances.selectWarehousePage(any(), anyLong(), anyString()))
                .thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        ReflectionTestUtils.setField(query, "balanceMapper", balances);
        PageResult<?> page = stockPage(7L, 1, 10, "不存在的物料");
        assertEquals(0L, page.getTotal());
        assertTrue(page.getList().isEmpty());
        verifyNoInteractions(balances);
    }

    @Test
    void blankKeywordKeepsOriginalWarehousePageAndDoesNotFilterZeroOrDisabledMaterials() throws Exception {
        jdbc.update("insert into project_material (id,material_code,material_name,unit,status,tenant_id) values (22,'DUP22','钢板','张',1,1)");
        jdbc.update("insert into project_stock_balance (id,material_id,project_id,warehouse_code,current_qty,available_qty,tenant_id) values (5,22,0,'A',0,0,1)");
        PageResult<?> page = stockPage(7L, 1, 10, " \t ");
        assertEquals(2L, page.getTotal());
        assertEquals(20L, value(page.getList().get(0), "MaterialId"));
        assertEquals(22L, value(page.getList().get(1), "MaterialId"));
        assertQuantity(page.getList().get(1), "CurrentStock", "0");
        assertEquals(page.getTotal(), stockPage(7L, 1, 10).getTotal());
    }

    @Test
    void failedKeywordLookupIsChineseErrorNotEmptySuccessOrDriverDetails() {
        jdbc.execute("drop table project_material");
        ServiceException error = assertThrows(ServiceException.class, () -> stockPage(7L, 1, 10, "钢板"));
        assertTrue(error.getMessage().contains("仓库库存查询失败"));
        assertTrue(error.getMessage().contains("库存数据读取失败"));
        assertFalse(error.getMessage().contains("SELECT"));
    }

    @Test
    void keywordLengthValidationHasChineseWarehouseNode() throws Exception {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Object request = stockPageRequest(7L, 1, 10, String.join("", Collections.nCopies(129, "a")));
            assertTrue(factory.getValidator().validate(request).stream().anyMatch(violation ->
                    violation.getMessage().contains("仓库库存查询失败") && violation.getMessage().contains("128")));
            assertTrue(factory.getValidator().validate(stockPageRequest(7L, 1, 10,
                    String.join("", Collections.nCopies(128, "a")))).isEmpty());
        }
    }

    @Test
    void ledgerWarehouseFilterChangesRowsAndTotalWithoutDroppingExistingBusinessFilters() {
        ProjectStockLedgerPageReqVO request = ledgerRequest(7L);
        request.setPageSize(1);
        PageResult<ProjectStockLedgerDO> page = ledgerService().getStockLedgerPage(request);
        assertEquals(2L, page.getTotal());
        assertEquals(1, page.getList().size());
        assertEquals(2L, page.getList().get(0).getId());
        assertEquals("旧仓名", page.getList().get(0).getWarehouseName());
        request.setProjectId(5L);
        request.setBizType("product_inbound");
        request.setBizId(31L);
        PageResult<ProjectStockLedgerDO> filtered = ledgerService().getStockLedgerPage(request);
        assertEquals(1L, filtered.getTotal());
        assertEquals(1L, filtered.getList().get(0).getId());
        assertEquals("旧仓名", jdbc.queryForObject("select warehouse_name from project_stock_ledger where id=1", String.class));
    }

    @Test
    void ledgerHistoryAcceptsDisabledWarehouseAndRejectsForeignOrInvalidWarehouse() {
        assertEquals(0L, ledgerService().getStockLedgerPage(ledgerRequest(10L)).getTotal());
        assertThrows(ServiceException.class, () -> ledgerService().getStockLedgerPage(ledgerRequest(11L)));
        assertThrows(ServiceException.class, () -> ledgerService().getStockLedgerPage(ledgerRequest(0L)));
    }

    @Test
    void ledgerWarehouseQueryFailureDoesNotReturnEmptyPage() {
        ProjectStockLedgerServiceImpl service = ledgerService();
        jdbc.execute("drop table project_stock_ledger");
        ServiceException error = assertThrows(ServiceException.class, () -> service.getStockLedgerPage(ledgerRequest(7L)));
        assertTrue(error.getMessage().contains("库存流水查询失败"));
        assertFalse(error.getMessage().contains("SELECT"));
    }

    private PageResult<?> stockPage(Long warehouseId, int pageNo, int pageSize) throws Exception {
        return stockPage(warehouseId, pageNo, pageSize, null);
    }

    private PageResult<?> stockPage(Long warehouseId, int pageNo, int pageSize, String keyword) throws Exception {
        return ReflectionTestUtils.invokeMethod(query, "getStockPage", stockPageRequest(warehouseId, pageNo, pageSize, keyword));
    }

    private Object stockPageRequest(Long warehouseId, int pageNo, int pageSize, String keyword) throws Exception {
        Class<?> requestType = assertDoesNotThrow(() -> Class.forName(
                "cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehouseStockPageReqVO"),
                "PH2-035 本仓库存分页请求尚未实现");
        Object request = requestType.newInstance();
        ReflectionTestUtils.setField(request, "warehouseId", warehouseId);
        ReflectionTestUtils.setField(request, "pageNo", pageNo);
        ReflectionTestUtils.setField(request, "pageSize", pageSize);
        // 与 HTTP 参数绑定一致；新增字段前忽略未知参数，让红测暴露真实的未过滤行为。
        new DataBinder(request).bind(new MutablePropertyValues(Collections.singletonMap("keyword", keyword)));
        return request;
    }

    private void insertSearchFixtures() {
        jdbc.update("update project_material set material_code='BASE20',spec_model='20mm' where id=20");
        jdbc.update("insert into project_material (id,material_code,material_name,spec_model,unit,status,tenant_id) values (22,'DUP22','钢板','M8','张',1,1),(23,'CODE-AX23','铜管','30mm','根',0,1),(25,'FOREIGN25','钢板','外租户','张',0,2),(26,'OTHER26','钢板','其他仓','张',0,1)");
        jdbc.update("insert into project_stock_balance (id,material_id,project_id,warehouse_code,current_qty,available_qty,tenant_id) values (5,22,0,'A',0,0,1),(6,23,0,'A',3,2,1),(7,25,0,'A',5,5,1),(8,26,0,'B',6,6,1),(9,22,0,'A',90,90,2),(10,22,5,'A',100,100,1)");
    }

    private ProjectStockLedgerPageReqVO ledgerRequest(Long warehouseId) {
        ProjectStockLedgerPageReqVO request = new ProjectStockLedgerPageReqVO();
        assertDoesNotThrow(() -> ReflectionTestUtils.setField(request, "warehouseId", warehouseId),
                "PH2-035 流水分页尚未支持 warehouseId");
        return request;
    }

    private ProjectStockLedgerServiceImpl ledgerService() {
        ProjectStockLedgerServiceImpl service = new ProjectStockLedgerServiceImpl();
        ReflectionTestUtils.setField(service, "projectStockLedgerMapper", ledgerMapper);
        assertDoesNotThrow(() -> ReflectionTestUtils.setField(service, "warehouseService", warehouses),
                "PH2-035 流水分页尚未校验真实仓库");
        return service;
    }

    private Object stock(Long warehouseId, Long materialId) {
        return ReflectionTestUtils.invokeMethod(query, "getStock", warehouseId, materialId);
    }

    private Object value(Object result, String property) {
        return ReflectionTestUtils.invokeMethod(result, "get" + property);
    }

    private void assertQuantity(Object result, String field, String expected) {
        assertEquals(0, new BigDecimal(expected).compareTo((BigDecimal) value(result, field)));
    }

    private ServiceException assertFailure(Long warehouseId, Long materialId, String reason) {
        ServiceException error = assertThrows(ServiceException.class, () -> stock(warehouseId, materialId));
        assertTrue(error.getMessage().contains("仓库库存查询失败"), error.getMessage());
        assertTrue(error.getMessage().contains(reason), error.getMessage());
        return error;
    }
}
