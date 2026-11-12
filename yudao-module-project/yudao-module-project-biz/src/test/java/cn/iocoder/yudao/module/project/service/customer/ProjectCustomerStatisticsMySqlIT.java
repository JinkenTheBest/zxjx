package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.customer.ProjectCustomerController;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.*;
import cn.iocoder.yudao.module.project.service.dashboard.ProjectDashboardServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.project.*;
import cn.iocoder.yudao.module.project.service.report.ProjectReportExportServiceImpl;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.test.util.ReflectionTestUtils;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/** 宿主真实MySQL，复用生产租户/部门数据权限拦截器；只清理本任务两测试租户。 */
@Import({ProjectCustomerController.class, ProjectCustomerStatisticsService.class,
        ProjectCustomerServiceImpl.class, ProjectCustomerAssociationService.class,
        ProjectBaseServiceImpl.class, ProjectOperationLogServiceImpl.class,
        ProjectStatsServiceImpl.class, ProjectCostLedgerPostingServiceImpl.class, ProjectCostRevisionServiceImpl.class,
        YudaoDataPermissionAutoConfiguration.class, ProjectCustomerAssociationMySqlIT.Configuration.class})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:13317/ph2_004_customer?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai",
        "spring.datasource.username=root", "spring.datasource.password=", "spring.sql.init.mode=never"})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(statements = {
        "DELETE FROM project_cost_revision WHERE tenant_id IN (990701,990702)",
        "DELETE FROM project_cost_ledger WHERE tenant_id IN (990701,990702)",
        "DELETE FROM project_receipt_record WHERE tenant_id IN (990701,990702)",
        "DELETE FROM project_operation_log WHERE tenant_id IN (990701,990702)",
        "DELETE FROM project_base WHERE tenant_id IN (990701,990702)",
        "DELETE FROM project_customer WHERE tenant_id IN (990701,990702)"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ProjectCustomerStatisticsMySqlIT extends BaseDbUnitTest {
    private static final long TENANT = 990701L;
    @Resource private ProjectCustomerController controller;
    @Resource private ProjectCustomerService customers;
    @Resource private ProjectBaseService projects;
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectReceiptRecordMapper receiptMapper;
    @Resource private ProjectCustomerAssociationService association;
    @Resource private ProjectCostLedgerPostingService posting;
    @Resource private ProjectCostRevisionService revisions;
    @Resource private SqlSessionFactory sqlSessionFactory;
    @MockBean private ProjectCustomIndexService customIndexService;
    @MockBean private ProjectLifecycleService lifecycleService;
    @MockBean private ProjectReferenceGuardService referenceGuardService;
    @MockBean private PermissionCommonApi permissionApi;
    private JdbcTemplate jdbc;
    private ProjectDashboardServiceImpl dashboard;
    private ProjectReportExportServiceImpl exports;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(sqlSessionFactory.getConfiguration().getEnvironment().getDataSource());
        assertEquals("ph2_004_customer", jdbc.queryForObject("SELECT DATABASE()", String.class));
        TenantContextHolder.setTenantId(TENANT); login(707L);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(true));
        dashboard = new ProjectDashboardServiceImpl();
        ReflectionTestUtils.setField(dashboard, "projectBaseMapper", projectMapper);
        ReflectionTestUtils.setField(dashboard, "projectReceiptRecordMapper", receiptMapper);
        ReflectionTestUtils.setField(dashboard, "customerAssociationService", association);
        exports = new ProjectReportExportServiceImpl();
        ReflectionTestUtils.setField(exports, "projectDashboardService", dashboard);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void listDetailAndProjectPageAgreeAndEmptyCustomerHasZero() {
        Long customer = customer("聚合甲"); Long empty = customer("空客户");
        Long first = project(customer, "150"); Long second = project(customer, "10");
        post(first, "50", "one"); post(second, "30", "two");
        ProjectCustomerRespVO summary = controller.getCustomer(customer).getCheckedData();
        assertEquals(2L, summary.getProjectCount()); money("80", summary.getTotalCostAmount()); money("80", summary.getProfitAmount());
        ProjectCustomerPageReqVO query = new ProjectCustomerPageReqVO(); query.setCustomerName("聚合甲");
        ProjectCustomerRespVO listed = controller.getCustomerPage(query).getCheckedData().getList().get(0);
        assertEquals(summary.getProjectCount(), listed.getProjectCount()); money("80", listed.getProfitAmount());
        ProjectCustomerProjectPageReqVO page = page(customer);
        assertEquals(2L, controller.getCustomerProjectPage(page).getCheckedData().getTotal());
        money("80", controller.getCustomerProjectPage(page).getCheckedData().getList().stream()
                .map(ProjectCustomerProjectRespVO::getProfitAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        ProjectCustomerRespVO zero = controller.getCustomer(empty).getCheckedData();
        assertEquals(0L, zero.getProjectCount()); money("0", zero.getTotalCostAmount()); money("0", zero.getProfitAmount());
        assertEquals(0L, controller.getCustomerProjectPage(page(empty)).getCheckedData().getTotal());
    }

    @Test void currentAssignmentMovesHistoricalReceiptAndExportWithoutDuplicatingCost() {
        Long first = customer("历史甲"); Long second = customer("历史乙"); Long project = project(first, "150");
        post(project, "50", "history"); receipt(project, "150");
        assertEquals(first, dashboard.getCustomerTrend().getTrendList().get(0).getCustomerId());
        projects.updateProject(request(project, second));
        assertEquals(0L, controller.getCustomer(first).getCheckedData().getProjectCount());
        money("50", controller.getCustomer(second).getCheckedData().getTotalCostAmount());
        money("100", controller.getCustomer(second).getCheckedData().getProfitAmount());
        assertEquals(1, dashboard.getCustomerTrend().getTrendList().size());
        assertEquals(second, dashboard.getCustomerTrend().getTrendList().get(0).getCustomerId());
        assertEquals(LocalDate.of(2025, 1, 2), dashboard.getCustomerTrend().getTrendList().get(0).getReceiptDate());
        ProjectReportExportReqVO export = new ProjectReportExportReqVO(); export.setReportCode("customer_trend");
        assertEquals(second, exports.exportReport(export).getRows().get(0).getAttributes().get("customer_id"));
        assertEquals("历史乙", exports.exportReport(export).getRows().get(0).getAttributes().get("customer_name"));
        assertEquals(1, exports.exportReport(export).getRows().size());
    }

    @Test void revisionRefreshesCustomerAmountsImmediatelyAndKeepsOneProject() {
        Long customer = customer("实时成本"); Long project = project(customer, "150");
        Long ledger = post(project, "50", "revision");
        money("100", controller.getCustomer(customer).getCheckedData().getProfitAmount());
        revisions.revise(ProjectCostRevisionReqDTO.builder().projectId(project).ledgerId(ledger)
                .revisionKey("ph2-007-price").expectedAmount(new BigDecimal("50")).amount(new BigDecimal("70"))
                .reason("客户汇总调价回归").build());
        ProjectCustomerRespVO summary = controller.getCustomer(customer).getCheckedData();
        assertEquals(1L, summary.getProjectCount()); money("70", summary.getTotalCostAmount()); money("80", summary.getProfitAmount());
        money("80", controller.getCustomerProjectPage(page(customer)).getCheckedData().getList().get(0).getProfitAmount());
    }

    @Test void restrictedViewerCannotSeeHiddenProjectInAnyCustomerQueryOrTrendExport() {
        Long customer = customer("可见范围"); Long visible = project(customer, "150"); Long hidden = project(customer, "999");
        post(visible, "50", "visible"); post(hidden, "1", "hidden"); receipt(visible, "150"); receipt(hidden, "999");
        jdbc.update("UPDATE project_base SET owner_user_id=708 WHERE id=?", hidden);
        when(permissionApi.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(true));
        login(707L);
        ProjectCustomerRespVO detail = controller.getCustomer(customer).getCheckedData();
        assertEquals(1L, detail.getProjectCount()); money("100", detail.getProfitAmount());
        ProjectCustomerRespVO listed = controller.getCustomerPage(new ProjectCustomerPageReqVO()).getCheckedData().getList().get(0);
        assertEquals(1L, listed.getProjectCount()); money("50", listed.getTotalCostAmount());
        assertEquals(1L, controller.getCustomerProjectPage(page(customer)).getCheckedData().getTotal());
        money("150", dashboard.getCustomerTrend().getApprovedReceiptAmount());
        ProjectReportExportReqVO export = new ProjectReportExportReqVO(); export.setReportCode("customer_trend");
        assertEquals("150.00", exports.exportReport(export).getRows().get(0).getMetricValue());
        login(709L);
        assertEquals(0L, controller.getCustomer(customer).getCheckedData().getProjectCount());
        assertTrue(dashboard.getCustomerTrend().getTrendList().isEmpty());
    }

    @Test void foreignTenantAndDeletedProjectsAreExcludedAndForeignCustomerIsRejected() {
        Long customer = customer("租户甲"); Long own = project(customer, "150"); post(own, "50", "own");
        TenantContextHolder.setTenantId(TENANT + 1); Long other = customer("租户乙"); Long foreign = project(other, "900");
        jdbc.update("UPDATE project_base SET customer_id=? WHERE id=?", customer, foreign);
        TenantContextHolder.setTenantId(TENANT);
        assertEquals(1L, controller.getCustomer(customer).getCheckedData().getProjectCount());
        assertThrows(ServiceException.class, () -> controller.getCustomer(other));
        assertThrows(ServiceException.class, () -> controller.getCustomerProjectPage(page(other)));
        jdbc.update("UPDATE project_base SET deleted=1 WHERE id=?", own);
        assertEquals(0L, controller.getCustomer(customer).getCheckedData().getProjectCount());
        assertEquals(0L, controller.getCustomerProjectPage(page(customer)).getCheckedData().getTotal());
    }

    @Test void customerRenameAppearsInHistoricalTrendAndUnlinkedLegacyTextRemainsUnknown() {
        Long customer = customer("改名前"); Long project = project(customer, "150"); receipt(project, "150");
        ProjectCustomerSaveReqVO edit = new ProjectCustomerSaveReqVO(); edit.setId(customer);
        edit.setCustomerName("改名后"); edit.setCustomerDate(LocalDate.now()); customers.updateCustomer(edit);
        assertEquals("改名后", dashboard.getCustomerTrend().getTrendList().get(0).getCustomerName());
        jdbc.update("UPDATE project_base SET customer_id=NULL,customer_name='旧文本' WHERE id=?", project);
        assertEquals("unknown", dashboard.getCustomerTrend().getTrendList().get(0).getCustomerName());
        assertNull(dashboard.getCustomerTrend().getTrendList().get(0).getCustomerId());
        assertEquals(0L, controller.getCustomer(customer).getCheckedData().getProjectCount());
    }

    private Long customer(String name) {
        ProjectCustomerSaveReqVO request = new ProjectCustomerSaveReqVO(); request.setCustomerName(name);
        request.setCustomerDate(LocalDate.now()); return customers.createCustomer(request);
    }
    private ProjectBaseSaveReqVO request(Long id, Long customer) {
        ProjectBaseSaveReqVO request = new ProjectBaseSaveReqVO(); request.setId(id); request.setCustomerId(customer);
        request.setProjectName("客户统计项目"); request.setProjectType("REPAIR"); request.setProductQty(BigDecimal.ONE);
        request.setStatus("opened"); request.setOwnerUserId(707L); return request;
    }
    private Long project(Long customer, String received) {
        Long id = projects.createProject(request(null, customer));
        jdbc.update("UPDATE project_base SET received_amount=? WHERE id=?", new BigDecimal(received), id); return id;
    }
    private Long post(Long project, String amount, String key) {
        return posting.post(ProjectCostLedgerPostReqDTO.builder().projectId(project).sourceType("rework_labor")
                .sourceId(project).costType("labor").idempotencyKey("rework_labor:" + project).remark(key).amount(new BigDecimal(amount))
                .occurDate(LocalDate.of(2025, 1, 2)).build());
    }
    private void receipt(Long project, String amount) {
        jdbc.update("INSERT INTO project_receipt_record(receipt_no,project_id,receipt_amount,receipt_date,approval_status,tenant_id) VALUES(?,?,?,'2025-01-02','approved',?)",
                "PH2-007-" + project, project, new BigDecimal(amount), TenantContextHolder.getRequiredTenantId());
    }
    private ProjectCustomerProjectPageReqVO page(Long customer) {
        ProjectCustomerProjectPageReqVO request = new ProjectCustomerProjectPageReqVO(); request.setCustomerId(customer); return request;
    }
    private void login(Long id) {
        LoginUser user = new LoginUser().setId(id).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
    }
    private void money(String expected, BigDecimal actual) { assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
}
