package cn.iocoder.yudao.module.project.service.technical;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_INCOMPLETE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.TECHNICAL_PREPARE_STATUS_INVALID;

@Service
@Validated
@lombok.extern.slf4j.Slf4j
public class ProjectTechnicalPrepareServiceImpl implements ProjectTechnicalPrepareService {

    private static final String OBJECT_CODE = "project_technical_prepare";

    @Resource
    private ProjectTechnicalPrepareMapper projectTechnicalPrepareMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectLifecycleService projectLifecycleService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public ProjectTechnicalPrepareDO getLatestByProject(Long projectId) {
        try {
            if (projectBaseMapper.selectById(projectId) == null) {
                log.warn("项目技术资料查询失败：项目不存在或无权查看，项目编号={}", projectId);
                throw exception(PROJECT_NOT_EXISTS);
            }
            // 每次读取当前生效记录；没有技术准备是正常结果，不阻塞维修业务。
            return projectTechnicalPrepareMapper.selectConfirmedByProjectId(projectId);
        } catch (org.springframework.dao.DataAccessException ex) {
            log.error("项目技术资料查询失败：数据库读取异常，项目编号={}", projectId, ex);
            throw exception(TECHNICAL_PREPARE_STATUS_INVALID).setMessage("项目技术资料查询失败，请重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTechnicalPrepare(Long operatorUserId, ProjectTechnicalPrepareSaveReqVO createReqVO) {
        validateOperatorUserId(operatorUserId);
        ProjectBaseDO project = validateProjectExists(createReqVO.getProjectId());
        if (!projectTechnicalPrepareMapper.selectUploadedByProjectIds(
                Collections.singletonList(project.getId())).isEmpty()) {
            throw exception(TECHNICAL_PREPARE_STATUS_INVALID).setMessage("该项目已上传技术准备，请编辑已有记录");
        }
        validatePrepareNoUnique(null, createReqVO.getPrepareNo());
        ProjectTechnicalPrepareDO prepare = BeanUtils.toBean(createReqVO, ProjectTechnicalPrepareDO.class);
        synchronizeDrawingUrl(prepare);
        prepare.setStatus(ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus());
        prepare.setConfirmUserId(operatorUserId);
        prepare.setConfirmTime(LocalDateTime.now());
        int insertedRows = projectTechnicalPrepareMapper.insert(prepare);
        if (insertedRows != 1) {
            throw new IllegalStateException("Failed to create technical preparation " + prepare.getPrepareNo()
                    + ": expected 1 inserted row, actual rows=" + insertedRows);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, prepare.getId(), createReqVO.getCustomData());
        completeProjectTechnicalPreparation(project, operatorUserId, prepare.getRemark());
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(prepare.getId()).projectId(prepare.getProjectId())
                .actionType("technical_prepare").actionName("保存技术准备")
                .reason("上传保存即生效").operatorUserId(operatorUserId)
                .beforeSnapshot(Collections.emptyMap())
                .afterSnapshot(buildSnapshot(prepare, prepare.getStatus(), prepare.getConfirmUserId(),
                        prepare.getConfirmTime(), prepare.getRemark(), null))
                .build());
        return prepare.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateTechnicalPrepare(ProjectTechnicalPrepareSaveReqVO updateReqVO) {
        Long operatorUserId = getLoginUserId();
        validateOperatorUserId(operatorUserId);
        ProjectTechnicalPrepareDO existing = validateTechnicalPrepareExists(updateReqVO.getId());
        // 项目先加锁，和新增/项目流程保持一致；已经生效的技术资料不能转移到另一个项目。
        ProjectBaseDO project = validateProjectExists(existing.getProjectId());
        ProjectTechnicalPrepareDO dbPrepare = validateTechnicalPrepareExistsForUpdate(updateReqVO.getId());
        if (ObjectUtil.notEqual(dbPrepare.getProjectId(), updateReqVO.getProjectId())) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED).setMessage("技术准备所属项目不能修改");
        }
        validatePrepareNoUnique(updateReqVO.getId(), updateReqVO.getPrepareNo());
        ProjectTechnicalPrepareDO updateObj = BeanUtils.toBean(updateReqVO, ProjectTechnicalPrepareDO.class);
        synchronizeDrawingUrl(updateObj);
        updateObj.setStatus(ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus());
        updateObj.setConfirmUserId(operatorUserId);
        updateObj.setConfirmTime(LocalDateTime.now());
        updateObj.setReturnReason("");
        int updatedRows = projectTechnicalPrepareMapper.update(updateObj,
                new LambdaUpdateWrapper<ProjectTechnicalPrepareDO>()
                        .eq(ProjectTechnicalPrepareDO::getId, updateReqVO.getId())
                        .set(updateReqVO.getTechnicalOwnerUserId() == null,
                                ProjectTechnicalPrepareDO::getTechnicalOwnerUserId, null));
        if (updatedRows != 1) {
            throw new IllegalStateException("Failed to update technical preparation " + updateReqVO.getId()
                    + ": expected 1 updated row, actual rows=" + updatedRows);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
        completeProjectTechnicalPreparation(project, operatorUserId, updateReqVO.getRemark());
        ProjectTechnicalPrepareDO saved = validateTechnicalPrepareExists(updateReqVO.getId());
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(saved.getId()).projectId(saved.getProjectId())
                .actionType("technical_update").actionName("编辑技术准备")
                .reason("编辑保存即生效").operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(dbPrepare, dbPrepare.getStatus(), dbPrepare.getConfirmUserId(),
                        dbPrepare.getConfirmTime(), dbPrepare.getRemark(), dbPrepare.getReturnReason()))
                .afterSnapshot(buildSnapshot(saved, saved.getStatus(), saved.getConfirmUserId(),
                        saved.getConfirmTime(), saved.getRemark(), saved.getReturnReason()))
                .build());
    }

    private void completeProjectTechnicalPreparation(ProjectBaseDO project, Long operatorUserId, String remark) {
        // 维修资料只用于参考，不参与项目状态流转。
        if ("REPAIR".equals(project.getProjectType())) return;
        String status = project.getStatus();
        if (ObjectUtil.equal(ProjectMainStatusEnum.OPENED.getStatus(), status)) {
            transitionTechnicalProject(project.getId(), ProjectMainStatusEnum.TECHNICAL_PREPARING,
                    operatorUserId, remark);
            status = ProjectMainStatusEnum.TECHNICAL_PREPARING.getStatus();
        }
        if (ObjectUtil.equal(ProjectMainStatusEnum.TECHNICAL_PREPARING.getStatus(), status)) {
            transitionTechnicalProject(project.getId(), ProjectMainStatusEnum.TECHNICAL_CONFIRMED,
                    operatorUserId, remark);
        } else if (!ProjectMainStatusEnum.isValid(status)
                || ObjectUtil.equal(ProjectMainStatusEnum.DRAFT.getStatus(), status)) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
        // 已进入后续阶段（含结束状态）时只保存资料，不回退或重新开启项目。
    }

    private void transitionTechnicalProject(Long projectId, ProjectMainStatusEnum target,
            Long operatorUserId, String remark) {
        projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(projectId).targetStatus(target.getStatus())
                .actionType("technical_prepare").actionName("保存技术准备")
                .reason("技术准备上传保存即生效").operatorUserId(operatorUserId).remark(remark).build());
    }

    @Override
    public void confirmTechnicalPrepare(Long operatorUserId, Long id, String reason) {
        throw exception(TECHNICAL_PREPARE_STATUS_INVALID).setMessage("技术准备保存即生效，无需单独确认");
    }

    @Override
    public void returnTechnicalPrepare(Long operatorUserId, Long id, String reason) {
        throw exception(TECHNICAL_PREPARE_STATUS_INVALID).setMessage("技术准备不再支持退回，请直接编辑保存");
    }

    @Override
    public void voidTechnicalPrepare(Long operatorUserId, Long id, String reason) {
        throw exception(TECHNICAL_PREPARE_STATUS_INVALID).setMessage("技术准备不再支持作废，请直接编辑保存");
    }

    @Override
    public ProjectTechnicalPrepareDO getTechnicalPrepare(Long id) {
        return projectTechnicalPrepareMapper.selectById(id);
    }

    @Override
    public ProjectTechnicalPrepareDO validateTechnicalPrepare(Long id) {
        return validateTechnicalPrepareExists(id);
    }

    @Override
    public void validateProjectTechnicalConfirmed(Long projectId) {
        if (projectTechnicalPrepareMapper.selectConfirmedByProjectId(projectId) == null) {
            throw exception(TECHNICAL_PREPARE_INCOMPLETE);
        }
    }

    @Override
    public PageResult<ProjectTechnicalPrepareDO> getTechnicalPreparePage(ProjectTechnicalPreparePageReqVO pageReqVO) {
        return projectTechnicalPrepareMapper.selectPage(pageReqVO);
    }

    @Override
    public List<Long> getUploadedProjectIds(List<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 项目查询沿用租户和数据权限拦截，禁止通过传入任意 ID 探测范围外的技术准备。
        List<Long> visibleIds = projectBaseMapper.selectBatchIds(projectIds).stream()
                .map(ProjectBaseDO::getId).collect(Collectors.toList());
        if (visibleIds.isEmpty()) {
            return Collections.emptyList();
        }
        return projectTechnicalPrepareMapper.selectUploadedByProjectIds(visibleIds).stream()
                .map(ProjectTechnicalPrepareDO::getProjectId).collect(Collectors.toList());
    }

    private ProjectBaseDO validateProjectExists(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private ProjectTechnicalPrepareDO validateTechnicalPrepareExists(Long id) {
        ProjectTechnicalPrepareDO prepare = projectTechnicalPrepareMapper.selectById(id);
        if (prepare == null) {
            throw exception(TECHNICAL_PREPARE_NOT_EXISTS);
        }
        return prepare;
    }

    private ProjectTechnicalPrepareDO validateTechnicalPrepareExistsForUpdate(Long id) {
        ProjectTechnicalPrepareDO prepare = projectTechnicalPrepareMapper.selectByIdForUpdate(id);
        if (prepare == null) {
            throw exception(TECHNICAL_PREPARE_NOT_EXISTS);
        }
        return prepare;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private Map<String, Object> buildSnapshot(ProjectTechnicalPrepareDO prepare, String status, Long confirmUserId,
            LocalDateTime confirmTime, String remark, String returnReason) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", prepare.getId());
        snapshot.put("prepareNo", prepare.getPrepareNo());
        snapshot.put("projectId", prepare.getProjectId());
        snapshot.put("technicalOwnerUserId", prepare.getTechnicalOwnerUserId());
        snapshot.put("status", status);
        snapshot.put("drawingUrl", prepare.getDrawingUrl());
        snapshot.put("drawingFiles", prepare.getDrawingFiles());
        snapshot.put("drawingDescription", prepare.getDrawingDescription());
        snapshot.put("processRequirement", prepare.getProcessRequirement());
        snapshot.put("technicalRequirement", prepare.getTechnicalRequirement());
        snapshot.put("safetyRequirement", prepare.getSafetyRequirement());
        snapshot.put("confirmUserId", confirmUserId);
        snapshot.put("confirmTime", confirmTime);
        snapshot.put("returnReason", returnReason);
        snapshot.put("customData", prepare.getCustomData() == null
                ? null : new LinkedHashMap<>(prepare.getCustomData()));
        snapshot.put("remark", remark);
        return snapshot;
    }

    private void synchronizeDrawingUrl(ProjectTechnicalPrepareDO prepare) {
        // 未传列表时保留旧客户端行为；显式空列表必须同时清除旧单图地址。
        if (prepare.getDrawingFiles() != null) {
            prepare.setDrawingUrl(prepare.getDrawingFiles().isEmpty()
                    ? "" : prepare.getDrawingFiles().get(0).getUrl());
        }
    }

    private void validatePrepareNoUnique(Long id, String prepareNo) {
        ProjectTechnicalPrepareDO prepare = projectTechnicalPrepareMapper.selectByPrepareNo(prepareNo);
        if (prepare == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(prepare.getId(), id)) {
            throw exception(TECHNICAL_PREPARE_NO_DUPLICATE);
        }
    }

}
