package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDeptDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({ProjectDataPermissionConfiguration.class, YudaoDeptDataPermissionAutoConfiguration.class,
        YudaoDataPermissionAutoConfiguration.class})
@MapperScan(basePackageClasses = ProjectContractMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:project_contract_mapper_permission;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(scripts = "/sql/contract_mapper_clean.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectContractMapperDataPermissionMyBatisTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;
    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private DataSource dataSource;
    @MockBean
    private PermissionCommonApi permissionApi;

    @BeforeEach
    void setUpSchemaAndTenant() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        TenantContextHolder.setTenantId(TENANT_ID);
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_contract ("
                + "id BIGINT PRIMARY KEY, contract_no VARCHAR(64), customer_id BIGINT, attachment_urls VARCHAR(4096), "
                + "status VARCHAR(32), custom_data VARCHAR(4096), remark VARCHAR(4096), "
                + "creator VARCHAR(64), create_time TIMESTAMP, updater VARCHAR(64), update_time TIMESTAMP, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_base ("
                + "id BIGINT PRIMARY KEY, contract_id BIGINT, owner_user_id BIGINT, owner_dept_id BIGINT, "
                + "deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void testDatabasePagingUsesContractQueryWithoutUnboundedProjectScan() {
        insertContract(1L, "VISIBLE", TENANT_ID);
        insertContract(2L, "HIDDEN", TENANT_ID);
        insertProject(101L, 1L, 100L, TENANT_ID);
        insertProject(102L, 2L, 200L, TENANT_ID);
        ProjectContractPageReqVO pageReqVO = new ProjectContractPageReqVO();
        pageReqVO.setPageNo(1);
        pageReqVO.setPageSize(1);
        PageResult<ProjectContractDO> page = projectContractMapper.selectPageByProjectAccess(pageReqVO);

        assertEquals(2L, page.getTotal());
        assertEquals(Collections.singletonList(2L), Collections.singletonList(page.getList().get(0).getId()));
    }

    @Test
    void testLogicalDeletedProjectIsUnboundAndMixedAssociationCountsOnce() {
        insertContract(10L, "DELETED-ONLY", TENANT_ID);
        insertContract(20L, "ACTIVE", TENANT_ID);
        insertContract(30L, "MIXED", TENANT_ID);
        insertProject(110L, 10L, 100L, TENANT_ID, true);
        insertProject(120L, 20L, 100L, TENANT_ID, false);
        insertProject(130L, 30L, 100L, TENANT_ID, false);
        insertProject(131L, 30L, 200L, TENANT_ID, true);

        List<Long> visibleIds = projectContractMapper.selectVisibleContractIds(null, null, null, 0, 20);
        List<Long> unboundIds = DataPermissionUtils.executeIgnore(
                () -> projectContractMapper.selectUnboundContractIds(null, null, null, 0, 20));

        assertFalse(visibleIds.contains(10L));
        assertTrue(visibleIds.contains(20L));
        assertTrue(visibleIds.contains(30L));
        assertEquals(Collections.singletonList(10L), unboundIds);
        assertEquals(2L, projectContractMapper.selectVisibleContractCount(null, null, null));
        assertEquals(1L, DataPermissionUtils.executeIgnore(
                () -> projectContractMapper.selectUnboundContractCount(null, null, null)));
    }

    @Test
    void testCustomerFilterAppliesToBoundUnboundTotalsAndPages() {
        insertContract(10L, "CUSTOMER-A-BOUND", TENANT_ID);
        insertContract(20L, "CUSTOMER-B", TENANT_ID);
        insertContract(30L, "CUSTOMER-A-UNBOUND", TENANT_ID);
        insertContract(40L, "NO-CUSTOMER", TENANT_ID);
        insertProject(101L, 10L, 100L, TENANT_ID);
        insertProject(102L, 20L, 100L, TENANT_ID);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("UPDATE project_contract SET customer_id=7 WHERE id IN (10,30)");
        jdbc.update("UPDATE project_contract SET customer_id=8 WHERE id=20");
        ProjectContractPageReqVO query = new ProjectContractPageReqVO();
        query.setPageNo(1); query.setPageSize(1); query.setCustomerId(7L); query.setStatus("active");
        PageResult<ProjectContractDO> first = projectContractMapper.selectPageByProjectAccess(query);
        assertEquals(2L, first.getTotal()); assertEquals(30L, first.getList().get(0).getId());
        query.setPageNo(2);
        PageResult<ProjectContractDO> second = projectContractMapper.selectPageByProjectAccess(query);
        assertEquals(2L, second.getTotal()); assertEquals(10L, second.getList().get(0).getId());
        query.setPageNo(1); query.setCustomerId(99L);
        assertEquals(0L, projectContractMapper.selectPageByProjectAccess(query).getTotal());
        query.setCustomerId(null); query.setPageSize(20);
        assertEquals(4L, projectContractMapper.selectPageByProjectAccess(query).getTotal());
    }

    @Test
    void testClearingCustomerPersistsNullWithoutTouchingOtherContract() {
        insertContract(10L, "CLEAR", TENANT_ID); insertContract(20L, "KEEP", TENANT_ID);
        new JdbcTemplate(dataSource).update("UPDATE project_contract SET customer_id=7");
        assertEquals(1, projectContractMapper.clearCustomerId(10L));
        assertEquals(null, projectContractMapper.selectById(10L).getCustomerId());
        assertEquals(7L, projectContractMapper.selectById(20L).getCustomerId());
    }

    private void insertContract(long id, String contractNo, long tenantId) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("INSERT INTO project_contract (id, contract_no, status, deleted, tenant_id) "
                        + "VALUES (?, ?, 'active', 0, ?)", id, contractNo, tenantId);
    }

    private void insertProject(long id, long contractId, long ownerDeptId, long tenantId) {
        insertProject(id, contractId, ownerDeptId, tenantId, false);
    }

    private void insertProject(long id, long contractId, long ownerDeptId, long tenantId, boolean deleted) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("INSERT INTO project_base (id, contract_id, owner_dept_id, deleted, tenant_id) "
                        + "VALUES (?, ?, ?, ?, ?)", id, contractId, ownerDeptId, deleted ? 1 : 0, tenantId);
    }

}
