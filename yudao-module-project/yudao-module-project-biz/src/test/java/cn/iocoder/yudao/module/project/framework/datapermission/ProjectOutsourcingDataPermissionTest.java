package cn.iocoder.yudao.module.project.framework.datapermission;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.rule.ProjectResourceDataPermissionRule;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingIssueAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingOrderAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingReceiptAdapter;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentOutsourcingReconciliationAdapter;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptServiceImpl;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationServiceImpl;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingIssueAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingOrderAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingReceiptAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutsourcingReconciliationAdapter;
import net.sf.jsqlparser.expression.Alias;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class ProjectOutsourcingDataPermissionTest {

    private static final long LOGIN_USER_ID = 9001L;
    private static final long VISIBLE_DEPT_ID = 100L;
    private static final long VISIBLE_PROJECT_ID = 101L;
    private static final long HIDDEN_PROJECT_ID = 202L;

    @Test
    void testFourHeadersApplyActualProjectVisibilitySqlAndRejectHiddenAdapters() throws Exception {
        PermissionCommonApi permissionApi = mock(PermissionCommonApi.class);
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false)
                .setDeptIds(Collections.singleton(VISIBLE_DEPT_ID))
                .setSelf(false);
        when(permissionApi.getDeptDataPermission(LOGIN_USER_ID)).thenReturn(permission);
        ProjectResourceDataPermissionRule rule = new ProjectResourceDataPermissionRule(permissionApi);
        LoginUser loginUser = new LoginUser().setId(LOGIN_USER_ID)
                .setUserType(UserTypeEnum.ADMIN.getValue());

        Class.forName("org.h2.Driver");
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:outsourcing_permission;MODE=MySQL;DB_CLOSE_DELAY=-1");
             MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            createFixtures(connection);

            assertHeaderSqlVisibility(connection, rule, "project_outsourcing_order", 11L, 12L);
            assertHeaderSqlVisibility(connection, rule, "project_outsourcing_issue", 21L, 22L);
            assertHeaderSqlVisibility(connection, rule, "project_outsourcing_receipt", 31L, 32L);
            assertHeaderSqlVisibility(connection, rule, "project_outsourcing_reconciliation", 41L, 42L);

            assertOrderAdapters(connection, rule);
            assertIssueAdapters(connection, rule);
            assertReceiptAdapters(connection, rule);
            assertReconciliationAdapters(connection, rule);
        }
    }

    private void assertHeaderSqlVisibility(Connection connection, ProjectResourceDataPermissionRule rule,
                                           String tableName, long visibleId, long hiddenId) throws SQLException {
        assertEquals(VISIBLE_PROJECT_ID, selectVisibleProjectId(connection, rule, tableName, visibleId));
        assertNull(selectVisibleProjectId(connection, rule, tableName, hiddenId));
        assertEquals(HIDDEN_PROJECT_ID, selectProjectIdWithoutPermission(connection, tableName, hiddenId),
                "the hidden same-database row must exist before the project filter is applied");
    }

    private void assertOrderAdapters(Connection connection, ProjectResourceDataPermissionRule rule)
            throws SQLException {
        ProjectOutsourcingOrderMapper mapper = mock(ProjectOutsourcingOrderMapper.class);
        when(mapper.selectById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            Long projectId = selectVisibleProjectId(connection, rule, "project_outsourcing_order", id);
            return projectId == null ? null : ProjectOutsourcingOrderDO.builder()
                    .id(id).projectId(projectId).status("DRAFT").build();
        });
        ProjectOutsourcingOrderServiceImpl service = new ProjectOutsourcingOrderServiceImpl();
        ReflectionTestUtils.setField(service, "orderMapper", mapper);
        ProjectPrintOutsourcingOrderAdapter printAdapter = new ProjectPrintOutsourcingOrderAdapter();
        ProjectAttachmentOutsourcingOrderAdapter attachmentAdapter = new ProjectAttachmentOutsourcingOrderAdapter();
        ReflectionTestUtils.setField(printAdapter, "outsourcingOrderService", service);
        ReflectionTestUtils.setField(attachmentAdapter, "outsourcingOrderService", service);

        assertNotNull(printAdapter.loadFieldData(11L));
        assertEquals(VISIBLE_PROJECT_ID, attachmentAdapter.findProjectId(11L));
        assertNull(printAdapter.loadFieldData(12L));
        assertNull(attachmentAdapter.findProjectId(12L));
    }

    private void assertIssueAdapters(Connection connection, ProjectResourceDataPermissionRule rule)
            throws SQLException {
        ProjectOutsourcingIssueMapper mapper = mock(ProjectOutsourcingIssueMapper.class);
        when(mapper.selectVisibleById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            Long projectId = selectVisibleProjectId(connection, rule, "project_outsourcing_issue", id);
            return projectId == null ? null : ProjectOutsourcingIssueDO.builder()
                    .id(id).projectId(projectId).status("DRAFT").build();
        });
        ProjectOutsourcingIssueServiceImpl service = new ProjectOutsourcingIssueServiceImpl();
        ReflectionTestUtils.setField(service, "issueMapper", mapper);
        ProjectPrintOutsourcingIssueAdapter printAdapter = new ProjectPrintOutsourcingIssueAdapter();
        ProjectAttachmentOutsourcingIssueAdapter attachmentAdapter = new ProjectAttachmentOutsourcingIssueAdapter();
        ReflectionTestUtils.setField(printAdapter, "outsourcingIssueService", service);
        ReflectionTestUtils.setField(attachmentAdapter, "outsourcingIssueService", service);

        assertNotNull(printAdapter.loadFieldData(21L));
        assertEquals(VISIBLE_PROJECT_ID, attachmentAdapter.findProjectId(21L));
        assertNull(printAdapter.loadFieldData(22L));
        assertNull(attachmentAdapter.findProjectId(22L));
    }

    private void assertReceiptAdapters(Connection connection, ProjectResourceDataPermissionRule rule)
            throws SQLException {
        ProjectOutsourcingReceiptMapper mapper = mock(ProjectOutsourcingReceiptMapper.class);
        when(mapper.selectVisibleById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            Long projectId = selectVisibleProjectId(connection, rule, "project_outsourcing_receipt", id);
            return projectId == null ? null : ProjectOutsourcingReceiptDO.builder()
                    .id(id).projectId(projectId).status("DRAFT").build();
        });
        ProjectOutsourcingReceiptServiceImpl service = new ProjectOutsourcingReceiptServiceImpl();
        ReflectionTestUtils.setField(service, "receiptMapper", mapper);
        ProjectPrintOutsourcingReceiptAdapter printAdapter = new ProjectPrintOutsourcingReceiptAdapter();
        ProjectAttachmentOutsourcingReceiptAdapter attachmentAdapter = new ProjectAttachmentOutsourcingReceiptAdapter();
        ReflectionTestUtils.setField(printAdapter, "outsourcingReceiptService", service);
        ReflectionTestUtils.setField(attachmentAdapter, "outsourcingReceiptService", service);

        assertNotNull(printAdapter.loadFieldData(31L));
        assertEquals(VISIBLE_PROJECT_ID, attachmentAdapter.findProjectId(31L));
        assertNull(printAdapter.loadFieldData(32L));
        assertNull(attachmentAdapter.findProjectId(32L));
    }

    private void assertReconciliationAdapters(Connection connection, ProjectResourceDataPermissionRule rule)
            throws SQLException {
        ProjectOutsourcingReconciliationMapper mapper = mock(ProjectOutsourcingReconciliationMapper.class);
        when(mapper.selectVisibleById(anyLong())).thenAnswer(invocation -> {
            Long id = invocation.getArgument(0);
            Long projectId = selectVisibleProjectId(
                    connection, rule, "project_outsourcing_reconciliation", id);
            return projectId == null ? null : ProjectOutsourcingReconciliationDO.builder()
                    .id(id).projectId(projectId).status("DRAFT").build();
        });
        ProjectOutsourcingReconciliationServiceImpl service = new ProjectOutsourcingReconciliationServiceImpl();
        ReflectionTestUtils.setField(service, "reconciliationMapper", mapper);
        ProjectPrintOutsourcingReconciliationAdapter printAdapter =
                new ProjectPrintOutsourcingReconciliationAdapter();
        ProjectAttachmentOutsourcingReconciliationAdapter attachmentAdapter =
                new ProjectAttachmentOutsourcingReconciliationAdapter();
        ReflectionTestUtils.setField(printAdapter, "outsourcingReconciliationService", service);
        ReflectionTestUtils.setField(attachmentAdapter, "outsourcingReconciliationService", service);

        assertNotNull(printAdapter.loadFieldData(41L));
        assertEquals(VISIBLE_PROJECT_ID, attachmentAdapter.findProjectId(41L));
        assertNull(printAdapter.loadFieldData(42L));
        assertNull(attachmentAdapter.findProjectId(42L));
    }

    private Long selectVisibleProjectId(Connection connection, ProjectResourceDataPermissionRule rule,
                                        String tableName, long id) throws SQLException {
        String expression = rule.getExpression(tableName, new Alias("h")).toString();
        String sql = "SELECT h.project_id FROM " + tableName + " h WHERE h.id = ? AND " + expression;
        return selectProjectId(connection, sql, id);
    }

    private Long selectProjectIdWithoutPermission(Connection connection, String tableName, long id)
            throws SQLException {
        return selectProjectId(connection,
                "SELECT h.project_id FROM " + tableName + " h WHERE h.id = ?", id);
    }

    private Long selectProjectId(Connection connection, String sql, long id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? resultSet.getLong(1) : null;
            }
        }
    }

    private void createFixtures(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP ALL OBJECTS");
            statement.execute("CREATE TABLE project_base (id BIGINT PRIMARY KEY, owner_dept_id BIGINT, "
                    + "owner_user_id BIGINT, deleted BOOLEAN NOT NULL)");
            statement.execute("INSERT INTO project_base VALUES (101, 100, 8001, FALSE), "
                    + "(202, 200, 8002, FALSE)");
            createHeaderFixtures(statement, "project_outsourcing_order", 11L, 12L);
            createHeaderFixtures(statement, "project_outsourcing_issue", 21L, 22L);
            createHeaderFixtures(statement, "project_outsourcing_receipt", 31L, 32L);
            createHeaderFixtures(statement, "project_outsourcing_reconciliation", 41L, 42L);
        }
    }

    private void createHeaderFixtures(Statement statement, String tableName,
                                      long visibleId, long hiddenId) throws SQLException {
        statement.execute("CREATE TABLE " + tableName + " (id BIGINT PRIMARY KEY, project_id BIGINT NOT NULL)");
        statement.execute("INSERT INTO " + tableName + " VALUES (" + visibleId + ", "
                + VISIBLE_PROJECT_ID + "), (" + hiddenId + ", " + HIDDEN_PROJECT_ID + ")");
    }

}
