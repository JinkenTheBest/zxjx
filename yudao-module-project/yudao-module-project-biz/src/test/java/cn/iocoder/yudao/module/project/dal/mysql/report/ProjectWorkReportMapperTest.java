package cn.iocoder.yudao.module.project.dal.mysql.report;

import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

@MapperScan(basePackageClasses = ProjectWorkReportMapper.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:project_work_report_mapper_behavior;MODE=MySQL;"
                + "DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = "DROP TABLE IF EXISTS project_work_report",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectWorkReportMapperTest extends BaseDbUnitTest {

    private static final long TENANT_ID = 1L;

    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;

    @BeforeEach
    void setUpDatabaseAndTenantInterceptor() {
        TenantContextHolder.setTenantId(TENANT_ID);
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(TenantLineInnerInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor,
                    new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())), 0);
        }
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS project_work_report ("
                + "id BIGINT PRIMARY KEY, request_id VARCHAR(64), project_id BIGINT, process_task_id BIGINT, "
                + "report_user_id BIGINT, report_dept_id BIGINT, report_date DATE, work_hours DECIMAL(10,2), "
                + "progress_percent DECIMAL(10,2), report_content VARCHAR(4096), problem_desc VARCHAR(4096), "
                + "next_plan VARCHAR(4096), attachment_urls VARCHAR(4096), custom_data VARCHAR(4096), "
                + "status VARCHAR(32), creator VARCHAR(64), create_time TIMESTAMP, updater VARCHAR(64), "
                + "update_time TIMESTAMP, deleted TINYINT DEFAULT 0, tenant_id BIGINT)");
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void testSelectByRequestIdForUpdate_usesCurrentReadWrapper() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ProjectWorkReportDO.class);
        ProjectWorkReportMapper mapper = mock(ProjectWorkReportMapper.class, CALLS_REAL_METHODS);
        ProjectWorkReportDO expected = ProjectWorkReportDO.builder().id(1L).build();
        doReturn(expected).when(mapper).selectOne(any(Wrapper.class));

        ProjectWorkReportDO actual = mapper.selectByRequestIdForUpdate("report-request-1");

        assertEquals(expected, actual);
        ArgumentCaptor<Wrapper> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectOne(queryCaptor.capture());
        AbstractWrapper<?, ?, ?> query = (AbstractWrapper<?, ?, ?>) queryCaptor.getValue();
        String sql = query.getSqlSegment().toUpperCase(Locale.ROOT);
        assertTrue(query.getParamNameValuePairs().containsValue("report-request-1"));
        assertTrue(sql.contains("REQUEST_ID"));
        assertTrue(sql.endsWith("FOR UPDATE"));
    }

    @Test
    void selectByRequestIdForUpdate_executesLockAndFiltersTenantAndLogicalDelete() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        insertReport(jdbcTemplate, 1L, TENANT_ID, false);
        insertReport(jdbcTemplate, 2L, TENANT_ID, true);
        insertReport(jdbcTemplate, 3L, 2L, false);

        ProjectWorkReportDO actual = projectWorkReportMapper.selectByRequestIdForUpdate("request-1");

        assertEquals(1L, actual.getId());
        assertEquals(TENANT_ID, actual.getTenantId());
    }

    private void insertReport(JdbcTemplate jdbcTemplate, long id, long tenantId, boolean deleted) {
        jdbcTemplate.update("INSERT INTO project_work_report "
                        + "(id, request_id, project_id, status, tenant_id, deleted) VALUES (?, ?, ?, ?, ?, ?)",
                id, "request-1", 1001L, "SUBMITTED", tenantId, deleted ? 1 : 0);
    }

}
