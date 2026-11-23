package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.INTERNAL_SERVER_ERROR;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;

@Service
@Validated
@Slf4j
public class ProjectMaterialServiceImpl implements ProjectMaterialService {

    private static final String OBJECT_CODE = "project_material";
    private static final int REASON_MAX_LENGTH = 500;
    private static final BigDecimal MAX_SAFE_STOCK = new BigDecimal("99999999999999");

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
        if (createReqVO.getSafeStock() != null) {
            validateSafeStock(createReqVO.getSafeStock());
        }
        validateMaterialCodeUnique(null, createReqVO.getMaterialCode());
        ProjectMaterialDO material = BeanUtils.toBean(createReqVO, ProjectMaterialDO.class);
        material.setTaxRate(ProjectTaxMoney.rate(createReqVO.getTaxRate(),"物料参考单价"));
        material.setReferencePrice(material.getReferencePrice()==null?BigDecimal.ZERO:material.getReferencePrice().setScale(2,RoundingMode.HALF_UP));
        material.setNetReferencePrice(ProjectTaxMoney.net(material.getReferencePrice(),material.getTaxRate()));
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
        BigDecimal safeStock = updateReqVO.getSafeStock();
        if (safeStock != null && before.getSafeStock() != null && safeStock.compareTo(before.getSafeStock()) == 0) {
            // 历史小数原值继续有效，编辑其他档案字段时不重新写入。
            safeStock = null;
        }
        if (safeStock != null) {
            validateSafeStock(safeStock);
        }
        validateMaterialCodeUnique(updateReqVO.getId(), updateReqVO.getMaterialCode());
        ProjectMaterialDO updateObj = BeanUtils.toBean(updateReqVO, ProjectMaterialDO.class);
        if(updateObj.getReferencePrice()!=null)updateObj.setReferencePrice(updateObj.getReferencePrice().setScale(2,RoundingMode.HALF_UP));
        updateObj.setTaxRate(ProjectTaxMoney.resolveRate(before.getTaxRate(),updateReqVO.getTaxRate(),"物料参考单价"));
        BigDecimal referencePrice=updateObj.getReferencePrice()==null?before.getReferencePrice():updateObj.getReferencePrice();
        updateObj.setNetReferencePrice(ProjectTaxMoney.net(referencePrice,updateObj.getTaxRate()));
        // 库存只由首次初始化、出入库记账修改，档案保存不写回客户端的库存快照。
        updateObj.setCurrentStock(null);
        updateObj.setAvailableStock(null);
        updateObj.setSafeStock(safeStock);
        int updated = projectMaterialMapper.updateById(updateObj);
        if (updated != 1) throw persistenceWriteFailure("update material", updated, 1);
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSafeStock(Long id, BigDecimal safeStock) {
        validateSafeStock(safeStock);
        try {
            ProjectMaterialDO material = projectMaterialMapper.selectByIdForUpdate(id);
            if (material == null) {
                log.warn("安全库存设置失败：物料不存在或无权访问，物料编号={}", id);
                throw new ServiceException(MATERIAL_NOT_EXISTS.getCode(), "安全库存设置失败：物料不存在或无权访问");
            }
            if (material.getSafeStock() != null && safeStock.compareTo(material.getSafeStock()) == 0) {
                return;
            }
            int updated = projectMaterialMapper.updateById(ProjectMaterialDO.builder().id(id).safeStock(safeStock).build());
            if (updated != 1) {
                log.error("安全库存设置失败：更新的物料行数不符合预期，物料编号={}，行数={}", id, updated);
                throw new ServiceException(INTERNAL_SERVER_ERROR.getCode(), "安全库存设置失败：未保存，请刷新后重试");
            }
        } catch (DataAccessException error) {
            log.error("安全库存设置失败：数据库访问异常，物料编号={}", id, error);
            throw new ServiceException(INTERNAL_SERVER_ERROR.getCode(), "安全库存设置失败：暂时无法保存，请稍后重试");
        }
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

    private void validateSafeStock(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.compareTo(MAX_SAFE_STOCK) > 0
                || value.stripTrailingZeros().scale() > 0) {
            String message = "安全库存设置失败：请输入最多14位的非负整数";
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
        snapshot.put("taxRate", material.getTaxRate());
        snapshot.put("netReferencePrice", material.getNetReferencePrice());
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
