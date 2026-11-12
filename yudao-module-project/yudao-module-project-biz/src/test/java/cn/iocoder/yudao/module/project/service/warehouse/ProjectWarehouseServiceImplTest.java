package cn.iocoder.yudao.module.project.service.warehouse;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import org.junit.jupiter.api.*;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DataAccessResourceFailureException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import org.h2.jdbcx.JdbcDataSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectWarehouseServiceImplTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectWarehouseServiceImpl service;
    @Mock private ProjectWarehouseMapper mapper;

    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    private ProjectWarehouseSaveReqVO request() {
        ProjectWarehouseSaveReqVO req = new ProjectWarehouseSaveReqVO();
        req.setName("一号仓");
        return req;
    }

    private ProjectWarehouseDO warehouse(int status, long tenantId) {
        ProjectWarehouseDO warehouse = ProjectWarehouseDO.builder().id(7L).code("WHabc")
                .name("一号仓").status(status).build();
        warehouse.setTenantId(tenantId);
        return warehouse;
    }

    @Test
    void createGeneratesStableCodeEnabledStatusAndCurrentTenantInsteadOfClientId() {
        ProjectWarehouseSaveReqVO req = request();
        req.setId(999L);
        when(mapper.insert(any(ProjectWarehouseDO.class))).thenAnswer(call -> {
            ProjectWarehouseDO saved = call.getArgument(0);
            assertNull(saved.getId());
            assertNull(saved.getCreateTime());
            assertEquals(1L, saved.getTenantId());
            assertEquals(CommonStatusEnum.ENABLE.getStatus(), saved.getStatus());
            assertEquals("一号仓", saved.getName());
            assertTrue(saved.getInitialPriceRequired());
            assertTrue(saved.getCode().matches("WH[0-9a-f]{32}"));
            saved.setId(7L);
            return 1;
        });
        assertEquals(7L, service.createWarehouse(req));
    }

    @Test
    void updateOnlyWritesNameInCurrentTenantWithoutChangingStableCodeOrStatus() {
        ProjectWarehouseSaveReqVO req = request(); req.setId(7L); req.setName("仓库新名称");
        ProjectWarehouseDO old = warehouse(1, 1L);
        when(mapper.selectById(7L)).thenReturn(old);
        when(mapper.updateSettings(7L, "仓库新名称", null, 1L)).thenReturn(1);
        service.updateWarehouse(req);
        assertEquals("WHabc", old.getCode());
        assertEquals(1, old.getStatus());
        verify(mapper).updateSettings(7L, "仓库新名称", null, 1L);
        verify(mapper, never()).updateById(any(ProjectWarehouseDO.class));
    }

    @Test
    void warehousePriceRequirementIsExplicitlyEditableAndNewWarehousesCanOptOut() {
        ProjectWarehouseSaveReqVO req=request();req.setInitialPriceRequired(false);
        when(mapper.insert(any(ProjectWarehouseDO.class))).thenAnswer(call->{ProjectWarehouseDO row=call.getArgument(0);
            assertFalse(row.getInitialPriceRequired());row.setId(7L);return 1;});
        assertEquals(7L,service.createWarehouse(req));
        req.setId(7L);when(mapper.selectById(7L)).thenReturn(warehouse(0,1L));
        when(mapper.updateSettings(7L,"一号仓",false,1L)).thenReturn(1);service.updateWarehouse(req);
        verify(mapper).updateSettings(7L,"一号仓",false,1L);
    }

    @Test
    void availableLookupAcceptsBothIdAndCodeWithoutPerWarehouseAcl() {
        ProjectWarehouseDO warehouse = warehouse(0, 1L);
        when(mapper.selectById(7L)).thenReturn(warehouse);
        when(mapper.selectByCode("WHabc", 1L)).thenReturn(warehouse);
        assertSame(warehouse, service.requireAvailable(7L, "采购入库"));
        assertSame(warehouse, service.requireAvailableByCode("WHabc", "领料"));
    }

    @Test
    void disabledWarehouseIsReadableForHistoryButRejectedForNewOperations() {
        ProjectWarehouseDO warehouse = warehouse(1, 1L);
        when(mapper.selectById(7L)).thenReturn(warehouse);
        when(mapper.selectByCode("WHabc", 1L)).thenReturn(warehouse);
        assertSame(warehouse, service.getWarehouse(7L));
        assertSame(warehouse, service.getWarehouseByCode("WHabc"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.requireAvailable(7L, "验收入库"));
        assertEquals(WAREHOUSE_DISABLED.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("验收入库"));
        assertThrows(ServiceException.class, () -> service.requireAvailableByCode("WHabc", "领料"));
    }

    @Test
    void missingWarehouseAndLegacyDefaultNeverBecomeAnImplicitWarehouse() {
        assertEquals(WAREHOUSE_NOT_EXISTS.getCode(), assertThrows(ServiceException.class,
                () -> service.requireAvailable(7L, "采购入库")).getCode());
        assertEquals(WAREHOUSE_NOT_EXISTS.getCode(), assertThrows(ServiceException.class,
                () -> service.requireAvailableByCode("default", "领料")).getCode());
    }

    @Test
    void foreignTenantWarehouseIsRejectedEvenIfMapperReturnsIt() {
        when(mapper.selectById(7L)).thenReturn(warehouse(0, 2L));
        when(mapper.selectByCode("WHabc", 1L)).thenReturn(warehouse(0, 2L));
        assertEquals(WAREHOUSE_NOT_EXISTS.getCode(), assertThrows(ServiceException.class,
                () -> service.requireAvailable(7L, "成品出库")).getCode());
        assertThrows(ServiceException.class, () -> service.getWarehouseByCode("WHabc"));
        ProjectWarehouseSaveReqVO req = request(); req.setId(7L);
        assertThrows(ServiceException.class, () -> service.updateWarehouse(req));
        verify(mapper, never()).updateSettings(any(), any(), any(), any());
    }

    @Test
    void emptyIdentifiersAndNameFailBeforeDatabase() {
        assertThrows(ServiceException.class, () -> service.requireAvailable(null, "领料"));
        assertThrows(ServiceException.class, () -> service.requireAvailable(0L, "领料"));
        assertThrows(ServiceException.class, () -> service.requireAvailableByCode(" ", "领料"));
        assertThrows(ServiceException.class, () -> service.requireAvailableByCode(null, "领料"));
        assertThrows(ServiceException.class, () -> service.createWarehouse(null));
        ProjectWarehouseSaveReqVO req = request(); req.setName(" ");
        assertThrows(ServiceException.class, () -> service.createWarehouse(req));
        req.setName(String.join("", Collections.nCopies(201, "仓")));
        assertThrows(ServiceException.class, () -> service.createWarehouse(req));
        assertThrows(ServiceException.class, () -> service.updateWarehouse(request()));
        verifyNoInteractions(mapper);
    }

    @Test
    void missingTenantNeverFallsBackToTenantZero() {
        TenantContextHolder.clear();
        assertThrows(ServiceException.class, () -> service.createWarehouse(request()));
        assertThrows(ServiceException.class, () -> service.getWarehouseSimpleList());
        assertThrows(ServiceException.class, () -> service.getWarehouseNavigationList());
        assertThrows(ServiceException.class, () -> service.getWarehouse(7L));
        verifyNoInteractions(mapper);
    }

    @Test
    void pageAndOptionsPassCurrentTenantToTheirQueries() {
        ProjectWarehouseDO warehouse = warehouse(0, 1L);
        ProjectWarehousePageReqVO req = new ProjectWarehousePageReqVO();
        req.setName("一号"); req.setStatus(0);
        PageResult<ProjectWarehouseDO> page = new PageResult<>(Collections.singletonList(warehouse), 1L);
        when(mapper.selectPage(req, 1L)).thenReturn(page);
        when(mapper.selectAvailableList(1L)).thenReturn(Collections.singletonList(warehouse));
        assertSame(page, service.getWarehousePage(req));
        assertEquals(7L, service.getWarehouseSimpleList().get(0).getId());
        verify(mapper).selectAvailableList(1L);
    }

    @Test
    void zeroWriteAndMissingGeneratedIdFailLoudly() {
        assertEquals(WAREHOUSE_SAVE_FAILED.getCode(), assertThrows(ServiceException.class,
                () -> service.createWarehouse(request())).getCode());
        when(mapper.insert(any(ProjectWarehouseDO.class))).thenReturn(1);
        assertThrows(ServiceException.class, () -> service.createWarehouse(request()));
        when(mapper.selectById(7L)).thenReturn(warehouse(0, 1L));
        ProjectWarehouseSaveReqVO req = request(); req.setId(7L);
        assertEquals(WAREHOUSE_SAVE_FAILED.getCode(), assertThrows(ServiceException.class,
                () -> service.updateWarehouse(req)).getCode());
    }

    @Test
    void databaseFailurePreservesChineseBusinessNodeWithoutLeakingSql() {
        DataAccessResourceFailureException db = new DataAccessResourceFailureException("driver secret");
        when(mapper.insert(any(ProjectWarehouseDO.class))).thenThrow(db);
        ServiceException create = assertThrows(ServiceException.class, () -> service.createWarehouse(request()));
        assertEquals(WAREHOUSE_SAVE_FAILED.getCode(), create.getCode());
        assertTrue(create.getMessage().contains("仓库新增"));
        assertFalse(create.getMessage().contains("driver secret"));
        when(mapper.selectById(7L)).thenThrow(db);
        ServiceException read = assertThrows(ServiceException.class, () -> service.requireAvailable(7L, "采购入库"));
        assertEquals(WAREHOUSE_QUERY_FAILED.getCode(), read.getCode());
        assertTrue(read.getMessage().contains("采购入库"));
        when(mapper.selectNavigationList(1L)).thenThrow(db);
        ServiceException navigation = assertThrows(ServiceException.class, service::getWarehouseNavigationList);
        assertEquals(WAREHOUSE_QUERY_FAILED.getCode(), navigation.getCode());
        assertTrue(navigation.getMessage().contains("仓库导航查询"));
        assertFalse(navigation.getMessage().contains("driver secret"));
    }

    @Test
    void navigationUsesRealMapperToReturnAllCurrentTenantWarehousesIncludingDisabled() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:warehouse_navigation_" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        try {
            jdbc.execute("CREATE TABLE project_warehouse(id BIGINT PRIMARY KEY,code VARCHAR(64),name VARCHAR(200),"
                    + "status INT, initial_price_required BOOLEAN DEFAULT TRUE,tenant_id BIGINT,deleted BIT DEFAULT 0)");
            for (int id = 1; id <= 35; id++) {
                jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(?,?,?,?,1)",
                        id, "WH" + id, "仓库" + id, id == 35 ? 1 : 0);
            }
            jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(99,'WHother','其他租户仓',0,2)");
            jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id,deleted) VALUES(100,'WHdeleted','已删除仓',0,1,1)");
            MybatisConfiguration config = new MybatisConfiguration();
            config.setMapUnderscoreToCamelCase(true);
            config.addMapper(ProjectWarehouseMapper.class);
            MybatisPlusInterceptor plugins = new MybatisPlusInterceptor();
            plugins.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(dataSource); factory.setConfiguration(config); factory.setPlugins(plugins);
            ProjectWarehouseServiceImpl realService = new ProjectWarehouseServiceImpl();
            ReflectionTestUtils.setField(realService, "warehouseMapper",
                    new SqlSessionTemplate(factory.getObject()).getMapper(ProjectWarehouseMapper.class));
            List<ProjectWarehouseDO> navigation = realService.getWarehouseNavigationList();
            assertEquals(35, navigation.size());
            assertEquals(35L, navigation.get(0).getId());
            assertEquals(1, navigation.get(0).getStatus());
            assertEquals("WH35", navigation.get(0).getCode());
            assertEquals("仓库35", navigation.get(0).getName());
            assertFalse(navigation.stream().anyMatch(warehouse -> warehouse.getId() >= 99L));
            TenantContextHolder.setTenantId(2L);
            List<ProjectWarehouseDO> other = realService.getWarehouseNavigationList();
            assertEquals(1, other.size());
            assertEquals(99L, other.get(0).getId());
        } finally {
            jdbc.execute("SET DB_CLOSE_DELAY 0");
        }
    }
}
