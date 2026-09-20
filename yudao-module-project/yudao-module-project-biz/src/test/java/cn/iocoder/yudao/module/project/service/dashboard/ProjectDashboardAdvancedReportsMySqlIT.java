package cn.iocoder.yudao.module.project.service.dashboard;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCapacityRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardCustomerTrendRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardMonthlyCutoffRespVO;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.ProjectDashboardReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import cn.iocoder.yudao.module.project.service.approval.ProjectApprovalCenterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Import(ProjectDashboardServiceImpl.class)
class ProjectDashboardAdvancedReportsMySqlIT extends BaseDbUnitTest {

    @Resource
    private ProjectDashboardService projectDashboardService;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Resource
    private DataSource dataSource;

    @MockBean
    private ProjectApprovalCenterService projectApprovalCenterService;

    @BeforeEach
    @AfterEach
    void cleanFixtures() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        String projectIds = "SELECT id FROM project_base WHERE project_code LIKE 'O8-IT-%'";
        jdbcTemplate.update("DELETE FROM project_receipt_record WHERE receipt_no LIKE 'O8-IT-%'");
        jdbcTemplate.update("DELETE FROM project_work_report WHERE project_id IN (" + projectIds + ")");
        jdbcTemplate.update("DELETE FROM project_rework_record WHERE project_id IN (" + projectIds + ")");
        jdbcTemplate.update("DELETE FROM project_acceptance_record WHERE project_id IN (" + projectIds + ")");
        jdbcTemplate.update("DELETE FROM project_process_task WHERE project_id IN (" + projectIds + ")");
        jdbcTemplate.update("DELETE FROM project_base WHERE project_code LIKE 'O8-IT-%'");
    }

    @Test
    void testAdvancedReports_matchHandCalculatedSqlFacts() {
        ProjectBaseDO p1 = insertProject("P1", "Customer A", LocalDate.of(2026, 6, 26), "100");
        ProjectBaseDO p2 = insertProject("P2", "Customer A", LocalDate.of(2026, 7, 25), "200");
        ProjectBaseDO p3 = insertProject("P3", "Customer B", LocalDate.of(2026, 7, 26), "300");
        insertProject("P4", " ", LocalDate.of(2026, 6, 25), "500");

        ProjectAcceptanceRecordDO a1 = insertAcceptance(p1.getId(), "A1", "10", "10", "0");
        ProjectAcceptanceRecordDO a2 = insertAcceptance(p2.getId(), "A2", "10", "7", "3");
        ProjectAcceptanceRecordDO a3 = insertAcceptance(p3.getId(), "A3", "10", "0", "10");
        insertRework(p2.getId(), a2.getId(), "R1", 1,
                ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), "5");
        insertRework(p3.getId(), a3.getId(), "R2", 1,
                ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus(), "12");
        insertRework(p3.getId(), a3.getId(), "R3", 2,
                ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(), "3");

        ProjectProcessTaskDO weld1 = insertTask(p1.getId(), "WELD", ProjectProcessStatusEnum.FINISHED.getStatus());
        ProjectProcessTaskDO weld2 = insertTask(p2.getId(), "WELD", ProjectProcessStatusEnum.IN_PROGRESS.getStatus());
        ProjectProcessTaskDO paint = insertTask(p3.getId(), "PAINT", ProjectProcessStatusEnum.FINISHED.getStatus());
        insertReport(p1.getId(), weld1.getId(), "8", ProjectWorkReportStatusEnum.NORMAL.getStatus());
        insertReport(p2.getId(), weld2.getId(), "4", ProjectWorkReportStatusEnum.NORMAL.getStatus());
        insertReport(p3.getId(), paint.getId(), "6", ProjectWorkReportStatusEnum.NORMAL.getStatus());
        insertReport(p3.getId(), paint.getId(), "100", ProjectWorkReportStatusEnum.REVOKED.getStatus());

        insertReceipt(p1.getId(), "Q1", LocalDate.of(2026, 7, 1), "100",
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        insertReceipt(p2.getId(), "Q2", LocalDate.of(2026, 7, 1), "50",
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        insertReceipt(p3.getId(), "Q3", LocalDate.of(2026, 7, 2), "30",
                ProjectApprovalStatusEnum.APPROVED.getStatus());
        insertReceipt(p1.getId(), "Q4", LocalDate.of(2026, 7, 1), "999",
                ProjectApprovalStatusEnum.DRAFT.getStatus());

        ProjectDashboardReworkRespVO rework = projectDashboardService.getReworkStats();
        assertEquals(3L, rework.getAcceptedProjectCount());
        assertEquals(2L, rework.getReworkedProjectCount());
        BigDecimal reworkCostSql = sqlDecimal("SELECT COALESCE(SUM(cost_amount), 0) "
                + "FROM project_rework_record WHERE rework_no LIKE 'O8-IT-R%' AND status <> 'voided'");
        assertDecimal("20", reworkCostSql);
        assertDecimal(reworkCostSql, rework.getReworkCostAmount());

        ProjectDashboardCapacityRespVO capacity = projectDashboardService.getCapacityStats();
        assertEquals(3L, capacity.getTaskCount());
        BigDecimal workHoursSql = sqlDecimal("SELECT COALESCE(SUM(work_hours), 0) FROM project_work_report "
                + "WHERE report_content = 'O8-IT' AND status = 'normal'");
        assertDecimal("18", workHoursSql);
        assertDecimal(workHoursSql, capacity.getWorkHours());

        ProjectDashboardCustomerTrendRespVO customer = projectDashboardService.getCustomerTrend();
        assertEquals(3L, customer.getApprovedReceiptCount());
        BigDecimal approvedReceiptSql = sqlDecimal("SELECT COALESCE(SUM(receipt_amount), 0) "
                + "FROM project_receipt_record WHERE receipt_no LIKE 'O8-IT-Q%' "
                + "AND approval_status = 'approved'");
        assertDecimal("180", approvedReceiptSql);
        assertDecimal(approvedReceiptSql, customer.getApprovedReceiptAmount());

        ProjectDashboardMonthlyCutoffRespVO monthly =
                projectDashboardService.getMonthlyCutoff(LocalDate.of(2026, 7, 25));
        assertEquals(2L, monthly.getOrderProjectCount());
        BigDecimal orderAmountSql = sqlDecimal("SELECT COALESCE(SUM(contract_amount), 0) FROM project_base "
                + "WHERE project_code LIKE 'O8-IT-%' AND order_date BETWEEN '2026-06-26' AND '2026-07-25'");
        assertDecimal("300", orderAmountSql);
        assertDecimal(orderAmountSql, monthly.getOrderAmount());
        BigDecimal cutoffReceiptSql = sqlDecimal("SELECT COALESCE(SUM(receipt_amount), 0) FROM project_receipt_record "
                + "WHERE receipt_no LIKE 'O8-IT-Q%' AND approval_status = 'approved' "
                + "AND receipt_date BETWEEN '2026-06-26' AND '2026-07-25'");
        assertDecimal("180", cutoffReceiptSql);
        assertDecimal(cutoffReceiptSql, monthly.getApprovedReceiptAmount());
        assertEquals(a1.getProjectId(), p1.getId());
    }

    private ProjectBaseDO insertProject(String suffix, String customer, LocalDate orderDate, String amount) {
        ProjectBaseDO project = ProjectBaseDO.builder().projectCode("O8-IT-" + suffix)
                .projectName("O8 IT " + suffix).customerName(customer).orderDate(orderDate)
                .contractAmount(new BigDecimal(amount)).build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectAcceptanceRecordDO insertAcceptance(Long projectId, String suffix, String batch,
            String qualified, String unqualified) {
        ProjectAcceptanceRecordDO record = ProjectAcceptanceRecordDO.builder()
                .acceptanceNo("O8-IT-" + suffix).projectId(projectId)
                .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                .status(new BigDecimal(unqualified).signum() == 0
                        ? ProjectAcceptanceStatusEnum.QUALIFIED.getStatus()
                        : ProjectAcceptanceStatusEnum.MIXED.getStatus())
                .acceptanceDate(LocalDate.of(2026, 7, 1)).batchQty(new BigDecimal(batch))
                .qualifiedQty(new BigDecimal(qualified)).unqualifiedQty(new BigDecimal(unqualified)).build();
        projectAcceptanceRecordMapper.insert(record);
        return record;
    }

    private void insertRework(Long projectId, Long acceptanceId, String suffix, Integer roundNo,
            String status, String cost) {
        projectReworkRecordMapper.insert(ProjectReworkRecordDO.builder()
                .reworkNo("O8-IT-" + suffix).projectId(projectId).acceptanceId(acceptanceId)
                .roundNo(roundNo).status(status).costAmount(new BigDecimal(cost)).build());
    }

    private ProjectProcessTaskDO insertTask(Long projectId, String processCode, String status) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder().projectId(projectId)
                .processCode(processCode).processName(processCode + " name").status(status).build();
        projectProcessTaskMapper.insert(task);
        return task;
    }

    private void insertReport(Long projectId, Long taskId, String hours, String status) {
        projectWorkReportMapper.insert(ProjectWorkReportDO.builder().projectId(projectId).processTaskId(taskId)
                .reportUserId(100L).reportDeptId(10L)
                .reportDate(LocalDate.of(2026, 7, 1)).workHours(new BigDecimal(hours))
                .progressPercent(BigDecimal.ZERO)
                .reportContent("O8-IT").status(status).build());
    }

    private void insertReceipt(Long projectId, String suffix, LocalDate date, String amount, String status) {
        projectReceiptRecordMapper.insert(ProjectReceiptRecordDO.builder().receiptNo("O8-IT-" + suffix)
                .projectId(projectId).receiptDate(date).receiptAmount(new BigDecimal(amount))
                .approvalStatus(status).build());
    }

    private BigDecimal sqlDecimal(String sql) {
        return new JdbcTemplate(dataSource).queryForObject(sql, BigDecimal.class);
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertDecimal(new BigDecimal(expected), actual);
    }

    private static void assertDecimal(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

}
