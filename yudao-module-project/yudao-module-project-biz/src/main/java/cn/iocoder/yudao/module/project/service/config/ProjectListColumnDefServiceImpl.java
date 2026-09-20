package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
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
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FIELD_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_COLUMN_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;

@Service
@Validated
public class ProjectListColumnDefServiceImpl implements ProjectListColumnDefService {

    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectListColumnDefMapper projectListColumnDefMapper;
    @Resource
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    public Long createListColumnDef(ProjectListColumnDefSaveReqVO createReqVO) {
        validateListColumnReferences(createReqVO);
        ProjectListColumnDefDO listColumnDef = BeanUtils.toBean(createReqVO, ProjectListColumnDefDO.class);
        applyDefaults(listColumnDef);
        projectListColumnDefMapper.insert(listColumnDef);
        return listColumnDef.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateListColumnDef(ProjectListColumnDefSaveReqVO updateReqVO) {
        validateListColumnDefExists(updateReqVO.getId());
        validateListColumnReferences(updateReqVO);
        ProjectListColumnDefDO updateObj = BeanUtils.toBean(updateReqVO, ProjectListColumnDefDO.class);
        applyDefaults(updateObj);
        int updatedRows = projectListColumnDefMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("updateListColumnDef", updatedRows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteListColumnDef(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectListColumnDefDO listColumnDef = validateListColumnDefExistsForUpdate(id);
        Map<String, Object> beforeSnapshot = buildSnapshot(listColumnDef);
        int deletedRows = projectListColumnDefMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("deleteListColumnDef", deletedRows);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_list_column_def")
                .bizId(id)
                .actionType("list_column_def_delete")
                .actionName("删除列表列定义")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(beforeSnapshot)
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    @Override
    public ProjectListColumnDefDO getListColumnDef(Long id) {
        return validateListColumnDefExists(id);
    }

    @Override
    public PageResult<ProjectListColumnDefDO> getListColumnDefPage(ProjectListColumnDefPageReqVO pageReqVO) {
        return projectListColumnDefMapper.selectPage(pageReqVO);
    }

    private ProjectListColumnDefDO validateListColumnDefExists(Long id) {
        ProjectListColumnDefDO listColumnDef = projectListColumnDefMapper.selectById(id);
        if (listColumnDef == null) {
            throw exception(LIST_COLUMN_DEF_NOT_EXISTS);
        }
        return listColumnDef;
    }

    private ProjectListColumnDefDO validateListColumnDefExistsForUpdate(Long id) {
        ProjectListColumnDefDO listColumnDef = projectListColumnDefMapper.selectByIdForUpdate(id);
        if (listColumnDef == null) {
            throw exception(LIST_COLUMN_DEF_NOT_EXISTS);
        }
        return listColumnDef;
    }

    private void validateListColumnReferences(ProjectListColumnDefSaveReqVO reqVO) {
        ProjectListViewDefDO listViewDef = projectListViewDefMapper.selectById(reqVO.getViewId());
        if (listViewDef == null) {
            throw exception(LIST_VIEW_NOT_EXISTS);
        }
        if (projectFieldDefMapper.selectByObjectCodeAndFieldCode(listViewDef.getObjectCode(), reqVO.getFieldCode())
                == null) {
            throw exception(FIELD_DEF_NOT_EXISTS);
        }
    }

    private void applyDefaults(ProjectListColumnDefDO listColumnDef) {
        if (listColumnDef.getAlign() == null) {
            listColumnDef.setAlign("left");
        }
        if (listColumnDef.getVisible() == null) {
            listColumnDef.setVisible(true);
        }
        if (listColumnDef.getSortable() == null) {
            listColumnDef.setSortable(false);
        }
        if (listColumnDef.getSummary() == null) {
            listColumnDef.setSummary(false);
        }
        if (listColumnDef.getSortNo() == null) {
            listColumnDef.setSortNo(0);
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

    private Map<String, Object> buildSnapshot(ProjectListColumnDefDO listColumnDef) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", listColumnDef.getId());
        snapshot.put("viewId", listColumnDef.getViewId());
        snapshot.put("fieldCode", listColumnDef.getFieldCode());
        snapshot.put("title", listColumnDef.getTitle());
        snapshot.put("width", listColumnDef.getWidth());
        snapshot.put("fixed", listColumnDef.getFixed());
        snapshot.put("align", listColumnDef.getAlign());
        snapshot.put("visible", listColumnDef.getVisible());
        snapshot.put("sortable", listColumnDef.getSortable());
        snapshot.put("summary", listColumnDef.getSummary());
        snapshot.put("formatConfig", copySnapshotMap(listColumnDef.getFormatConfig()));
        snapshot.put("sortNo", listColumnDef.getSortNo());
        return snapshot;
    }

}
