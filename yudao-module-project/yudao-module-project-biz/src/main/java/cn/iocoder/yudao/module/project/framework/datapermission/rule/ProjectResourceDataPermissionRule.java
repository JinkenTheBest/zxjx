package cn.iocoder.yudao.module.project.framework.datapermission.rule;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Filters project child resources through visible project ownership.
 */
@RequiredArgsConstructor
public class ProjectResourceDataPermissionRule implements DataPermissionRule {

    private static final String CONTEXT_KEY = ProjectResourceDataPermissionRule.class.getSimpleName();
    private static final String HANDOVER_TABLE_NAME = "project_process_handover_review";
    private static final String PURCHASE_INBOUND_TABLE_NAME = "project_purchase_inbound";

    private static final Set<String> TABLE_NAMES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "project_progress_record",
            "project_receipt_record",
            "project_outsourcing_order",
            "project_outsourcing_issue",
            "project_outsourcing_receipt",
            "project_outsourcing_reconciliation",
            "project_cost_ledger",
            "project_stock_ledger",
            "project_delivery_signoff",
            HANDOVER_TABLE_NAME,
            "project_attachment_record",
            "project_acceptance_record",
            "project_acceptance_application",
            "project_rework_record",
            "project_product_inbound",
            "project_purchase_inbound",
            "project_product_outbound",
            "project_warranty_case",
            "project_operation_log"
    )));

    private final PermissionCommonApi permissionApi;

    @Override
    public Set<String> getTableNames() {
        return TABLE_NAMES;
    }

    @Override
    public Expression getExpression(String tableName, Alias tableAlias) {
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null) {
            return null;
        }
        if (!Objects.equals(loginUser.getUserType(), UserTypeEnum.ADMIN.getValue())) {
            return null;
        }

        DeptDataPermissionRespDTO deptDataPermission = loginUser.getContext(CONTEXT_KEY,
                DeptDataPermissionRespDTO.class);
        if (deptDataPermission == null) {
            deptDataPermission = permissionApi.getDeptDataPermission(loginUser.getId());
            if (deptDataPermission == null) {
                String alias = tableAlias == null ? null : tableAlias.getName();
                throw new IllegalStateException(String.format(
                        "LoginUser(%d) Table(%s/%s) has no dept data permission",
                        loginUser.getId(), tableName, alias));
            }
            loginUser.setContext(CONTEXT_KEY, deptDataPermission);
        }

        if (Boolean.TRUE.equals(deptDataPermission.getAll())) {
            return null;
        }
        if (CollUtil.isEmpty(deptDataPermission.getDeptIds())
                && Boolean.FALSE.equals(deptDataPermission.getSelf())) {
            return isHandoverTable(tableName)
                    ? handoverReviewerExpression(tableName, tableAlias, loginUser.getId())
                    : emptyProjectScopeExpression(tableName, tableAlias);
        }

        List<String> projectFilters = new ArrayList<>(2);
        if (CollUtil.isNotEmpty(deptDataPermission.getDeptIds())) {
            String deptIds = deptDataPermission.getDeptIds().stream()
                    .sorted()
                    .map(String::valueOf)
                    .collect(Collectors.joining(", "));
            projectFilters.add("pb.owner_dept_id IN (" + deptIds + ")");
        }
        if (Boolean.TRUE.equals(deptDataPermission.getSelf())) {
            projectFilters.add("pb.owner_user_id = " + loginUser.getId());
        }
        if (projectFilters.isEmpty()) {
            return isHandoverTable(tableName)
                    ? handoverReviewerExpression(tableName, tableAlias, loginUser.getId())
                    : emptyProjectScopeExpression(tableName, tableAlias);
        }

        String projectCondition = projectFilters.size() == 1
                ? projectFilters.get(0) : "(" + String.join(" OR ", projectFilters) + ")";
        String expression = MyBatisUtils.buildColumn(tableName, tableAlias, "project_id")
                + " IN (SELECT pb.id FROM project_base pb WHERE " + projectCondition + " AND pb.deleted = false)";
        if (isHandoverTable(tableName)) {
            expression = "(" + expression + " OR "
                    + handoverReviewerCondition(tableName, tableAlias, loginUser.getId()) + ")";
        } else if (PURCHASE_INBOUND_TABLE_NAME.equalsIgnoreCase(tableName)) {
            expression = "(" + expression + " OR " + companyInboundCondition(tableName, tableAlias) + ")";
        }
        return parseExpression(expression);
    }

    private static boolean isHandoverTable(String tableName) {
        return HANDOVER_TABLE_NAME.equalsIgnoreCase(tableName);
    }

    private static Expression handoverReviewerExpression(String tableName, Alias tableAlias, Long loginUserId) {
        return parseExpression(handoverReviewerCondition(tableName, tableAlias, loginUserId));
    }

    private static String handoverReviewerCondition(String tableName, Alias tableAlias, Long loginUserId) {
        return MyBatisUtils.buildColumn(tableName, tableAlias, "status") + " = 'pending' AND "
                + MyBatisUtils.buildColumn(tableName, tableAlias, "reviewer_user_id") + " = " + loginUserId;
    }

    private static Expression noPermissionExpression() {
        return new EqualsTo(null, null);
    }

    /** 公司采购入库沿入库菜单授权；不放开其它空项目资源。租户过滤仍由租户插件处理。 */
    private static Expression emptyProjectScopeExpression(String tableName, Alias tableAlias) {
        return PURCHASE_INBOUND_TABLE_NAME.equalsIgnoreCase(tableName)
                ? parseExpression(companyInboundCondition(tableName, tableAlias)) : noPermissionExpression();
    }

    private static String companyInboundCondition(String tableName, Alias tableAlias) {
        return MyBatisUtils.buildColumn(tableName, tableAlias, "project_id") + " IS NULL";
    }

    private static Expression parseExpression(String expression) {
        try {
            return CCJSqlParserUtil.parseCondExpression(expression);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build project resource data permission: " + expression, ex);
        }
    }

}
