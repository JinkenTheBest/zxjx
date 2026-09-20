package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceCapacityDTO;
import cn.iocoder.yudao.module.project.service.quality.dto.ProjectAcceptanceInboundCapacityDTO;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PRODUCT_INBOUND_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_INVALID;

/**
 * Read-only acceptance capacity query implementation.
 */
@Service
public class ProjectAcceptanceCapacityQueryServiceImpl implements ProjectAcceptanceCapacityQueryService {

    @Resource
    private ProjectBaseService projectBaseService;
    @Resource
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Resource
    private ProjectProductInboundItemMapper productInboundItemMapper;

    @Override
    public ProjectAcceptanceCapacityDTO getAcceptanceCapacity(Long projectId) {
        ProjectBaseDO project = projectBaseService.validateProject(projectId);
        BigDecimal productQty = project.getProductQty();
        if (productQty == null || productQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PROJECT_PRODUCT_QUANTITY_INVALID);
        }
        BigDecimal acceptedQty = defaultZero(
                acceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(projectId));
        if (acceptedQty.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_INVALID);
        }
        if (acceptedQty.compareTo(productQty) > 0) {
            throw exception(ACCEPTANCE_BATCH_QUANTITY_OVERFLOW);
        }
        return ProjectAcceptanceCapacityDTO.builder()
                .projectId(projectId)
                .productQty(productQty)
                .acceptedQty(acceptedQty)
                .remainingQty(productQty.subtract(acceptedQty))
                .acceptanceStatus(project.getAcceptanceStatus())
                .build();
    }

    @Override
    public List<ProjectAcceptanceInboundCapacityDTO> getInboundCapacityList(Long projectId) {
        projectBaseService.validateProject(projectId);
        List<ProjectAcceptanceRecordDO> records = acceptanceRecordMapper
                .selectInboundEligibleListByProjectId(projectId);
        if (records == null || records.isEmpty()) {
            return Collections.emptyList();
        }
        return records.stream().map(this::toInboundCapacity).collect(Collectors.toList());
    }

    private ProjectAcceptanceInboundCapacityDTO toInboundCapacity(ProjectAcceptanceRecordDO record) {
        BigDecimal qualifiedQty = defaultZero(record.getQualifiedQty());
        if (qualifiedQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw exception(PRODUCT_INBOUND_ACCEPTANCE_INVALID);
        }
        BigDecimal inboundQty = defaultZero(
                productInboundItemMapper.sumConfirmedQtyByAcceptanceRecordId(record.getId()));
        if (inboundQty.compareTo(BigDecimal.ZERO) < 0) {
            throw exception(PRODUCT_INBOUND_QUANTITY_INVALID);
        }
        if (inboundQty.compareTo(qualifiedQty) > 0) {
            throw exception(PRODUCT_INBOUND_ACCEPTANCE_QUANTITY_NOT_ENOUGH);
        }
        return ProjectAcceptanceInboundCapacityDTO.builder()
                .acceptanceRecordId(record.getId())
                .acceptanceNo(record.getAcceptanceNo())
                .acceptanceType(record.getAcceptanceType())
                .acceptanceDate(record.getAcceptanceDate())
                .status(record.getStatus())
                .result(record.getResult())
                .qualifiedQty(qualifiedQty)
                .inboundQty(inboundQty)
                .availableQty(qualifiedQty.subtract(inboundQty))
                .build();
    }

    private BigDecimal defaultZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
