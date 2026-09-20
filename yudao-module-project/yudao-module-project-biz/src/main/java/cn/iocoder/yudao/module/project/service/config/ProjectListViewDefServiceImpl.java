package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectListViewDefServiceImpl implements ProjectListViewDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Resource
    private ProjectObjectDefMapper projectObjectDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createListViewDef(ProjectListViewDefSaveReqVO createReqVO) {
        validateObjectExists(createReqVO.getObjectCode());
        validateViewCodeUnique(null, createReqVO.getViewCode());
        ProjectListViewDefDO listViewDef = BeanUtils.toBean(createReqVO, ProjectListViewDefDO.class);
        applyDefaults(listViewDef);
        projectListViewDefMapper.insert(listViewDef);
        return listViewDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateListViewDef(ProjectListViewDefSaveReqVO updateReqVO) {
        validateListViewDefExists(updateReqVO.getId());
        validateObjectExists(updateReqVO.getObjectCode());
        validateViewCodeUnique(updateReqVO.getId(), updateReqVO.getViewCode());
        ProjectListViewDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectListViewDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectListViewDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateListViewDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteListViewDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectListViewDefDO listViewDef = validateListViewDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(listViewDef);
        int deletedRows = projectListViewDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteListViewDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_list_view_def")
                .bizId(id)
                .actionType("list_view_def_delete")
                .actionName("删除列表视图定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectListViewDefDO getListViewDef(Long id) {
        return validateListViewDefExists(id);
    }

    @Override
    public PageResult<ProjectListViewDefDO> getListViewDefPage(ProjectListViewDefPageReqVO pageReqVO) {
        return projectListViewDefMapper.selectPage(pageReqVO);
    }

    private ProjectListViewDefDO validateListViewDefExists(Long id) {
        ProjectListViewDefDO listViewDef = projectListViewDefMapper.selectById(id);
        if (listViewDef == null) {
            throw exception(LIST_VIEW_NOT_EXISTS);
        }
        return listViewDef;
    }

    private ProjectListViewDefDO validateListViewDefExistsForUpdate(Long id) {
        ProjectListViewDefDO listViewDef = projectListViewDefMapper.selectByIdForUpdate(id);
        if (listViewDef == null) {
            throw exception(LIST_VIEW_NOT_EXISTS);
        }
        return listViewDef;
    }

    private void validateObjectExists(String objectCode) {
        if (projectObjectDefMapper.selectByObjectCode(objectCode) == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
    }

    private void validateViewCodeUnique(Long id, String viewCode) {
        ProjectListViewDefDO existing = projectListViewDefMapper.selectByViewCode(viewCode);
        if (existing == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(existing.getId(), id)) {
            throw exception(LIST_VIEW_CODE_DUPLICATE);
        }
    }

    private void applyDefaults(ProjectListViewDefDO listViewDef) {
        if (listViewDef.getOwnerType() == null) {
            listViewDef.setOwnerType(0);
        }
        if (listViewDef.getDefaultFlag() == null) {
            listViewDef.setDefaultFlag(false);
        }
        if (listViewDef.getPageSize() == null) {
            listViewDef.setPageSize(20);
        }
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason cannot be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 code points");
        }
        return normalizedReason;
    }

    private String trimUnicodeWhitespace(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=1");
    }

    private Map<String, Object> copySnapshotMap(Map<String, Object> value) {
        return JsonUtils.convertObject(value, new TypeReference<Map<String, Object>>() { });
    }

    private Map<String, Object> buildSnapshot(ProjectListViewDefDO listViewDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", listViewDef.getId());
        snapshot.put("objectCode", listViewDef.getObjectCode());
        snapshot.put("viewCode", listViewDef.getViewCode());
        snapshot.put("viewName", listViewDef.getViewName());
        snapshot.put("scene", listViewDef.getScene());
        snapshot.put("ownerType", listViewDef.getOwnerType());
        snapshot.put("ownerId", listViewDef.getOwnerId());
        snapshot.put("defaultFlag", listViewDef.getDefaultFlag());
        snapshot.put("filterConfig", copySnapshotMap(listViewDef.getFilterConfig()));
        snapshot.put("sortConfig", copySnapshotMap(listViewDef.getSortConfig()));
        snapshot.put("pageSize", listViewDef.getPageSize());
        return snapshot;
    }

}
