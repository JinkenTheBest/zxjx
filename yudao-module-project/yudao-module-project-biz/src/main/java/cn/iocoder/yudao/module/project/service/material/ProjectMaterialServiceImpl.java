package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;

@Service
@Validated
@Slf4j
public class ProjectMaterialServiceImpl implements ProjectMaterialService {

    private static final String OBJECT_CODE = "project_material";
    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMaterial(ProjectMaterialSaveReqVO createReqVO) {
        validateStockUnchanged(createReqVO.getCurrentStock(), BigDecimal.ZERO);
        validateStockUnchanged(createReqVO.getAvailableStock(), BigDecimal.ZERO);
        validateMaterialCodeUnique(null, createReqVO.getMaterialCode());
        ProjectMaterialDO material = BeanUtils.toBean(createReqVO, ProjectMaterialDO.class);
        material.setCurrentStock(BigDecimal.ZERO);
        material.setAvailableStock(BigDecimal.ZERO);
        int inserted = projectMaterialMapper.insert(material);
        if (inserted != 1) throw persistenceWriteFailure("create material", inserted, 1);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, material.getId(), createReqVO.getCustomData());
        return material.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMaterial(ProjectMaterialSaveReqVO updateReqVO) {
        ProjectMaterialDO before = validateMaterialExistsForUpdate(updateReqVO.getId());
        validateStockUnchanged(updateReqVO.getCurrentStock(), before.getCurrentStock());
        validateStockUnchanged(updateReqVO.getAvailableStock(), before.getAvailableStock());
        validateMaterialCodeUnique(updateReqVO.getId(), updateReqVO.getMaterialCode());
        ProjectMaterialDO updateObj = BeanUtils.toBean(updateReqVO, ProjectMaterialDO.class);
        // 库存只由首次初始化、出入库记账修改，档案保存不写回客户端的库存快照。
        updateObj.setCurrentStock(null);
        updateObj.setAvailableStock(null);
        int updated = projectMaterialMapper.updateById(updateObj);
        if (updated != 1) throw persistenceWriteFailure("update material", updated, 1);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMaterial(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectMaterialDO material = validateMaterialExistsForUpdate(id);
        int deletedRows = projectMaterialMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("delete material", deletedRows, 1);
        }
        projectCustomIndexService.deleteIndex(OBJECT_CODE, id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .actionType("material_delete")
                .actionName("删除物料档案")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(material))
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    private void validateStockUnchanged(BigDecimal requested, BigDecimal current) {
        if (requested != null && (current == null || requested.compareTo(current) != 0)) {
            String message = "物料保存失败：库存只能通过首次初始化或出入库变更";
            log.warn(message);
            throw new ServiceException(BAD_REQUEST.getCode(), message);
        }
    }

    private ProjectMaterialDO validateMaterialExistsForUpdate(Long id) {
        ProjectMaterialDO material = projectMaterialMapper.selectByIdForUpdate(id);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 characters");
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
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows, int expectedRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
    }

    private Map<String, Object> buildSnapshot(ProjectMaterialDO material) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", material.getId());
        snapshot.put("materialCode", material.getMaterialCode());
        snapshot.put("materialName", material.getMaterialName());
        snapshot.put("specModel", material.getSpecModel());
        snapshot.put("unit", material.getUnit());
        snapshot.put("safeStock", material.getSafeStock());
        snapshot.put("maxStock", material.getMaxStock());
        snapshot.put("currentStock", material.getCurrentStock());
        snapshot.put("availableStock", material.getAvailableStock());
        snapshot.put("referencePrice", material.getReferencePrice());
        snapshot.put("warningLevel", material.getWarningLevel());
        snapshot.put("status", material.getStatus());
        snapshot.put("customData", material.getCustomData());
        return snapshot;
    }

    private void validateMaterialCodeUnique(Long id, String materialCode) {
        ProjectMaterialDO material = projectMaterialMapper.selectByMaterialCode(materialCode);
        if (material == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(material.getId(), id)) {
            throw exception(MATERIAL_CODE_DUPLICATE);
        }
    }

    @Override
    public ProjectMaterialDO getMaterial(Long id) {
        return projectMaterialMapper.selectById(id);
    }

    @Override
    public ProjectMaterialDO validateMaterial(Long id) {
        ProjectMaterialDO material = projectMaterialMapper.selectById(id);
        if (material == null) {
            throw exception(MATERIAL_NOT_EXISTS);
        }
        return material;
    }

    @Override
    public PageResult<ProjectMaterialDO> getMaterialPage(ProjectMaterialPageReqVO pageReqVO) {
        return projectMaterialMapper.selectPage(pageReqVO);
    }

}
