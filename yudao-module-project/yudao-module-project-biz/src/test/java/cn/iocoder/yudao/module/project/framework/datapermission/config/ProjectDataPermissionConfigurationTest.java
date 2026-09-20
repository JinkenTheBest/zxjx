package cn.iocoder.yudao.module.project.framework.datapermission.config;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRuleCustomizer;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import net.sf.jsqlparser.expression.Alias;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class ProjectDataPermissionConfigurationTest extends BaseMockitoUnitTest {

    @Mock
    private PermissionCommonApi permissionApi;

    @Test
    void shouldRegisterResourceTables() throws Exception {
        DeptDataPermissionRule rule = newCustomizedRule();

        assertTrue(rule.getTableNames().contains("project_base"));
        assertTrue(rule.getTableNames().contains("project_process_task"));
        assertTrue(rule.getTableNames().contains("project_work_report"));
        assertTrue(rule.getTableNames().contains("project_cost_apply"));
        assertTrue(rule.getTableNames().contains("project_material_requisition"));
        assertTrue(rule.getTableNames().contains("project_plan_approval"));
    }

    @Test
    void shouldRegisterProjectRelatedResourceTables() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();

        assertTrue(rule.getTableNames().contains("project_progress_record"));
        assertTrue(rule.getTableNames().contains("project_receipt_record"));
        assertTrue(rule.getTableNames().contains("project_cost_ledger"));
        assertTrue(rule.getTableNames().contains("project_stock_ledger"));
        assertTrue(rule.getTableNames().contains("project_delivery_signoff"));
        assertTrue(rule.getTableNames().contains("project_process_handover_review"));
        assertTrue(rule.getTableNames().contains("project_attachment_record"));
        assertTrue(rule.getTableNames().contains("project_acceptance_record"));
        assertTrue(rule.getTableNames().contains("project_acceptance_application"));
        assertTrue(rule.getTableNames().contains("project_rework_record"));
        assertTrue(rule.getTableNames().contains("project_product_inbound"));
        assertTrue(rule.getTableNames().contains("project_product_outbound"));
        assertTrue(rule.getTableNames().contains("project_warranty_case"));
    }

    @Test
    void shouldKeepContractTenantScopedWithoutInventingProjectOrDepartmentColumns() throws Exception {
        DeptDataPermissionRule deptRule = newCustomizedRule();
        DataPermissionRule resourceRule = newProjectResourceRule();

        assertFalse(deptRule.getTableNames().contains("project_contract"));
        assertFalse(resourceRule.getTableNames().contains("project_contract"));
        assertTrue(deptRule.getTableNames().contains("project_base"));
    }

    @Test
    void shouldRegisterAiResourceTables() throws Exception {
        DataPermissionRule rule = newProjectAiRule();

        assertTrue(rule.getTableNames().contains("project_ai_analysis_task"));
        assertTrue(rule.getTableNames().contains("project_ai_analysis_result"));
        assertTrue(rule.getTableNames().contains("project_ai_feedback"));
    }

    @Test
    void shouldFilterProjectOwnedResourceColumns() throws Exception {
        DeptDataPermissionRule rule = newCustomizedRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L, 20L))
                .setSelf(true);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertEquals("(p.owner_dept_id IN (10, 20) OR p.owner_user_id = 1)",
                    rule.getExpression("project_base", new Alias("p")).toString());
            assertEquals("(pt.owner_dept_id IN (10, 20) OR pt.owner_user_id = 1)",
                    rule.getExpression("project_process_task", new Alias("pt")).toString());
            assertEquals("(wr.report_dept_id IN (10, 20) OR wr.report_user_id = 1)",
                    rule.getExpression("project_work_report", new Alias("wr")).toString());
            assertEquals("(ca.applicant_dept_id IN (10, 20) OR ca.applicant_user_id = 1)",
                    rule.getExpression("project_cost_apply", new Alias("ca")).toString());
            assertEquals("(mr.applicant_dept_id IN (10, 20) OR mr.applicant_user_id = 1)",
                    rule.getExpression("project_material_requisition", new Alias("mr")).toString());
            assertEquals("(pa.applicant_dept_id IN (10, 20) OR pa.applicant_user_id = 1)",
                    rule.getExpression("project_plan_approval", new Alias("pa")).toString());
        }
    }

    @Test
    void shouldFilterProjectRelatedResourcesThroughVisibleProjects() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L, 20L))
                .setSelf(true);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String expected = "%s.project_id IN (SELECT pb.id FROM project_base pb "
                    + "WHERE (pb.owner_dept_id IN (10, 20) OR pb.owner_user_id = 1) AND pb.deleted = false)";
            assertEquals(String.format(expected, "pr"),
                    rule.getExpression("project_progress_record", new Alias("pr")).toString());
            assertEquals(String.format(expected, "rr"),
                    rule.getExpression("project_receipt_record", new Alias("rr")).toString());
            assertEquals(String.format(expected, "cl"),
                    rule.getExpression("project_cost_ledger", new Alias("cl")).toString());
            assertEquals(String.format(expected, "sl"),
                    rule.getExpression("project_stock_ledger", new Alias("sl")).toString());
            assertEquals(String.format(expected, "ds"),
                    rule.getExpression("project_delivery_signoff", new Alias("ds")).toString());
            assertEquals("(" + String.format(expected, "hr")
                            + " OR hr.status = 'pending' AND hr.reviewer_user_id = 1)",
                    rule.getExpression("project_process_handover_review", new Alias("hr")).toString());
            assertEquals(String.format(expected, "ar"),
                    rule.getExpression("project_attachment_record", new Alias("ar")).toString());
            assertEquals(String.format(expected, "ac"),
                    rule.getExpression("project_acceptance_record", new Alias("ac")).toString());
            assertEquals(String.format(expected, "aa"),
                    rule.getExpression("project_acceptance_application", new Alias("aa")).toString());
            assertEquals(String.format(expected, "rw"),
                    rule.getExpression("project_rework_record", new Alias("rw")).toString());
            assertEquals(String.format(expected, "pi"),
                    rule.getExpression("project_product_inbound", new Alias("pi")).toString());
            assertEquals(String.format(expected, "po"),
                    rule.getExpression("project_product_outbound", new Alias("po")).toString());
            assertEquals(String.format(expected, "wc"),
                    rule.getExpression("project_warranty_case", new Alias("wc")).toString());
        }
    }

    @Test
    void shouldSkipProjectRelatedResourcesForAllDataPermission() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO().setAll(true));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertNull(rule.getExpression("project_cost_ledger", new Alias("cl")));
        }
    }

    @Test
    void shouldDenyProjectRelatedResourcesWithoutDeptAndSelfPermission() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO().setSelf(null));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertEquals("null = null", rule.getExpression("project_cost_ledger", new Alias("cl")).toString());
        }
    }

    @Test
    void shouldAllowPendingHandoverForAssignedReviewerOutsideProjectScope() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO().setSelf(null));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertEquals("hr.status = 'pending' AND hr.reviewer_user_id = 1",
                    rule.getExpression("project_process_handover_review", new Alias("hr")).toString());
        }
    }

    @Test
    void shouldKeepHandoverHistoryScopedWhileAllowingAssignedPendingReview() throws Exception {
        DataPermissionRule rule = newProjectResourceRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L)).setSelf(false));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String expression = rule.getExpression(
                    "project_process_handover_review", new Alias("hr")).toString();
            assertTrue(expression.contains("hr.project_id IN (SELECT pb.id FROM project_base pb "
                    + "WHERE pb.owner_dept_id IN (10) AND pb.deleted = false)"));
            assertTrue(expression.contains("hr.status = 'pending' AND hr.reviewer_user_id = 1"));
            assertTrue(expression.contains(" OR "));
        }
    }

    @Test
    void shouldFilterAiResourcesThroughTargetBusinessObjectVisibility() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L, 20L))
                .setSelf(true);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);
        TenantContextHolder.setTenantId(164L);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String expression = rule.getExpression("project_ai_analysis_result", new Alias("ai")).toString();
            assertTrue(expression.contains("ai.biz_type = 'project'"));
            assertTrue(expression.contains("ai.biz_id IN (SELECT pb.id FROM project_base pb "
                    + "WHERE (pb.owner_dept_id IN (10, 20) OR pb.owner_user_id = 1) AND pb.deleted = false)"));
            assertTrue(expression.contains("ai.biz_type = 'cost_apply'"));
            assertTrue(expression.contains("ai.biz_id IN (SELECT ca.id FROM project_cost_apply ca "
                    + "WHERE (ca.applicant_dept_id IN (10, 20) OR ca.applicant_user_id = 1) AND ca.deleted = false)"));
            assertTrue(expression.contains("ai.biz_type = 'material_requisition'"));
            assertTrue(expression.contains("ai.biz_id IN (SELECT mr.id FROM project_material_requisition mr "
                    + "WHERE (mr.applicant_dept_id IN (10, 20) OR mr.applicant_user_id = 1) AND mr.deleted = false)"));
            assertTrue(expression.contains("ai.biz_type IN ('inventory', 'report')"));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void shouldDenyAiResourcesWithoutDeptAndSelfPermission() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO().setSelf(null));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertEquals("null = null", rule.getExpression("project_ai_analysis_result", new Alias("ai")).toString());
        }
    }

    @Test
    void shouldScopeSnapshotTasksToCurrentTenantAndCurrentUserScope() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(20L, 10L)).setSelf(true);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);
        TenantContextHolder.setTenantId(164L);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String expression = rule.getExpression("project_ai_analysis_task", new Alias("ai")).toString();
            String scopeKey = snapshotScopeKey(164L, 1L, permission);
            assertTrue(expression.contains("ai.biz_type = 'AI_ANALYSIS'"));
            assertTrue(expression.contains("ai.scope_key = '" + scopeKey + "'"));
            assertTrue(expression.contains("ai.tenant_id = 164"));
            assertTrue(expression.contains("ai.scope_user_id IS NOT NULL"));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void shouldScopeSnapshotResultsAndFeedbackThroughActiveSnapshotTask() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setDeptIds(CollUtil.newLinkedHashSet(10L)).setSelf(false);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);
        TenantContextHolder.setTenantId(164L);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String scopeKey = snapshotScopeKey(164L, 1L, permission);
            for (String table : new String[]{"project_ai_analysis_result", "project_ai_feedback"}) {
                String expression = rule.getExpression(table, new Alias("ai")).toString();
                assertTrue(expression.contains("ai.task_id IN (SELECT st.id FROM project_ai_analysis_task st"));
                assertTrue(expression.contains("st.biz_type = 'AI_ANALYSIS'"));
                assertTrue(expression.contains("st.scope_key = '" + scopeKey + "'"));
                assertTrue(expression.contains("st.tenant_id = 164"));
                assertTrue(expression.contains("st.deleted = false"));
                assertTrue(expression.contains("st.scope_user_id IS NOT NULL"));
                assertTrue(expression.contains("ai.tenant_id = 164"));
                assertTrue(expression.contains("ai.deleted = false"));
            }
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void shouldKeepSnapshotsScopedEvenForAllDataPermission() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO().setAll(true);
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(permission);
        TenantContextHolder.setTenantId(164L);

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            String expression = rule.getExpression("project_ai_analysis_task", new Alias("ai")).toString();
            String scopeKey = snapshotScopeKey(164L, 1L, permission);
            assertTrue(expression.contains("ai.biz_type <> 'AI_ANALYSIS'"));
            assertTrue(expression.contains("ai.biz_type = 'AI_ANALYSIS'"));
            assertTrue(expression.contains("ai.scope_key = '" + scopeKey + "'"));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void shouldFailClosedForSnapshotRowsWithoutTenantContext() throws Exception {
        DataPermissionRule rule = newProjectAiRule();
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(UserTypeEnum.ADMIN.getValue());
        when(permissionApi.getDeptDataPermission(eq(1L))).thenReturn(new DeptDataPermissionRespDTO().setSelf(true));

        try (MockedStatic<SecurityFrameworkUtils> mocked = mockStatic(SecurityFrameworkUtils.class)) {
            mocked.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);

            assertThrows(NullPointerException.class,
                    () -> rule.getExpression("project_ai_analysis_task", new Alias("ai")));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private String snapshotScopeKey(Long tenantId, Long userId, DeptDataPermissionRespDTO permission) {
        String canonical = "all=" + Boolean.TRUE.equals(permission.getAll())
                + ";self=" + Boolean.TRUE.equals(permission.getSelf())
                + ";selfUser=" + (!Boolean.TRUE.equals(permission.getAll())
                && Boolean.TRUE.equals(permission.getSelf()) ? userId : "-")
                + ";depts=" + new java.util.TreeSet<>(permission.getDeptIds());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hash = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                hash.append(String.format("%02x", item & 0xff));
            }
            return tenantId + ":" + hash;
        } catch (NoSuchAlgorithmException ex) {
            throw new AssertionError(ex);
        }
    }

    private DeptDataPermissionRule newCustomizedRule() throws Exception {
        Class<?> configurationClass = Class.forName(
                "cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration");
        Object configuration = configurationClass.getDeclaredConstructor().newInstance();
        Method method = configurationClass.getDeclaredMethod("projectDeptDataPermissionRuleCustomizer");
        DeptDataPermissionRuleCustomizer customizer = (DeptDataPermissionRuleCustomizer) method.invoke(configuration);
        DeptDataPermissionRule rule = new DeptDataPermissionRule(permissionApi);
        customizer.customize(rule);
        return rule;
    }

    private DataPermissionRule newProjectResourceRule() throws Exception {
        Class<?> configurationClass = Class.forName(
                "cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration");
        Object configuration = configurationClass.getDeclaredConstructor().newInstance();
        Method method = configurationClass.getDeclaredMethod("projectResourceDataPermissionRule", PermissionCommonApi.class);
        return (DataPermissionRule) method.invoke(configuration, permissionApi);
    }

    private DataPermissionRule newProjectAiRule() throws Exception {
        Class<?> configurationClass = Class.forName(
                "cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration");
        Object configuration = configurationClass.getDeclaredConstructor().newInstance();
        Method method = configurationClass.getDeclaredMethod("projectAiDataPermissionRule", PermissionCommonApi.class);
        return (DataPermissionRule) method.invoke(configuration, permissionApi);
    }

}
