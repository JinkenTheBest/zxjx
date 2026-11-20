package cn.iocoder.yudao.module.project.service.warranty;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warranty.ProjectWarrantyMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WARRANTY_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WARRANTY_PERSISTENCE_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.WARRANTY_SIGNOFF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DELIVERY_SIGNOFF_STATUS_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;

@Service
@Validated
@Slf4j
public class ProjectWarrantyServiceImpl implements ProjectWarrantyService {

    private static final String OBJECT_CODE = "project_warranty";
    private static final String ACTION_TYPE = "warranty";
    private static final ProjectWarrantyStateMachine STATE_MACHINE = new ProjectWarrantyStateMachine();

    @Resource
    private ProjectWarrantyMapper projectWarrantyMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectAttachmentRecordMapper projectAttachmentRecordMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWarranty(Long operatorUserId, ProjectWarrantyCreateReqVO reqVO) {
        requireOperator(operatorUserId);
        if (reqVO == null || reqVO.getSignoffId() == null) {
            throw invalidParamException("签收记录不能为空");
        }
        ProjectDeliverySignoffDO signoff = projectDeliverySignoffMapper.selectById(reqVO.getSignoffId());
        if (signoff == null) {
            throw exception(WARRANTY_SIGNOFF_NOT_EXISTS);
        }
        if (!ProjectDeliverySignoffStatusEnum.SIGNED.getStatus().equals(signoff.getStatus())) {
            throw exception(DELIVERY_SIGNOFF_STATUS_INVALID);
        }
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(signoff.getProjectId());
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        ProjectWarrantyDO existing = projectWarrantyMapper.selectBySignoffIdForUpdate(signoff.getId());
        if (existing != null) {
            return existing.getId();
        }
        if (ProjectTypeEnum.REPAIR.getType().equals(project.getProjectType())
                && !StrUtil.equalsAny(project.getStatus(), ProjectMainStatusEnum.WARRANTY.getStatus(),
                ProjectMainStatusEnum.COMPLETED.getStatus())) {
            log.warn("新增质保记录失败：维修项目未发齐或签齐，项目编号={}", project.getId());
            throw exception0(PROJECT_STATUS_PRECONDITION_FAILED.getCode(), "新增质保记录失败：维修项目须整项目发齐并签齐");
        }
        ProjectWarrantyStateMachine.State state = startState(signoff);
        ProjectWarrantyDO warranty = fromState(null, state);
        requireOneRow("质保记录写入", projectWarrantyMapper.insert(warranty));
        createLog(operatorUserId, warranty, new ProjectWarrantyDO(), warranty, "创建质保记录");
        return warranty.getId();
    }

    @Override
    public ProjectWarrantyDO getWarranty(Long id) {
        if (id == null) {
            throw invalidParamException("质保记录不能为空");
        }
        ProjectWarrantyDO warranty = projectWarrantyMapper.selectById(id);
        if (warranty == null) {
            throw exception(WARRANTY_NOT_EXISTS);
        }
        return warranty;
    }

    @Override
    public PageResult<ProjectWarrantyDO> getWarrantyPage(ProjectWarrantyPageReqVO pageReqVO) {
        if (pageReqVO == null) {
            throw invalidParamException("分页参数不能为空");
        }
        return projectWarrantyMapper.selectPage(pageReqVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void openCase(Long operatorUserId, ProjectWarrantyActionReqVO reqVO) {
        ProjectWarrantyDO current = loadForUpdate(operatorUserId, reqVO);
        ProjectWarrantyStateMachine.State next = STATE_MACHINE.openCase(toState(current), operatorUserId,
                reqVO.getResponsibleUserId(), requiredContent(reqVO), refs(reqVO), LocalDateTime.now());
        persist(operatorUserId, current, next, "新建售后问题");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startHandling(Long operatorUserId, ProjectWarrantyActionReqVO reqVO) {
        ProjectWarrantyDO current = loadForUpdate(operatorUserId, reqVO);
        ProjectWarrantyStateMachine.State next = STATE_MACHINE.startHandling(toState(current), operatorUserId,
                requiredContent(reqVO), refs(reqVO), LocalDateTime.now());
        persist(operatorUserId, current, next, "开始处理售后问题");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resolve(Long operatorUserId, ProjectWarrantyActionReqVO reqVO) {
        ProjectWarrantyDO current = loadForUpdate(operatorUserId, reqVO);
        ProjectWarrantyStateMachine.State next = STATE_MACHINE.resolve(toState(current), operatorUserId,
                requiredContent(reqVO), refs(reqVO), LocalDateTime.now());
        persist(operatorUserId, current, next, "解决售后问题");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void close(Long operatorUserId, ProjectWarrantyActionReqVO reqVO) {
        ProjectWarrantyDO current = loadForUpdate(operatorUserId, reqVO);
        ProjectWarrantyStateMachine.State next = STATE_MACHINE.close(toState(current), operatorUserId,
                LocalDateTime.now());
        persist(operatorUserId, current, next, "关闭售后问题");
    }

    private ProjectWarrantyDO loadForUpdate(Long operatorUserId, ProjectWarrantyActionReqVO reqVO) {
        requireOperator(operatorUserId);
        if (reqVO == null || reqVO.getWarrantyId() == null) {
            throw invalidParamException("质保记录不能为空");
        }
        ProjectWarrantyDO warranty = projectWarrantyMapper.selectByIdForUpdate(reqVO.getWarrantyId());
        if (warranty == null) {
            throw exception(WARRANTY_NOT_EXISTS);
        }
        validateAttachmentReferences(warranty.getProjectId(), refs(reqVO));
        return warranty;
    }

    private ProjectWarrantyStateMachine.State startState(ProjectDeliverySignoffDO signoff) {
        if (signoff.getWarrantyStartDate() == null || signoff.getWarrantyEndDate() == null) {
            throw invalidParamException("签收记录缺少质保起止日期");
        }
        return STATE_MACHINE.start(signoff.getProjectId(), signoff.getId(), signoff.getWarrantyStartDate(),
                signoff.getWarrantyEndDate(), LocalDate.now());
    }

    private ProjectWarrantyStateMachine.State toState(ProjectWarrantyDO warranty) {
        List<ProjectWarrantyStateMachine.HandlingRecord> handlingRecords = new ArrayList<>();
        for (Map<String, Object> record : emptyIfNull(warranty.getHandlingRecords())) {
            handlingRecords.add(new ProjectWarrantyStateMachine.HandlingRecord(
                    longValue(record.get("operatorUserId")), stringValue(record.get("content")),
                    stringList(record.get("attachmentRefs")), localDateTime(record.get("at"))));
        }
        List<ProjectWarrantyStateMachine.HistoryEntry> history = new ArrayList<>();
        for (Map<String, Object> item : emptyIfNull(warranty.getHistory())) {
            history.add(new ProjectWarrantyStateMachine.HistoryEntry(
                    stringValue(item.get("action")), longValue(item.get("operatorUserId")),
                    localDateTime(item.get("at")), stringValue(item.get("content"))));
        }
        return ProjectWarrantyStateMachine.restore(warranty.getProjectId(), warranty.getSignoffId(),
                warranty.getWarrantyStartDate(), warranty.getWarrantyEndDate(),
                ProjectWarrantyStateMachine.WarrantyStatus.valueOf(warranty.getWarrantyStatus()),
                ProjectWarrantyStateMachine.AfterSaleStatus.valueOf(warranty.getAfterSaleStatus()),
                warranty.getResponsibleUserId(), warranty.getProblem(), warranty.getAttachmentRefs(),
                handlingRecords, history);
    }

    private void persist(Long operatorUserId, ProjectWarrantyDO current,
            ProjectWarrantyStateMachine.State next, String actionName) {
        ProjectWarrantyDO after = fromState(current, next);
        requireOneRow("质保记录更新", projectWarrantyMapper.updateById(after));
        createLog(operatorUserId, current, current, after, actionName);
    }

    private ProjectWarrantyDO fromState(ProjectWarrantyDO current, ProjectWarrantyStateMachine.State state) {
        ProjectWarrantyDO result = ProjectWarrantyDO.builder()
                .id(current == null ? null : current.getId())
                .signoffId(state.getSignoffId())
                .projectId(state.getProjectId())
                .warrantyStartDate(state.getWarrantyStartDate())
                .warrantyEndDate(state.getWarrantyEndDate())
                .warrantyStatus(state.getWarrantyStatus().name())
                .afterSaleStatus(state.getAfterSaleStatus().name())
                .responsibleUserId(state.getResponsibleUserId())
                .problem(state.getProblem())
                .attachmentRefs(new ArrayList<>(state.getAttachmentRefs()))
                .handlingRecords(handlingMaps(state.getHandlingRecords()))
                .history(historyMaps(state.getHistory()))
                .version(current == null || current.getVersion() == null ? 0 : current.getVersion() + 1)
                .build();
        return result;
    }

    private void createLog(Long operatorUserId, ProjectWarrantyDO current, ProjectWarrantyDO before,
            ProjectWarrantyDO after, String actionName) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(after.getId()).projectId(after.getProjectId())
                .actionType(ACTION_TYPE).actionName(actionName).operatorUserId(operatorUserId)
                .beforeSnapshot(snapshot(before)).afterSnapshot(snapshot(after)).build());
    }

    private Map<String, Object> snapshot(ProjectWarrantyDO warranty) {
        if (warranty == null) {
            return null;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("warrantyId", warranty.getId());
        snapshot.put("signoffId", warranty.getSignoffId());
        snapshot.put("projectId", warranty.getProjectId());
        snapshot.put("warrantyStatus", warranty.getWarrantyStatus());
        snapshot.put("afterSaleStatus", warranty.getAfterSaleStatus());
        snapshot.put("responsibleUserId", warranty.getResponsibleUserId());
        snapshot.put("problem", warranty.getProblem());
        snapshot.put("attachmentRefs", new ArrayList<>(warranty.getAttachmentRefs() == null
                ? Collections.<String>emptyList() : warranty.getAttachmentRefs()));
        snapshot.put("handlingRecords", new ArrayList<>(emptyIfNull(warranty.getHandlingRecords())));
        snapshot.put("history", new ArrayList<>(emptyIfNull(warranty.getHistory())));
        return snapshot;
    }

    private String requiredContent(ProjectWarrantyActionReqVO reqVO) {
        String content = StrUtil.trim(reqVO.getContent());
        if (StrUtil.isBlank(content)) {
            throw invalidParamException("问题或处理记录不能为空");
        }
        reqVO.setContent(content);
        return content;
    }

    private List<String> refs(ProjectWarrantyActionReqVO reqVO) {
        return reqVO.getAttachmentRefs() == null ? Collections.emptyList()
                : new ArrayList<>(reqVO.getAttachmentRefs());
    }

    private void validateAttachmentReferences(Long projectId, List<String> attachmentRefs) {
        if (attachmentRefs.isEmpty()) {
            return;
        }
        if (attachmentRefs.stream().anyMatch(StrUtil::isBlank)) {
            throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID);
        }
        Set<String> expected = new LinkedHashSet<>(attachmentRefs);
        List<ProjectAttachmentRecordDO> records = projectAttachmentRecordMapper
                .selectListByProjectIdAndFileUrls(projectId, new ArrayList<>(expected));
        Set<String> actual = new LinkedHashSet<>();
        for (ProjectAttachmentRecordDO record : records) {
            if (record != null && record.getFileUrl() != null) {
                actual.add(record.getFileUrl());
            }
        }
        if (!actual.containsAll(expected)) {
            throw exception(cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID);
        }
    }

    private void requireOperator(Long operatorUserId) {
        if (operatorUserId == null) {
            throw invalidParamException("操作人不能为空");
        }
    }

    private void requireOneRow(String operation, int rows) {
        if (rows != 1) {
            throw exception(WARRANTY_PERSISTENCE_FAILED, operation + "影响行数异常: actualRows=" + rows);
        }
    }

    private List<Map<String, Object>> handlingMaps(List<ProjectWarrantyStateMachine.HandlingRecord> records) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ProjectWarrantyStateMachine.HandlingRecord record : records) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("operatorUserId", record.getOperatorUserId());
            item.put("content", record.getContent());
            item.put("attachmentRefs", new ArrayList<>(record.getAttachmentRefs()));
            item.put("at", record.getAt().toString());
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> historyMaps(List<ProjectWarrantyStateMachine.HistoryEntry> entries) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (ProjectWarrantyStateMachine.HistoryEntry entry : entries) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("action", entry.getAction());
            item.put("operatorUserId", entry.getOperatorUserId());
            item.put("at", entry.getAt().toString());
            item.put("content", entry.getContent());
            result.add(item);
        }
        return result;
    }

    private List<Map<String, Object>> emptyIfNull(List<Map<String, Object>> values) {
        return values == null ? Collections.emptyList() : values;
    }

    private List<String> stringList(Object value) {
        if (!(value instanceof List)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        for (Object item : (List<?>) value) {
            result.add(String.valueOf(item));
        }
        return result;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long longValue(Object value) {
        return value == null ? null : Long.valueOf(String.valueOf(value));
    }

    private LocalDateTime localDateTime(Object value) {
        return LocalDateTime.parse(String.valueOf(value));
    }
}
