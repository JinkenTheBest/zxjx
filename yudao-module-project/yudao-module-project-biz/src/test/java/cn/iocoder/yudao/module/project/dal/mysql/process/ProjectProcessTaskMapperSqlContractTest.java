package cn.iocoder.yudao.module.project.dal.mysql.process;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@MapperScan(basePackageClasses = ProjectProcessTaskMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:project_process_task_mapper_behavior;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DROP TABLE IF EXISTS project_process_task",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectProcessTaskMapperSqlContractTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;
    private static final long OTHER_TENANT_ID = 2L;
    private static final long PROJECT_ID = 1001L;

    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private DataSource dataSource;

    @Test
    void topologyAndHandoverMethodsExecuteTenantScopedLogicalDeleteAwareSql() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        createSchema(jdbcTemplate);
        insertTask(jdbcTemplate, 101L, 1, TENANT_ID, false, "PENDING");
        insertTask(jdbcTemplate, 102L, 2, TENANT_ID, false, "ACTIVE");
        insertTask(jdbcTemplate, 103L, 3, TENANT_ID, true, "DELETED");
        insertTask(jdbcTemplate, 104L, 4, OTHER_TENANT_ID, false, "OTHER_TENANT");

        ProjectProcessTaskDO next = projectProcessTaskMapper.selectNextTaskForUpdate(
                PROJECT_ID, 1, 101L, TENANT_ID);
        assertEquals(102L, next.getId());
        assertEquals(LocalDate.of(2026, 8, 25), next.getPlanStartDate());
        assertEquals(LocalDate.of(2026, 8, 29), next.getPlanFinishDate());

        ProjectProcessTaskDO handover = projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(
                101L, TENANT_ID);
        assertEquals(101L, handover.getId());
        assertNull(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(103L, TENANT_ID));
        assertNull(projectProcessTaskMapper.selectByIdForHandoverReviewForUpdate(104L, TENANT_ID));

        assertEquals(1, projectProcessTaskMapper.updateForHandoverReview(
                101L, "DONE", new BigDecimal("100"), null, "tester", TENANT_ID));
        assertEquals("DONE", jdbcTemplate.queryForObject(
                "SELECT status FROM project_process_task WHERE id = 101", String.class));
        assertEquals("OTHER_TENANT", jdbcTemplate.queryForObject(
                "SELECT status FROM project_process_task WHERE id = 104", String.class));
        assertEquals(0, projectProcessTaskMapper.updateForHandoverReview(
                104L, "MUST_NOT_UPDATE", null, null, "tester", TENANT_ID));
        assertEquals(0, projectProcessTaskMapper.updateForHandoverReview(
                103L, "MUST_NOT_UPDATE", null, null, "tester", TENANT_ID));
    }

    @Test
    void myPagePlacesFinishedTasksAfterUnfinishedTasks() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        createSchema(jdbcTemplate);
        insertTask(jdbcTemplate, 101L, 1, TENANT_ID, false, "finished");
        insertTask(jdbcTemplate, 102L, 2, TENANT_ID, false, "in_progress");
        insertTask(jdbcTemplate, 103L, 3, TENANT_ID, false, "paused");
        ProjectProcessTaskPageReqVO reqVO = new ProjectProcessTaskPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);

        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            PageResult<ProjectProcessTaskDO> page = cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils
                    .executeIgnore(() -> projectProcessTaskMapper.selectMyPage(88L, reqVO));
            assertEquals(3, page.getTotal());
            assertEquals(java.util.Arrays.asList(102L, 103L, 101L), page.getList().stream()
                    .map(ProjectProcessTaskDO::getId).collect(java.util.stream.Collectors.toList()));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void myPageFiltersDeterministicProcessCategories() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        createSchema(jdbcTemplate);
        insertTask(jdbcTemplate, 101L, 1, TENANT_ID, false, "pending");
        insertTask(jdbcTemplate, 102L, 2, TENANT_ID, false, "in_progress");
        insertTask(jdbcTemplate, 103L, 3, TENANT_ID, false, "paused");
        insertTask(jdbcTemplate, 104L, 4, TENANT_ID, false, "pending_review");
        insertTask(jdbcTemplate, 105L, 5, TENANT_ID, false, "rework");
        insertTask(jdbcTemplate, 106L, 6, TENANT_ID, false, "finished");
        insertTask(jdbcTemplate, 107L, 7, TENANT_ID, false, "canceled");
        ProjectProcessTaskPageReqVO reqVO = new ProjectProcessTaskPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);

        TenantContextHolder.setTenantId(TENANT_ID);
        try {
            reqVO.setCategory("unfinished");
            assertEquals(java.util.Arrays.asList(102L, 103L, 104L, 105L),
                    projectProcessTaskMapper.selectMyPage(88L, reqVO).getList().stream()
                            .map(ProjectProcessTaskDO::getId).collect(java.util.stream.Collectors.toList()));

            reqVO.setCategory("pending");
            assertEquals(java.util.Collections.singletonList(101L),
                    projectProcessTaskMapper.selectMyPage(88L, reqVO).getList().stream()
                            .map(ProjectProcessTaskDO::getId).collect(java.util.stream.Collectors.toList()));

            reqVO.setCategory("finished");
            assertEquals(java.util.Arrays.asList(106L, 107L),
                    projectProcessTaskMapper.selectMyPage(88L, reqVO).getList().stream()
                            .map(ProjectProcessTaskDO::getId).collect(java.util.stream.Collectors.toList()));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void topologyLockQueriesKeepMysqlOrderingLimitAndLockClausesTerminal() throws Exception {
        assertSelectSql("selectNextTaskForUpdate",
                "ORDER BY sort_no ASC, id ASC LIMIT 1 FOR UPDATE",
                Long.class, Integer.class, Long.class, Long.class);
        assertSelectSql("selectPreviousTaskForShareNowait",
                "ORDER BY sort_no DESC, id DESC LIMIT 1 FOR SHARE NOWAIT",
                Long.class, Integer.class, Long.class, Long.class);
        assertSelectSql("selectFinalTaskByProjectIdForShareNowait",
                "ORDER BY sort_no DESC, id DESC LIMIT 1 FOR SHARE NOWAIT",
                Long.class, Long.class);
    }

    @Test
    void handoverReviewLockBypassesDataPermissionButKeepsExplicitTenantIsolation() throws Exception {
        Method method = ProjectProcessTaskMapper.class.getMethod(
                "selectByIdForHandoverReviewForUpdate", Long.class, Long.class);
        Select select = method.getAnnotation(Select.class);
        String sql = String.join(" ", select.value()).replaceAll("\\s+", " ").trim();
        assertTrue(sql.contains("WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 FOR UPDATE"), sql);

        InterceptorIgnore ignore = method.getAnnotation(InterceptorIgnore.class);
        assertNotNull(ignore);
        assertEquals("true", ignore.dataPermission());
        assertEquals("true", ignore.tenantLine());

        Results results = method.getAnnotation(Results.class);
        assertNotNull(results);
        assertEquals("projectProcessTaskResultMap", results.id());
        assertEquals(1, results.value().length);
        Result customData = results.value()[0];
        assertEquals("custom_data", customData.column());
        assertEquals("customData", customData.property());
        assertEquals(JacksonTypeHandler.class, customData.typeHandler());
    }

    @Test
    void handoverReviewUpdateBypassesDataPermissionButKeepsExplicitTenantIsolation() throws Exception {
        Method method = ProjectProcessTaskMapper.class.getMethod("updateForHandoverReview",
                Long.class, String.class, BigDecimal.class, LocalDateTime.class,
                String.class, Long.class);
        Update update = method.getAnnotation(Update.class);
        String sql = String.join(" ", update.value()).replaceAll("\\s+", " ").trim();
        assertTrue(sql.contains("updater = #{updater}"), sql);
        assertTrue(sql.contains("WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0"), sql);

        InterceptorIgnore ignore = method.getAnnotation(InterceptorIgnore.class);
        assertNotNull(ignore);
        assertEquals("true", ignore.dataPermission());
        assertEquals("true", ignore.tenantLine());
    }

    private static void assertSelectSql(String methodName, String expectedFragment,
                                        Class<?>... parameterTypes) throws Exception {
        Method method = ProjectProcessTaskMapper.class.getMethod(methodName, parameterTypes);
        Select select = method.getAnnotation(Select.class);
        String sql = String.join(" ", select.value()).replaceAll("\\s+", " ").trim();
        assertTrue(sql.contains("tenant_id = #{tenantId}"), methodName + " SQL: " + sql);
        assertTrue(sql.contains("deleted = 0"), methodName + " SQL: " + sql);
        assertTrue(sql.endsWith(expectedFragment), methodName + " SQL: " + sql);
        ResultMap resultMap = method.getAnnotation(ResultMap.class);
        assertNotNull(resultMap);
        assertEquals("projectProcessTaskResultMap", resultMap.value()[0]);
    }

    private void createSchema(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_process_task ("
                + "id BIGINT PRIMARY KEY, project_id BIGINT, template_id BIGINT, template_item_id BIGINT, "
                + "process_code VARCHAR(64), process_name VARCHAR(200), sort_no INT, weight_percent DECIMAL(10,2), "
                + "owner_dept_id BIGINT, owner_user_id BIGINT, status VARCHAR(32), progress_percent DECIMAL(10,2), "
                + "start_time TIMESTAMP, finish_time TIMESTAMP, plan_start_date DATE, plan_finish_date DATE, "
                + "custom_data VARCHAR(4096), remark VARCHAR(4096), "
                + "tenant_id BIGINT, create_time TIMESTAMP, update_time TIMESTAMP, creator VARCHAR(64), "
                + "updater VARCHAR(64), deleted TINYINT DEFAULT 0)");
    }

    private void insertTask(JdbcTemplate jdbcTemplate, long id, int sortNo, long tenantId,
                            boolean deleted, String status) {
        jdbcTemplate.update("INSERT INTO project_process_task "
                        + "(id, project_id, sort_no, owner_user_id, status, plan_start_date, plan_finish_date, tenant_id, deleted) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, PROJECT_ID, sortNo, 88L, status, LocalDate.of(2026, 8, 25), LocalDate.of(2026, 8, 29),
                tenantId, deleted ? 1 : 0);
    }

}
