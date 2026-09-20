package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_INVALID;

/**
 * Computes acceptance progress from aggregate database facts without loading acceptance rows.
 */
@Service
public class ProjectAcceptanceProgressServiceImpl implements ProjectAcceptanceProgressService {

    @Resource
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    public void recalculateAcceptanceProgress(ProjectBaseDO lockedProject) {
        BigDecimal productQty = lockedProject.getProductQty();
        if (productQty == null || productQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_PRODUCT_QUANTITY_INVALID);
        }
        BigDecimal initialBatchQty = defaultZero(
                acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(lockedProject.getId()));
        BigDecimal effectiveQualified = defaultZero(
                acceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(lockedProject.getId()));
        if (initialBatchQty.compareTo(BigDecimal.ZERO) < 0
                || effectiveQualified.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID);
        }
        if (effectiveQualified.compareTo(initialBatchQty) > 0
                || initialBatchQty.compareTo(productQty) > 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);
        }

        String progress;
        if (initialBatchQty.compareTo(BigDecimal.ZERO) == 0) {
            progress = ProjectAcceptanceProgressEnum.PENDING.getProgress();
        } else {
            int quantityComparison = effectiveQualified.compareTo(productQty);
            progress = quantityComparison == 0
                    ? ProjectAcceptanceProgressEnum.COMPLETED.getProgress()
                    : ProjectAcceptanceProgressEnum.PARTIAL.getProgress();
        }

        int updatedRows = projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(lockedProject.getId())
                .acceptanceStatus(progress)
                .build());
        if (updatedRows != 1) {
            throw new IllegalStateException("Failed to update acceptance progress for project "
                    + lockedProject.getId() + ": expected 1 updated row, actual rows=" + updatedRows);
        }
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
