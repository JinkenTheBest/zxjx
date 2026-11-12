package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.enums.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 加工初验的内部应用入口；末道完成事务由调用方负责，此处不授予任何质检权限。 */
@Service
public class ProjectProcessingInitialApplicationService {
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectProcessTaskMapper taskMapper;
    @Resource private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource private ProjectAcceptanceApplicationCapacityService capacityService;
    @Resource private ProjectOperationLogService operationLogService;

    @Transactional(rollbackFor = Exception.class)
    public Long create(Long operatorUserId, Long processTaskId) {
        return createOrFind(operatorUserId, processTaskId, false);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long findExisting(Long operatorUserId, Long processTaskId) {
        return createOrFind(operatorUserId, processTaskId, true);
    }

    private Long createOrFind(Long operatorUserId, Long processTaskId, boolean existingRequired) {
        if (operatorUserId == null || processTaskId == null) throw invalidParamException("加工初验发起失败：操作人或末道工序不能为空");
        ProjectProcessTaskDO snapshot = taskMapper.selectById(processTaskId);
        if (snapshot == null) throw invalidParamException("加工初验发起失败：来源工序不存在或无权访问");
        ProjectBaseDO project = projectMapper.selectByIdForApplicationForUpdate(snapshot.getProjectId());
        if (project == null || !ProjectTypeEnum.PROCESS.getType().equals(project.getProjectType())) {
            throw invalidParamException("加工初验发起失败：只支持加工项目");
        }
        ProjectProcessTaskDO task = taskMapper.selectByIdForUpdate(processTaskId);
        if (task == null || !project.getId().equals(task.getProjectId()) || taskMapper.selectNextTask(task) != null
                || !ProjectProcessStatusEnum.FINISHED.getStatus().equals(task.getStatus())) {
            throw invalidParamException("加工初验发起失败：来源必须是已完成的末道工序");
        }
        if (task.getTargetQty() == null || project.getProductQty() == null
                || task.getTargetQty().compareTo(project.getProductQty()) != 0) {
            throw invalidParamException("加工初验发起失败：冻结末道数量必须等于项目数量");
        }
        ProjectAcceptanceApplicationDO existing = applicationMapper.selectInitialForUpdate(project.getId());
        if (existing != null) return existing.getId();
        if (existingRequired) throw invalidParamException("加工初验定位失败：已完成末道没有对应初验单，请核对");
        if (!ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus().equals(project.getStatus())) {
            throw invalidParamException("加工初验发起失败：项目尚未进入待验收状态");
        }
        capacityService.validateAvailable(project, task.getTargetQty());
        ProjectAcceptanceApplicationDO application = ProjectAcceptanceApplicationDO.builder()
                .acceptanceNo("YA-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20))
                .projectId(project.getId()).processTaskId(task.getId()).roundNo(1)
                .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType()).applicantUserId(operatorUserId)
                .applyTime(LocalDateTime.now()).status(ProjectAcceptanceApplicationStatusEnum.SUBMITTED.getStatus())
                .batchQty(task.getTargetQty()).fullRework(false).build();
        if (applicationMapper.insert(application) != 1 || application.getId() == null) {
            throw invalidParamException("加工初验发起失败：申请保存未完成");
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", application.getId()); after.put("acceptanceNo", application.getAcceptanceNo());
        after.put("projectId", project.getId()); after.put("processTaskId", task.getId());
        after.put("batchQty", application.getBatchQty()); after.put("status", application.getStatus());
        after.put("applicantUserId", operatorUserId);
        operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_acceptance_application").bizId(application.getId()).projectId(project.getId())
                .actionType("acceptance_application_create").actionName("末道完成发起加工初验")
                .operatorUserId(operatorUserId).beforeSnapshot(Collections.singletonMap("applicationExists", false))
                .afterSnapshot(after).build());
        return application.getId();
    }
}
