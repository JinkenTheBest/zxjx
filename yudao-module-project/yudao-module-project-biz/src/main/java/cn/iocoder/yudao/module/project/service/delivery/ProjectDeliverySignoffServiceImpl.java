package cn.iocoder.yudao.module.project.service.delivery;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_OUTBOUND_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Validated
public class ProjectDeliverySignoffServiceImpl implements ProjectDeliverySignoffService {

    private static final String OBJECT_CODE = "project_delivery_signoff";
    private static final int REMARK_MAX_LENGTH = 500;

    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectLifecycleService projectLifecycleService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createSignoff(Long operatorUserId, ProjectDeliverySignoffSaveReqVO createReqVO) {
        validateCreateSignoff(operatorUserId, createReqVO);
        validateSignoffNoUnique(createReqVO.getSignoffNo());
        ProjectBaseDO project = validateProjectExists(createReqVO.getProjectId());
        validateProjectCanSignoff(project);
        ProjectProductOutboundDO outbound = validateOutbound(createReqVO);
        validateOutboundSignable(outbound);
        normalizeAndValidateDates(createReqVO, outbound);
        validateAttachmentUrls(createReqVO.getAttachmentUrls());
        Map<String, Object> beforeSnapshot = buildBeforeSnapshot(createReqVO, project, outbound);
        ProjectDeliverySignoffDO signoff = BeanUtils.toBean(createReqVO, ProjectDeliverySignoffDO.class);
        signoff.setStatus(ProjectDeliverySignoffStatusEnum.PENDING.getStatus());
        int insertedRows = projectDeliverySignoffMapper.insert(signoff);
        requireSingleAffectedRow("客户签收记录写入", insertedRows);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, signoff.getId(), createReqVO.getCustomData());
        createSignoffOperationLog(operatorUserId, createReqVO, project, outbound, signoff,
                null, beforeSnapshot, false);
        return signoff.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSignoff(Long operatorUserId, ProjectDeliverySignoffSaveReqVO updateReqVO) {
        validateCreateSignoff(operatorUserId, updateReqVO);
        if (updateReqVO.getId() == null) {
            throw invalidParamException("签收记录不能为空");
        }
        ProjectDeliverySignoffDO initial = validateSignoffExists(updateReqVO.getId());
        validateSignoffBelongsToRequest(initial, updateReqVO.getProjectId(), updateReqVO.getOutboundId());
        ProjectBaseDO project = validateProjectExists(initial.getProjectId());
        validateProjectCanSignoff(project);
        ProjectDeliverySignoffDO existing = lockSignoffForMutation(updateReqVO.getId(), initial);
        validateSignoffBelongsToRequest(existing, updateReqVO.getProjectId(), updateReqVO.getOutboundId());
        validatePendingSignoff(existing);
        ProjectProductOutboundDO outbound = validateOutboundForSignoff(existing);
        validateSignoffNoUniqueForUpdate(updateReqVO.getId(), updateReqVO.getSignoffNo());
        validateOutboundSignable(outbound);
        normalizeAndValidateDates(updateReqVO, outbound);
        validateAttachmentUrls(updateReqVO.getAttachmentUrls());
        Map<String, Object> beforeSnapshot = buildSignoffSnapshot(existing, project, outbound);
        ProjectDeliverySignoffDO updateObj = BeanUtils.toBean(updateReqVO, ProjectDeliverySignoffDO.class);
        updateObj.setStatus(existing.getStatus());
        requireSingleAffectedRow("客户签收记录更新", projectDeliverySignoffMapper.updateById(updateObj));
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
        Map<String, Object> afterSnapshot = buildSignoffSnapshot(updateObj, project, outbound);
        createTransitionOperationLog(operatorUserId, updateObj.getId(), project.getId(),
                "delivery_signoff_update", "修改客户签收", updateReqVO.getRemark(), beforeSnapshot, afterSnapshot);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmSignoff(Long operatorUserId, Long id, String reason) {
        validateOperatorUserId(operatorUserId);
        ProjectDeliverySignoffDO initial = validateSignoffExists(id);
        if (ProjectDeliverySignoffStatusEnum.SIGNED.getStatus().equals(initial.getStatus())) {
            return;
        }
        ProjectBaseDO project = validateProjectExists(initial.getProjectId());
        ProjectDeliverySignoffDO existing = lockSignoffForMutation(id, initial);
        if (ProjectDeliverySignoffStatusEnum.SIGNED.getStatus().equals(existing.getStatus())) {
            return;
        }
        validatePendingSignoff(existing);
        validateProjectCanSignoff(project);
        ProjectProductOutboundDO outbound = validateOutboundForSignoff(existing);
        ProjectDeliverySignoffSaveReqVO signoffReq = BeanUtils.toBean(existing,
                ProjectDeliverySignoffSaveReqVO.class);
        validateOutboundSignable(outbound);
        normalizeAndValidateDates(signoffReq, outbound);
        validateAttachmentUrls(signoffReq.getAttachmentUrls());
        Map<String, Object> beforeSnapshot = buildSignoffSnapshot(existing, project, outbound);
        ProjectDeliverySignoffDO confirmed = BeanUtils.toBean(signoffReq, ProjectDeliverySignoffDO.class);
        confirmed.setId(id);
        confirmed.setStatus(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus());
        requireSingleAffectedRow("客户签收记录确认", projectDeliverySignoffMapper.updateById(confirmed));
        LocalDateTime signoffTime = LocalDateTime.now();
        updateOutboundSignoff(outbound.getId(), signoffReq, signoffTime);
        boolean projectAdvancedToWarranty = isProjectDelivered(project) && projectProductOutboundMapper
                .selectListByProjectIdAndStatus(project.getId(), Arrays.asList(
                        ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                        ProjectOutboundStatusEnum.DELIVERED.getStatus()))
                .isEmpty();
        if (projectAdvancedToWarranty) {
            updateProjectWarranty(project.getId(), signoffReq);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, id, confirmed.getCustomData());
        if (projectAdvancedToWarranty) {
            advanceProjectWarranty(project.getId(), operatorUserId, reason);
        }
        createTransitionOperationLog(operatorUserId, id, project.getId(), "delivery_signoff_confirm", "确认客户签收",
                reason, beforeSnapshot, buildAfterSnapshot(signoffReq, project, outbound, confirmed, signoffTime,
                        projectAdvancedToWarranty));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelSignoff(Long operatorUserId, Long id, String reason) {
        validateOperatorUserId(operatorUserId);
        ProjectDeliverySignoffDO initial = validateSignoffExists(id);
        if (ProjectDeliverySignoffStatusEnum.VOIDED.getStatus().equals(initial.getStatus())) {
            return;
        }
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectBaseDO project = validateProjectExists(initial.getProjectId());
        ProjectDeliverySignoffDO existing = lockSignoffForMutation(id, initial);
        if (ProjectDeliverySignoffStatusEnum.VOIDED.getStatus().equals(existing.getStatus())) {
            return;
        }
        validatePendingSignoff(existing);
        validateProjectCanSignoff(project);
        ProjectProductOutboundDO outbound = validateOutboundForSignoff(existing);
        Map<String, Object> beforeSnapshot = buildSignoffSnapshot(existing, project, outbound);
        ProjectDeliverySignoffDO cancelled = BeanUtils.toBean(existing, ProjectDeliverySignoffDO.class);
        ProjectDeliverySignoffDO updateObj = ProjectDeliverySignoffDO.builder()
                .id(id)
                .status(ProjectDeliverySignoffStatusEnum.VOIDED.getStatus())
                .remark(normalizedReason)
                .build();
        requireSingleAffectedRow("客户签收记录取消", projectDeliverySignoffMapper.updateById(updateObj));
        cancelled.setStatus(updateObj.getStatus());
        cancelled.setRemark(updateObj.getRemark());
        Map<String, Object> afterSnapshot = buildSignoffSnapshot(cancelled, project, outbound);
        createTransitionOperationLog(operatorUserId, id, project.getId(), "delivery_signoff_cancel", "取消客户签收",
                normalizedReason, beforeSnapshot, afterSnapshot);
    }

    @Override
    public ProjectDeliverySignoffDO getDeliverySignoff(Long id) {
        return projectDeliverySignoffMapper.selectById(id);
    }

    @Override
    public ProjectDeliverySignoffDO validateDeliverySignoff(Long id) {
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectById(id);
        if (signoff == null) {
            throw exception(DELIVERY_SIGNOFF_NOT_EXISTS);
        }
        return signoff;
    }

    @Override
    public PageResult<ProjectDeliverySignoffDO> getDeliverySignoffPage(ProjectDeliverySignoffPageReqVO pageReqVO) {
        return projectDeliverySignoffMapper.selectPage(pageReqVO);
    }

    private void validateCreateSignoff(Long operatorUserId, ProjectDeliverySignoffSaveReqVO createReqVO) {
        if (operatorUserId == null) {
            throw invalidParamException("操作人不能为空");
        }
        if (createReqVO == null) {
            throw invalidParamException("签收请求不能为空");
        }
        String signoffNo = StrUtil.trim(createReqVO.getSignoffNo());
        String remark = StrUtil.trim(createReqVO.getRemark());
        if (StrUtil.isBlank(signoffNo)) {
            throw invalidParamException("签收单号不能为空");
        }
        if (createReqVO.getProjectId() == null) {
            throw invalidParamException("项目不能为空");
        }
        if (createReqVO.getOutboundId() == null) {
            throw invalidParamException("出库/送货单不能为空");
        }
        if (createReqVO.getSignoffDate() == null) {
            throw invalidParamException("签收日期不能为空");
        }
        if (remark != null && remark.codePointCount(0, remark.length()) > REMARK_MAX_LENGTH) {
            throw invalidParamException("备注不能超过 500 个字符");
        }
        createReqVO.setSignoffNo(signoffNo);
        createReqVO.setRemark(remark);
    }

    private void validateSignoffNoUnique(String signoffNo) {
        if (projectDeliverySignoffMapper.selectBySignoffNo(signoffNo) != null) {
            throw exception(DELIVERY_SIGNOFF_NO_DUPLICATE);
        }
    }

    private void validateSignoffNoUniqueForUpdate(Long id, String signoffNo) {
        ProjectDeliverySignoffDO existing = projectDeliverySignoffMapper.selectBySignoffNo(signoffNo);
        if (existing != null && !id.equals(existing.getId())) {
            throw exception(DELIVERY_SIGNOFF_NO_DUPLICATE);
        }
    }

    private ProjectDeliverySignoffDO validateSignoffExists(Long id) {
        if (id == null) {
            throw invalidParamException("签收记录不能为空");
        }
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectById(id);
        if (signoff == null) {
            throw exception(DELIVERY_SIGNOFF_NOT_EXISTS);
        }
        return signoff;
    }

    private ProjectDeliverySignoffDO lockSignoffForMutation(Long id, ProjectDeliverySignoffDO initial) {
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectByIdForUpdate(id);
        if (signoff == null) {
            throw exception(DELIVERY_SIGNOFF_NOT_EXISTS);
        }
        validateSignoffBelongsToRequest(signoff, initial.getProjectId(), initial.getOutboundId());
        return signoff;
    }

    private void validateSignoffBelongsToRequest(ProjectDeliverySignoffDO signoff, Long projectId, Long outboundId) {
        if (!ObjectUtil.equal(projectId, signoff.getProjectId())
                || !ObjectUtil.equal(outboundId, signoff.getOutboundId())) {
            throw exception(DELIVERY_SIGNOFF_STATUS_INVALID);
        }
    }

    private void validatePendingSignoff(ProjectDeliverySignoffDO signoff) {
        if (!ProjectDeliverySignoffStatusEnum.PENDING.getStatus().equals(signoff.getStatus())) {
            throw exception(DELIVERY_SIGNOFF_STATUS_INVALID);
        }
    }

    private ProjectProductOutboundDO validateOutboundForSignoff(ProjectDeliverySignoffDO signoff) {
        ProjectProductOutboundDO outbound = projectProductOutboundMapper.selectByIdForUpdate(signoff.getOutboundId());
        if (outbound == null || !ObjectUtil.equal(signoff.getProjectId(), outbound.getProjectId())) {
            throw exception(PRODUCT_OUTBOUND_NOT_EXISTS);
        }
        return outbound;
    }

    private ProjectBaseDO validateProjectExists(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateProjectCanSignoff(ProjectBaseDO project) {
        boolean repairInDelivery = ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())
                && StrUtil.equalsAny(project.getStatus(), ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(),
                        ProjectMainStatusEnum.REWORKING.getStatus(), ProjectMainStatusEnum.PARTIAL_INBOUND.getStatus(),
                        ProjectMainStatusEnum.PARTIAL_OUTBOUND.getStatus());
        if (!isProjectDelivered(project) && !repairInDelivery) {
            throw exception(PROJECT_STATUS_PRECONDITION_FAILED);
        }
    }

    private boolean isProjectDelivered(ProjectBaseDO project) {
        return ProjectMainStatusEnum.DELIVERED.getStatus().equals(project.getStatus());
    }

    private ProjectProductOutboundDO validateOutbound(ProjectDeliverySignoffSaveReqVO createReqVO) {
        ProjectProductOutboundDO outbound = projectProductOutboundMapper
                .selectByIdForUpdate(createReqVO.getOutboundId());
        if (outbound == null || ObjectUtil.notEqual(createReqVO.getProjectId(), outbound.getProjectId())) {
            throw exception(PRODUCT_OUTBOUND_NOT_EXISTS);
        }
        return outbound;
    }

    private void validateAttachmentUrls(List<String> attachmentUrls) {
        if (attachmentUrls == null) return;
        for (String attachmentUrl : attachmentUrls) {
            if (StrUtil.isBlank(attachmentUrl)) {
                throw invalidParamException("附件地址不能为空");
            }
        }
    }
    private void validateOutboundSignable(ProjectProductOutboundDO outbound) {
        if (projectDeliverySignoffMapper.selectSignedByOutboundId(outbound.getId()) != null
                || StrUtil.equals(outbound.getSignoffStatus(), ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                || ObjectUtil.equal(ProjectOutboundStatusEnum.SIGNED.getStatus(), outbound.getStatus())) {
            throw exception(DELIVERY_SIGNOFF_STATUS_INVALID);
        }
        if (!StrUtil.equalsAny(outbound.getStatus(), ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                ProjectOutboundStatusEnum.DELIVERED.getStatus())) {
            throw exception(DELIVERY_SIGNOFF_STATUS_INVALID);
        }
    }

    private void updateOutboundSignoff(Long outboundId, ProjectDeliverySignoffSaveReqVO createReqVO,
            LocalDateTime signoffTime) {
        int updatedRows = projectProductOutboundMapper.updateById(ProjectProductOutboundDO.builder()
                .id(outboundId)
                .status(ProjectOutboundStatusEnum.SIGNED.getStatus())
                .signoffStatus(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus())
                .signoffTime(signoffTime)
                .warrantyStartDate(createReqVO.getWarrantyStartDate())
                .warrantyEndDate(createReqVO.getWarrantyEndDate())
                .remark(createReqVO.getRemark())
                .build());
        requireSingleAffectedRow("客户签收出库更新", updatedRows);
    }

    private void updateProjectWarranty(Long projectId, ProjectDeliverySignoffSaveReqVO createReqVO) {
        int updatedRows = projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(projectId)
                .warrantyStartDate(createReqVO.getWarrantyStartDate())
                .warrantyEndDate(createReqVO.getWarrantyEndDate())
                .build());
        requireSingleAffectedRow("客户签收项目更新", updatedRows);
    }

    private void requireSingleAffectedRow(String operation, int actualRows) {
        if (actualRows != 1) {
            throw new IllegalStateException(operation + "影响行数异常: actualRows=" + actualRows);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw invalidParamException("操作人不能为空");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = StrUtil.trim(reason);
        if (StrUtil.isBlank(normalizedReason)) {
            throw invalidParamException("取消原因不能为空");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REMARK_MAX_LENGTH) {
            throw invalidParamException("取消原因不能超过 500 个字符");
        }
        return normalizedReason;
    }

    private void normalizeAndValidateDates(ProjectDeliverySignoffSaveReqVO createReqVO,
            ProjectProductOutboundDO outbound) {
        LocalDate outboundDate = outbound.getOutboundDate();
        if (outboundDate == null) {
            throw new IllegalStateException("出库单缺少出库日期: outboundId=" + outbound.getId());
        }
        if (createReqVO.getSignoffDate().isBefore(outboundDate)) {
            throw invalidParamException("签收日期不能早于出库日期");
        }
        LocalDate warrantyStartDate = createReqVO.getWarrantyStartDate();
        LocalDate warrantyEndDate = createReqVO.getWarrantyEndDate();
        if (warrantyStartDate == null && warrantyEndDate == null) {
            warrantyStartDate = outboundDate;
            warrantyEndDate = outboundDate.plusMonths(6).minusDays(1);
            createReqVO.setWarrantyStartDate(warrantyStartDate);
            createReqVO.setWarrantyEndDate(warrantyEndDate);
            return;
        }
        if (warrantyStartDate == null || warrantyEndDate == null) {
            throw invalidParamException("质保开始日期和结束日期必须同时填写");
        }
        if (warrantyStartDate.isBefore(outboundDate)) {
            throw invalidParamException("质保开始日期不能早于出库日期");
        }
        if (warrantyEndDate.isBefore(warrantyStartDate)) {
            throw invalidParamException("质保结束日期不能早于质保开始日期");
        }
    }

    private void advanceProjectWarranty(Long projectId, Long operatorUserId, String remark) {
        projectLifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(projectId)
                .targetStatus(ProjectMainStatusEnum.WARRANTY.getStatus())
                .actionType("delivery_signoff")
                .actionName("客户签收")
                .reason(remark)
                .operatorUserId(operatorUserId)
                .remark(remark)
                .build());
    }

    private void createTransitionOperationLog(Long operatorUserId, Long signoffId, Long projectId,
            String actionType, String actionName, String reason, Map<String, Object> beforeSnapshot,
            Map<String, Object> afterSnapshot) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(signoffId)
                .projectId(projectId)
                .actionType(actionType)
                .actionName(actionName)
                .reason(reason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(afterSnapshot)
                .remark(reason)
                .build());
    }

    private void createSignoffOperationLog(Long operatorUserId, ProjectDeliverySignoffSaveReqVO createReqVO,
            ProjectBaseDO project, ProjectProductOutboundDO outbound, ProjectDeliverySignoffDO signoff,
            LocalDateTime signoffTime, Map<String, Object> beforeSnapshot, boolean projectAdvancedToWarranty) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(signoff.getId())
                .projectId(project.getId())
                .actionType("delivery_signoff")
                .actionName("客户签收")
                .reason(createReqVO.getRemark())
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(buildAfterSnapshot(createReqVO, project, outbound, signoff, signoffTime,
                        projectAdvancedToWarranty))
                .remark(createReqVO.getRemark())
                .build());
    }

    private Map<String, Object> buildSignoffSnapshot(ProjectDeliverySignoffDO signoff,
            ProjectBaseDO project, ProjectProductOutboundDO outbound) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("signoffExists", true);
        snapshot.put("signoffId", signoff.getId());
        snapshot.put("signoffNo", signoff.getSignoffNo());
        snapshot.put("signoffProjectId", signoff.getProjectId());
        snapshot.put("signoffOutboundId", signoff.getOutboundId());
        snapshot.put("signoffCustomerName", signoff.getCustomerName());
        snapshot.put("signoffUser", signoff.getSignoffUser());
        snapshot.put("signoffDate", signoff.getSignoffDate());
        snapshot.put("signoffStatus", signoff.getStatus());
        snapshot.put("signoffWarrantyStartDate", signoff.getWarrantyStartDate());
        snapshot.put("signoffWarrantyEndDate", signoff.getWarrantyEndDate());
        snapshot.put("signoffAttachmentUrls", copySnapshotValue(signoff.getAttachmentUrls()));
        snapshot.put("signoffCustomData", copySnapshotValue(signoff.getCustomData()));
        snapshot.put("signoffRemark", signoff.getRemark());
        snapshot.put("outboundId", outbound.getId());
        snapshot.put("outboundStatus", outbound.getStatus());
        snapshot.put("outboundSignoffStatus", outbound.getSignoffStatus());
        snapshot.put("outboundSignoffTime", outbound.getSignoffTime());
        snapshot.put("outboundWarrantyStartDate", outbound.getWarrantyStartDate());
        snapshot.put("outboundWarrantyEndDate", outbound.getWarrantyEndDate());
        snapshot.put("outboundRemark", outbound.getRemark());
        snapshot.put("projectId", project.getId());
        snapshot.put("projectStatus", project.getStatus());
        snapshot.put("projectWarrantyStartDate", project.getWarrantyStartDate());
        snapshot.put("projectWarrantyEndDate", project.getWarrantyEndDate());
        return snapshot;
    }

    private Map<String, Object> buildBeforeSnapshot(ProjectDeliverySignoffSaveReqVO createReqVO,
            ProjectBaseDO project, ProjectProductOutboundDO outbound) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("signoffExists", false);
        snapshot.put("signoffNo", createReqVO.getSignoffNo());
        snapshot.put("outboundId", outbound.getId());
        snapshot.put("outboundStatus", outbound.getStatus());
        snapshot.put("outboundSignoffStatus", outbound.getSignoffStatus());
        snapshot.put("outboundSignoffTime", outbound.getSignoffTime());
        snapshot.put("outboundWarrantyStartDate", outbound.getWarrantyStartDate());
        snapshot.put("outboundWarrantyEndDate", outbound.getWarrantyEndDate());
        snapshot.put("outboundRemark", outbound.getRemark());
        snapshot.put("projectId", project.getId());
        snapshot.put("projectStatus", project.getStatus());
        snapshot.put("projectWarrantyStartDate", project.getWarrantyStartDate());
        snapshot.put("projectWarrantyEndDate", project.getWarrantyEndDate());
        return snapshot;
    }

    private Map<String, Object> buildAfterSnapshot(ProjectDeliverySignoffSaveReqVO createReqVO,
            ProjectBaseDO project, ProjectProductOutboundDO outbound, ProjectDeliverySignoffDO signoff,
            LocalDateTime signoffTime, boolean projectAdvancedToWarranty) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("signoffExists", true);
        snapshot.put("signoffId", signoff.getId());
        snapshot.put("signoffNo", signoff.getSignoffNo());
        snapshot.put("signoffProjectId", signoff.getProjectId());
        snapshot.put("signoffOutboundId", signoff.getOutboundId());
        snapshot.put("signoffCustomerName", signoff.getCustomerName());
        snapshot.put("signoffUser", signoff.getSignoffUser());
        snapshot.put("signoffDate", signoff.getSignoffDate());
        snapshot.put("signoffStatus", signoff.getStatus());
        snapshot.put("signoffWarrantyStartDate", signoff.getWarrantyStartDate());
        snapshot.put("signoffWarrantyEndDate", signoff.getWarrantyEndDate());
        snapshot.put("signoffAttachmentUrls", copySnapshotValue(signoff.getAttachmentUrls()));
        snapshot.put("signoffCustomData", copySnapshotValue(signoff.getCustomData()));
        snapshot.put("signoffRemark", signoff.getRemark());
        snapshot.put("outboundId", outbound.getId());
        boolean signed = ProjectDeliverySignoffStatusEnum.SIGNED.getStatus().equals(signoff.getStatus());
        snapshot.put("outboundStatus", signed ? ProjectOutboundStatusEnum.SIGNED.getStatus() : outbound.getStatus());
        snapshot.put("outboundSignoffStatus", signed
                ? ProjectDeliverySignoffStatusEnum.SIGNED.getStatus() : outbound.getSignoffStatus());
        snapshot.put("outboundSignoffTime", signed ? signoffTime : outbound.getSignoffTime());
        snapshot.put("outboundWarrantyStartDate", signed
                ? createReqVO.getWarrantyStartDate() : outbound.getWarrantyStartDate());
        snapshot.put("outboundWarrantyEndDate", signed
                ? createReqVO.getWarrantyEndDate() : outbound.getWarrantyEndDate());
        snapshot.put("outboundRemark", signed ? createReqVO.getRemark() : outbound.getRemark());
        snapshot.put("projectId", project.getId());
        snapshot.put("projectStatus", projectAdvancedToWarranty
                ? ProjectMainStatusEnum.WARRANTY.getStatus() : project.getStatus());
        snapshot.put("projectWarrantyStartDate", projectAdvancedToWarranty
                ? createReqVO.getWarrantyStartDate() : project.getWarrantyStartDate());
        snapshot.put("projectWarrantyEndDate", projectAdvancedToWarranty
                ? createReqVO.getWarrantyEndDate() : project.getWarrantyEndDate());
        return snapshot;
    }

    private Object copySnapshotValue(Object value) {
        return copySnapshotValue(value, new IdentityHashMap<>());
    }

    private Object copySnapshotValue(Object value, IdentityHashMap<Object, Boolean> activeContainers) {
        if (!(value instanceof Map) && !(value instanceof List)) {
            return value;
        }
        if (activeContainers.put(value, Boolean.TRUE) != null) {
            throw new IllegalStateException("Delivery signoff snapshot contains a cyclic container");
        }
        try {
            if (value instanceof Map) {
                Map<Object, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                    copy.put(copySnapshotValue(entry.getKey(), activeContainers),
                            copySnapshotValue(entry.getValue(), activeContainers));
                }
                return copy;
            }
            List<Object> copy = new ArrayList<>(((List<?>) value).size());
            for (Object item : (List<?>) value) {
                copy.add(copySnapshotValue(item, activeContainers));
            }
            return copy;
        } finally {
            activeContainers.remove(value);
        }
    }

}
