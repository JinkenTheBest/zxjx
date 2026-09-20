package cn.iocoder.yudao.module.project.service.dispatch;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.enums.ProjectDispatchActionEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DISPATCH_ACTION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.DISPATCH_HISTORY_NOT_EXISTS;

@Service
@Validated
public class ProjectDispatchHistoryServiceImpl implements ProjectDispatchHistoryService {

    private static final String DISPATCH_AUDIT_DATA_KEY = "__projectDispatchHistoryAudit";
    private static final String TRANSFER_PROGRESS_KEY = "transferProgress";
    private static final String BEFORE_SNAPSHOT_KEY = "beforeSnapshot";
    private static final String AFTER_SNAPSHOT_KEY = "afterSnapshot";

    @Resource
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;

    @Resource
    private AdminUserApi adminUserApi;

    @Resource
    private DeptApi deptApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long recordDispatch(ProjectDispatchRecordReqDTO reqDTO) {
        if (!ProjectDispatchActionEnum.isValid(reqDTO.getActionType())) {
            throw exception(DISPATCH_ACTION_INVALID);
        }
        ProjectDispatchHistoryDO history = BeanUtils.toBean(reqDTO, ProjectDispatchHistoryDO.class);
        history.setCustomData(copyCustomData(reqDTO));
        history.setTransferProgress(reqDTO.getTransferProgress());
        history.setBeforeSnapshot(copySnapshot(reqDTO.getBeforeSnapshot()));
        history.setAfterSnapshot(copySnapshot(reqDTO.getAfterSnapshot()));
        history.setFromOwnerDeptName(resolveDeptName(reqDTO.getFromOwnerDeptId()));
        history.setFromOwnerUserName(resolveUserName(reqDTO.getFromOwnerUserId()));
        history.setToOwnerDeptName(resolveDeptName(reqDTO.getToOwnerDeptId()));
        history.setToOwnerUserName(resolveUserName(reqDTO.getToOwnerUserId()));
        history.setOperatorUserName(resolveUserName(reqDTO.getOperatorUserId()));
        history.setOperateTime(LocalDateTime.now());
        int insertedRows = projectDispatchHistoryMapper.insert(history);
        if (insertedRows != 1) {
            throw persistenceWriteFailure(insertedRows);
        }
        if (history.getId() == null) {
            throw new IllegalStateException("Persistence write failed: operation=insert project dispatch history, "
                    + "actualRows=1, expectedRows=1, generatedId=null");
        }
        return history.getId();
    }

    @Override
    public boolean hasEffectiveDispatchHistory(Long processTaskId, Long ownerDeptId, Long ownerUserId) {
        ProjectDispatchHistoryDO latestHistory = projectDispatchHistoryMapper
                .selectLatestOwnerChangeByProcessTaskId(processTaskId);
        return latestHistory != null
                && !ObjectUtil.equal(ProjectDispatchActionEnum.WITHDRAW.getAction(), latestHistory.getActionType())
                && ObjectUtil.equal(ownerDeptId, latestHistory.getToOwnerDeptId())
                && ObjectUtil.equal(ownerUserId, latestHistory.getToOwnerUserId());
    }

    @Override
    public ProjectDispatchHistoryDO getDispatchHistory(Long id) {
        return restoreAuditData(projectDispatchHistoryMapper.selectById(id));
    }

    @Override
    public ProjectDispatchHistoryDO validateDispatchHistory(Long id) {
        ProjectDispatchHistoryDO history = projectDispatchHistoryMapper.selectById(id);
        if (history == null) {
            throw exception(DISPATCH_HISTORY_NOT_EXISTS);
        }
        return restoreAuditData(history);
    }

    @Override
    public PageResult<ProjectDispatchHistoryDO> getDispatchHistoryPage(ProjectDispatchHistoryPageReqVO pageReqVO) {
        PageResult<ProjectDispatchHistoryDO> pageResult = projectDispatchHistoryMapper.selectPage(pageReqVO);
        if (pageResult != null && pageResult.getList() != null) {
            pageResult.getList().forEach(this::restoreAuditData);
        }
        return pageResult;
    }

    private Map<String, Object> copyCustomData(ProjectDispatchRecordReqDTO reqDTO) {
        Map<String, Object> customData = reqDTO.getCustomData() == null
                ? new LinkedHashMap<>() : new LinkedHashMap<>(reqDTO.getCustomData());
        if (customData.containsKey(DISPATCH_AUDIT_DATA_KEY)) {
            throw new IllegalArgumentException("customData uses reserved dispatch history audit key");
        }
        return customData.isEmpty() ? null : customData;
    }

    private String resolveUserName(Long userId) {
        if (userId == null) {
            return null;
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        return user == null ? null : user.getNickname();
    }

    private String resolveDeptName(Long deptId) {
        if (deptId == null) {
            return null;
        }
        DeptRespDTO dept = deptApi.getDept(deptId);
        return dept == null ? null : dept.getName();
    }

    private Map<String, Object> copySnapshot(Map<String, Object> snapshot) {
        return snapshot == null ? null : copySnapshotMap(snapshot);
    }

    private Map<String, Object> copySnapshotMap(Map<?, ?> snapshot) {
        Map<String, Object> copy = new LinkedHashMap<>();
        snapshot.forEach((key, value) -> copy.put(String.valueOf(key), copySnapshotValue(value)));
        return copy;
    }

    private Object copySnapshotValue(Object value) {
        if (value instanceof Map) {
            return copySnapshotMap((Map<?, ?>) value);
        }
        if (value instanceof List) {
            List<Object> copy = new ArrayList<>();
            ((List<?>) value).forEach(item -> copy.add(copySnapshotValue(item)));
            return copy;
        }
        if (value instanceof Set) {
            Set<Object> copy = new LinkedHashSet<>();
            ((Set<?>) value).forEach(item -> copy.add(copySnapshotValue(item)));
            return copy;
        }
        return value;
    }

    private ProjectDispatchHistoryDO restoreAuditData(ProjectDispatchHistoryDO history) {
        if (history == null) {
            return history;
        }
        if (history.getCustomData() != null) {
            Map<String, Object> persistedCustomData = history.getCustomData();
            Object rawAuditData = persistedCustomData.get(DISPATCH_AUDIT_DATA_KEY);
            if (rawAuditData != null) {
                if (!(rawAuditData instanceof Map)) {
                    throw new IllegalStateException("Invalid dispatch history audit payload");
                }
                Map<?, ?> auditData = (Map<?, ?>) rawAuditData;
                if (history.getTransferProgress() == null) {
                    history.setTransferProgress(toBigDecimal(auditData.get(TRANSFER_PROGRESS_KEY)));
                }
                if (history.getBeforeSnapshot() == null) {
                    history.setBeforeSnapshot(toSnapshot(auditData.get(BEFORE_SNAPSHOT_KEY)));
                }
                if (history.getAfterSnapshot() == null) {
                    history.setAfterSnapshot(toSnapshot(auditData.get(AFTER_SNAPSHOT_KEY)));
                }
                Map<String, Object> publicCustomData = new LinkedHashMap<>(persistedCustomData);
                publicCustomData.remove(DISPATCH_AUDIT_DATA_KEY);
                history.setCustomData(publicCustomData.isEmpty() ? null : publicCustomData);
            }
        }
        restoreLegacyReassignData(history);
        return history;
    }

    private void restoreLegacyReassignData(ProjectDispatchHistoryDO history) {
        Map<String, Object> beforeSnapshot = history.getBeforeSnapshot();
        if (beforeSnapshot == null) {
            return;
        }
        Long previousDeptId = history.getFromOwnerDeptId() != null
                ? history.getFromOwnerDeptId() : toLong(beforeSnapshot.get("ownerDeptId"));
        Long previousUserId = history.getFromOwnerUserId() != null
                ? history.getFromOwnerUserId() : toLong(beforeSnapshot.get("ownerUserId"));
        if (history.getFromOwnerDeptId() == null && previousDeptId != null) {
            history.setFromOwnerDeptId(previousDeptId);
            history.setFromOwnerDeptName(resolveDeptName(previousDeptId));
        }
        if (history.getFromOwnerUserId() == null && previousUserId != null) {
            history.setFromOwnerUserId(previousUserId);
            history.setFromOwnerUserName(resolveUserName(previousUserId));
        }
        boolean ownerChanged = !ObjectUtil.equal(previousDeptId, history.getToOwnerDeptId())
                || !ObjectUtil.equal(previousUserId, history.getToOwnerUserId());
        if ((previousDeptId != null || previousUserId != null) && ownerChanged
                && ObjectUtil.equal(ProjectDispatchActionEnum.DISPATCH.getAction(), history.getActionType())) {
            history.setActionType(ProjectDispatchActionEnum.REASSIGN.getAction());
        }
    }

    private Long toLong(Object value) {
        if (value == null || value instanceof Long) {
            return (Long) value;
        }
        if (value instanceof Number || value instanceof String) {
            return Long.valueOf(value.toString());
        }
        throw new IllegalStateException("Invalid dispatch history owner id");
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null || value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number || value instanceof String) {
            return new BigDecimal(value.toString());
        }
        throw new IllegalStateException("Invalid dispatch history transfer progress");
    }

    private Map<String, Object> toSnapshot(Object value) {
        if (value == null) {
            return null;
        }
        if (!(value instanceof Map)) {
            throw new IllegalStateException("Invalid dispatch history task snapshot");
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        ((Map<?, ?>) value).forEach((key, item) -> snapshot.put(String.valueOf(key), item));
        return snapshot;
    }

    private IllegalStateException persistenceWriteFailure(int actualRows) {
        return new IllegalStateException("Persistence write failed: operation=insert project dispatch history, "
                + "actualRows=" + actualRows + ", expectedRows=1");
    }

}
