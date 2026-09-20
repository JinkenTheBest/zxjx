package cn.iocoder.yudao.module.project.framework.datapermission.rule;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Filters generic AI rows by their target business resource.
 */
@RequiredArgsConstructor
public class ProjectAiDataPermissionRule implements DataPermissionRule {

    private static final String CONTEXT_KEY = ProjectAiDataPermissionRule.class.getSimpleName();
    private static final String BIZ_TYPE_INVENTORY = "inventory";

    private static final Set<String> TABLE_NAMES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "project_ai_analysis_task",
            "project_ai_analysis_result",
            "project_ai_feedback"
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

        DeptDataPermissionRespDTO permission = loginUser.getContext(CONTEXT_KEY, DeptDataPermissionRespDTO.class);
        if (permission == null) {
            permission = permissionApi.getDeptDataPermission(loginUser.getId());
            if (permission == null) {
                String alias = tableAlias == null ? null : tableAlias.getName();
                throw new IllegalStateException(String.format(
                        "LoginUser(%d) Table(%s/%s) has no dept data permission",
                        loginUser.getId(), tableName, alias));
            }
            loginUser.setContext(CONTEXT_KEY, permission);
        }

        boolean all = Boolean.TRUE.equals(permission.getAll());
        if (!all && CollUtil.isEmpty(permission.getDeptIds()) && !Boolean.TRUE.equals(permission.getSelf())) {
            return noPermissionExpression();
        }

        Long tenantId = TenantContextHolder.getRequiredTenantId();
        String snapshotExpression = buildSnapshotExpression(tableName, tableAlias, permission,
                loginUser.getId(), tenantId);
        if (Boolean.TRUE.equals(permission.getAll())) {
            String bizTypeColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "biz_type").toString();
            return parseExpression("(" + bizTypeColumn + " IS NULL OR " + bizTypeColumn
                    + " <> 'AI_ANALYSIS' OR " + snapshotExpression + ")");
        }

        List<String> resourceExpressions = new ArrayList<>();
        resourceExpressions.add(buildProjectExpression(tableName, tableAlias, permission, loginUser.getId()));
        resourceExpressions.add(buildCostApplyExpression(tableName, tableAlias, permission, loginUser.getId()));
        resourceExpressions.add(buildMaterialRequisitionExpression(tableName, tableAlias, permission, loginUser.getId()));
        resourceExpressions.add(buildRoleScopedExpression(tableName, tableAlias));
        resourceExpressions.add(snapshotExpression);
        return parseExpression("(" + String.join(" OR ", resourceExpressions) + ")");
    }

    private static String buildSnapshotExpression(String tableName, Alias tableAlias,
                                                   DeptDataPermissionRespDTO permission, Long userId,
                                                   Long tenantId) {
        String bizTypeColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "biz_type").toString();
        String tenantColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "tenant_id").toString();
        String deletedColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "deleted").toString();
        String scopeKey = buildSnapshotScopeKey(tenantId, userId, permission);
        if ("project_ai_analysis_task".equals(tableName)) {
            String scopeUserColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "scope_user_id").toString();
            String scopeKeyColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "scope_key").toString();
            return "(" + bizTypeColumn + " = '" + ProjectBizTypeConstants.AI_ANALYSIS + "' AND "
                    + scopeKeyColumn + " = '" + scopeKey + "' AND " + tenantColumn + " = " + tenantId
                    + " AND " + deletedColumn + " = false AND " + scopeUserColumn + " IS NOT NULL)";
        }
        String taskIdColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "task_id").toString();
        return "(" + bizTypeColumn + " = '" + ProjectBizTypeConstants.AI_ANALYSIS + "' AND "
                + tenantColumn + " = " + tenantId + " AND " + deletedColumn + " = false AND "
                + taskIdColumn + " IN (SELECT st.id FROM project_ai_analysis_task st WHERE st.biz_type = '"
                + ProjectBizTypeConstants.AI_ANALYSIS + "' AND st.tenant_id = " + tenantId
                + " AND st.scope_key = '" + scopeKey
                + "' AND st.deleted = false AND st.scope_user_id IS NOT NULL))";
    }

    private static String buildSnapshotScopeKey(Long tenantId, Long userId,
                                                DeptDataPermissionRespDTO permission) {
        Set<Long> deptIds = permission.getDeptIds() == null
                ? Collections.emptySet() : new TreeSet<>(permission.getDeptIds());
        boolean all = Boolean.TRUE.equals(permission.getAll());
        boolean self = Boolean.TRUE.equals(permission.getSelf());
        String canonical = "all=" + all
                + ";self=" + self
                + ";selfUser=" + (!all && self ? userId : "-")
                + ";depts=" + deptIds;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hash = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                hash.append(String.format("%02x", item & 0xff));
            }
            return tenantId + ":" + hash;
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable for project AI data permission", ex);
        }
    }

    private static String buildProjectExpression(String tableName, Alias tableAlias,
                                                 DeptDataPermissionRespDTO permission, Long userId) {
        return buildBizExpression(tableName, tableAlias, ProjectBizTypeConstants.PROJECT,
                "project_base", "pb", "owner_dept_id", "owner_user_id", permission, userId);
    }

    private static String buildCostApplyExpression(String tableName, Alias tableAlias,
                                                   DeptDataPermissionRespDTO permission, Long userId) {
        return buildBizExpression(tableName, tableAlias, ProjectBizTypeConstants.COST_APPLY,
                "project_cost_apply", "ca", "applicant_dept_id", "applicant_user_id", permission, userId);
    }

    private static String buildMaterialRequisitionExpression(String tableName, Alias tableAlias,
                                                             DeptDataPermissionRespDTO permission, Long userId) {
        return buildBizExpression(tableName, tableAlias, ProjectBizTypeConstants.MATERIAL_REQUISITION,
                "project_material_requisition", "mr", "applicant_dept_id", "applicant_user_id", permission, userId);
    }

    private static String buildBizExpression(String tableName, Alias tableAlias, String bizType,
                                             String targetTableName, String targetAlias,
                                             String deptColumnName, String userColumnName,
                                             DeptDataPermissionRespDTO permission, Long userId) {
        String bizTypeColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "biz_type").toString();
        String bizIdColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "biz_id").toString();
        return "(" + bizTypeColumn + " = '" + bizType + "' AND " + bizIdColumn
                + " IN (SELECT " + targetAlias + ".id FROM " + targetTableName + " " + targetAlias
                + " WHERE " + buildOwnerCondition(targetAlias, deptColumnName, userColumnName, permission, userId)
                + " AND " + targetAlias + ".deleted = false))";
    }

    private static String buildRoleScopedExpression(String tableName, Alias tableAlias) {
        String bizTypeColumn = MyBatisUtils.buildColumn(tableName, tableAlias, "biz_type").toString();
        return bizTypeColumn + " IN ('" + BIZ_TYPE_INVENTORY + "', '" + ProjectBizTypeConstants.REPORT + "')";
    }

    private static String buildOwnerCondition(String tableAlias, String deptColumnName, String userColumnName,
                                              DeptDataPermissionRespDTO permission, Long userId) {
        List<String> conditions = new ArrayList<>(2);
        if (CollUtil.isNotEmpty(permission.getDeptIds())) {
            String deptIds = permission.getDeptIds().stream()
                    .sorted()
                    .map(String::valueOf)
                    .collect(Collectors.joining(", "));
            conditions.add(tableAlias + "." + deptColumnName + " IN (" + deptIds + ")");
        }
        if (Boolean.TRUE.equals(permission.getSelf())) {
            conditions.add(tableAlias + "." + userColumnName + " = " + userId);
        }
        return conditions.size() == 1 ? conditions.get(0) : "(" + String.join(" OR ", conditions) + ")";
    }

    private static Expression noPermissionExpression() {
        return new EqualsTo(null, null);
    }

    private static Expression parseExpression(String expression) {
        try {
            return CCJSqlParserUtil.parseCondExpression(expression);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build project AI data permission: " + expression, ex);
        }
    }

}
