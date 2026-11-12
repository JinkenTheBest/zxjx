package cn.iocoder.yudao.module.project.service.technical;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 技术负责人和真实确认人名称展示；不重建或推断审核事实。 */
@Component
public class ProjectTechnicalPrepareResponseAssembler {

    private static final String OBJECT_CODE = "project_technical_prepare";
    private static final String CONFIRM_ACTION = "technical_confirm";

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomerAssociationService customerAssociationService;

    public void fill(List<ProjectTechnicalPrepareRespVO> responses) {
        fillProjects(responses);
        List<Long> userIds = responses.stream()
                .flatMap(response -> Stream.of(response.getTechnicalOwnerUserId(), response.getConfirmUserId()))
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return;
        }
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(userIds);
        for (ProjectTechnicalPrepareRespVO response : responses) {
            AdminUserRespDTO owner = users.get(response.getTechnicalOwnerUserId());
            if (owner != null) {
                response.setTechnicalOwnerUserName(owner.getNickname());
            }
            AdminUserRespDTO confirmer = users.get(response.getConfirmUserId());
            if (confirmer != null) {
                response.setConfirmUserName(confirmer.getNickname());
            }
        }
        fillConfirmationReasons(responses);
    }

    private void fillProjects(List<ProjectTechnicalPrepareRespVO> responses) {
        List<Long> ids = responses.stream().map(ProjectTechnicalPrepareRespVO::getProjectId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return;
        // 保留项目查询的数据权限；客户名复用档案实时装配，不使用旧名称快照。
        List<ProjectBaseDO> projects = projectBaseMapper.selectBatchIds(ids);
        customerAssociationService.fillProjectNames(projects);
        Map<Long, ProjectBaseDO> byId = projects.stream().collect(Collectors.toMap(ProjectBaseDO::getId, p -> p));
        for (ProjectTechnicalPrepareRespVO response : responses) {
            ProjectBaseDO project = byId.get(response.getProjectId());
            if (project == null) continue;
            response.setProjectCode(project.getProjectCode());
            response.setProjectName(project.getProjectName());
            response.setProjectType(project.getProjectType());
            response.setCustomerName(project.getCustomerName());
            response.setProductQty(project.getProductQty());
        }
    }

    private void fillConfirmationReasons(List<ProjectTechnicalPrepareRespVO> responses) {
        List<Long> ids = responses.stream().filter(response -> response.getConfirmUserId() != null
                        && response.getConfirmTime() != null)
                .map(ProjectTechnicalPrepareRespVO::getId).filter(Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return;
        }
        // 仅查询当前响应所引用单据的精确确认日志；保留普通 Mapper 的项目数据权限过滤。
        List<ProjectOperationLogDO> logs = projectOperationLogMapper.selectList(new QueryWrapper<ProjectOperationLogDO>()
                .select("id", "object_code", "action_type", "biz_id", "project_id", "operator_user_id", "reason", "after_snapshot")
                .eq("tenant_id", TenantContextHolder.getRequiredTenantId())
                .eq("object_code", OBJECT_CODE).eq("action_type", CONFIRM_ACTION).in("biz_id", ids));
        Map<Long, List<ProjectOperationLogDO>> logsById = logs.stream()
                .collect(Collectors.groupingBy(ProjectOperationLogDO::getBizId));
        for (ProjectTechnicalPrepareRespVO response : responses) {
            List<ProjectOperationLogDO> matching = logsById.getOrDefault(response.getId(), Collections.emptyList())
                    .stream().filter(log -> matchesConfirmation(response, log)).collect(Collectors.toList());
            if (matching.size() > 1) {
                throw new IllegalStateException("Ambiguous technical confirmation logs for " + response.getId());
            }
            if (matching.size() == 1) {
                response.setConfirmReason(matching.get(0).getReason());
            }
        }
    }

    private boolean matchesConfirmation(ProjectTechnicalPrepareRespVO response, ProjectOperationLogDO log) {
        if (response.getConfirmUserId() == null || response.getConfirmTime() == null
                || !OBJECT_CODE.equals(log.getObjectCode()) || !CONFIRM_ACTION.equals(log.getActionType())
                || !Objects.equals(response.getProjectId(), log.getProjectId())
                || !Objects.equals(response.getConfirmUserId(), log.getOperatorUserId())
                || log.getAfterSnapshot() == null) {
            return false;
        }
        Map<String, Object> snapshot = log.getAfterSnapshot();
        if (!ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus().equals(snapshot.get("status"))
                || !Objects.equals(response.getId(), JsonUtils.convertObject(snapshot.get("id"), Long.class))
                || !Objects.equals(response.getProjectId(), JsonUtils.convertObject(snapshot.get("projectId"), Long.class))
                || !Objects.equals(response.getConfirmUserId(), JsonUtils.convertObject(snapshot.get("confirmUserId"), Long.class))) {
            return false;
        }
        LocalDateTime snapshotTime = JsonUtils.convertObject(snapshot.get("confirmTime"), LocalDateTime.class);
        if (snapshotTime == null) {
            return false;
        }
        // 单据为 DATETIME(0)，快照保留毫秒；兼容数据库/驱动的截断和舍入，多个候选则显式报错。
        LocalDateTime confirmTime = response.getConfirmTime();
        return confirmTime.equals(snapshotTime) || confirmTime.equals(snapshotTime.withNano(0))
                || confirmTime.equals(snapshotTime.plusNanos(500_000_000).withNano(0));
    }
}
