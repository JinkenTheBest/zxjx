package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiTaskStatusEnum;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Application orchestration for tenant/data-scope keyed AI dashboard snapshots.
 */
@Service
@Validated
public class ProjectAiSnapshotApplicationService {

    public static final String DAILY_TRIGGER = "daily_snapshot";
    public static final String MANUAL_TRIGGER = "manual_refresh";
    public static final String REPORT_ANALYSIS_FAILED = "REPORT_ANALYSIS_FAILED";
    public static final String SNAPSHOT_EXECUTION_FAILED = "SNAPSHOT_EXECUTION_FAILED";

    @Resource
    private ProjectAiSnapshotLockService lockService;
    @Resource
    private ProjectAiAnalysisResultMapper resultMapper;
    @Resource
    private PermissionCommonApi permissionApi;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    @Lazy
    private ProjectAiSnapshotExecutorService snapshotExecutorService;

    public SnapshotScope buildSnapshotScope(Long tenantId, Long userId, DeptDataPermissionRespDTO permission) {
        if (tenantId == null || userId == null || permission == null) {
            throw snapshotExecutionFailure();
        }
        Set<Long> deptIds = permission.getDeptIds() == null
                ? Collections.emptySet() : new TreeSet<>(permission.getDeptIds());
        boolean all = Boolean.TRUE.equals(permission.getAll());
        boolean self = Boolean.TRUE.equals(permission.getSelf());
        String canonical = "all=" + all
                + ";self=" + self
                + ";selfUser=" + (!all && self ? userId : "-")
                + ";depts=" + deptIds;
        return new SnapshotScope(tenantId, userId, tenantId + ":" + sha256(canonical));
    }

    @DataPermission(enable = false)
    public ProjectAiAnalysisTaskDO refreshCurrentUser(LocalDate snapshotDate) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            throw snapshotExecutionFailure();
        }
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        DeptDataPermissionRespDTO permission = permissionApi.getDeptDataPermission(userId);
        ProjectAiAnalysisTaskDO task = requestSnapshot(buildSnapshotScope(tenantId, userId, permission),
                snapshotDate, MANUAL_TRIGGER);
        return snapshotExecutorService.executeSnapshot(task);
    }

    @DataPermission(enable = false)
    public ProjectAiAnalysisTaskDO requestSnapshot(SnapshotScope scope, LocalDate snapshotDate,
                                                    String triggerType) {
        if (scope == null || snapshotDate == null || triggerType == null || triggerType.trim().isEmpty()) {
            throw new IllegalArgumentException("AI snapshot scope, date and trigger type are required");
        }
        if (!DAILY_TRIGGER.equals(triggerType) && !MANUAL_TRIGGER.equals(triggerType)) {
            throw new IllegalArgumentException("Unsupported AI snapshot trigger type: " + triggerType);
        }
        return lockService.acquire(scope, snapshotDate, triggerType);
    }

    @DataPermission(enable = false)
    public int enqueueDailySnapshots(LocalDate snapshotDate) {
        try {
            List<AdminUserDO> users = adminUserService.getUserListAll();
            if (users == null) {
                throw snapshotExecutionFailure();
            }
            Map<String, SnapshotScope> scopes = new LinkedHashMap<>();
            Long tenantId = TenantContextHolder.getRequiredTenantId();
            for (AdminUserDO user : users) {
                if (user == null || !CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus())) {
                    continue;
                }
                DeptDataPermissionRespDTO permission = permissionApi.getDeptDataPermission(user.getId());
                SnapshotScope scope = buildSnapshotScope(tenantId, user.getId(), permission);
                scopes.putIfAbsent(scope.getScopeKey(), scope);
            }
            for (SnapshotScope scope : scopes.values()) {
                requestSnapshot(scope, snapshotDate, DAILY_TRIGGER);
            }
            return scopes.size();
        } catch (RuntimeException ignored) {
            throw snapshotExecutionFailure();
        }
    }

    @Transactional(rollbackFor = Exception.class)
    @DataPermission(enable = false)
    public boolean completeSnapshot(ProjectAiAnalysisTaskDO task, ProjectAiTaskStatusEnum status,
                                    String summary, Map<String, Object> resultJson,
                                    Map<String, Object> evidenceJson) {
        if (status != ProjectAiTaskStatusEnum.SUCCESS && status != ProjectAiTaskStatusEnum.PARTIAL) {
            throw new IllegalArgumentException("AI snapshot completion requires success or partial status");
        }
        if (!lockService.transitionToTerminal(task, status, null)) {
            return false;
        }
        resultMapper.insert(ProjectAiAnalysisResultDO.builder()
                .taskId(task.getId()).bizType(task.getBizType()).bizId(task.getBizId())
                .summary(summary == null ? "" : summary)
                .resultJson(resultJson == null ? new LinkedHashMap<>() : resultJson)
                .evidenceJson(evidenceJson == null ? new LinkedHashMap<>() : evidenceJson)
                .modelName("snapshot-lifecycle-v1")
                .build());
        return true;
    }

    @DataPermission(enable = false)
    public boolean failSnapshot(ProjectAiAnalysisTaskDO task, String errorMessage) {
        if (errorMessage == null || errorMessage.trim().isEmpty()) {
            throw snapshotExecutionFailure();
        }
        return lockService.transitionToTerminal(task, ProjectAiTaskStatusEnum.FAILED, errorMessage);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format("%02x", item & 0xff));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable for AI snapshot scope", ex);
        }
    }

    private IllegalStateException snapshotExecutionFailure() {
        return new IllegalStateException(SNAPSHOT_EXECUTION_FAILED);
    }

    public static final class SnapshotScope {

        private final Long tenantId;
        private final Long userId;
        private final String scopeKey;

        public SnapshotScope(Long tenantId, Long userId, String scopeKey) {
            this.tenantId = tenantId;
            this.userId = userId;
            this.scopeKey = scopeKey;
        }

        public Long getTenantId() {
            return tenantId;
        }

        public String getScopeKey() {
            return scopeKey;
        }

        public Long getUserId() {
            return userId;
        }

    }

}
