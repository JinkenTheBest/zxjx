package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptConsumptionMappingMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptItemMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingConsumptionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_PERSISTENCE_FAILED;

@Component
public class ProjectOutsourcingReceiptDraftPersistence {

    @Resource private ProjectOutsourcingReceiptItemMapper receiptItemMapper;
    @Resource private ProjectOutsourcingReceiptConsumptionMappingMapper consumptionMappingMapper;
    @Resource private ProjectOutsourcingReceiptCommandValidator commandValidator;

    public List<ProjectOutsourcingReceiptItemDO> replaceItems(Long receiptId,
            List<ProjectOutsourcingReceiptItemDTO> requests, ProjectOutsourcingOrderDO order,
            Map<Long, ProjectOutsourcingOrderItemDO> orderItems) {
        List<ProjectOutsourcingReceiptItemDO> values = new ArrayList<>();
        Map<Integer, List<ProjectOutsourcingConsumptionDTO>> consumptionsByIndex = new LinkedHashMap<>();
        for (int i = 0; i < requests.size(); i++) {
            ProjectOutsourcingReceiptItemDTO request = requests.get(i);
            ProjectOutsourcingOrderItemDO selected = commandValidator.requireItemForType(request, orderItems);
            ProjectOutsourcingReceiptItemDO item = ProjectOutsourcingReceiptItemDO.builder()
                    .receiptId(receiptId).orderItemId(request.getOrderItemId()).itemType(request.getItemType())
                    .materialId(selected.getMaterialId()).materialCodeSnapshot(selected.getMaterialCodeSnapshot())
                    .materialNameSnapshot(selected.getMaterialNameSnapshot())
                    .specModelSnapshot(selected.getSpecModelSnapshot()).unitSnapshot(selected.getUnitSnapshot())
                    .quantity(commandValidator.normalizeQuantity(request.getQuantity()))
                    .targetWarehouseCode(commandValidator.normalizeTarget(
                            request.getItemType(), request.getTargetWarehouseCode()))
                    .build();
            if (item.getTargetWarehouseCode() != null) {
                item.setTargetWarehouseName("默认仓库");
            }
            item.setTenantId(TenantContextHolder.getRequiredTenantId());
            requireSingleRow(receiptItemMapper.insert(item));
            requireGeneratedId(item.getId());
            values.add(item);
            consumptionsByIndex.put(i, request.getConsumptions());
        }
        for (int i = 0; i < values.size(); i++) {
            ProjectOutsourcingReceiptItemDO item = values.get(i);
            List<ProjectOutsourcingConsumptionDTO> consumptions = consumptionsByIndex.get(i);
            if (!"PROCESSED_OUTPUT".equals(item.getItemType())) {
                continue;
            }
            for (int sortNo = 0; sortNo < consumptions.size(); sortNo++) {
                ProjectOutsourcingConsumptionDTO consumption = consumptions.get(sortNo);
                ProjectOutsourcingReceiptConsumptionMappingDO mapping =
                        ProjectOutsourcingReceiptConsumptionMappingDO.builder()
                                .receiptId(receiptId).outputReceiptItemId(item.getId()).sortNo(sortNo)
                                .sourceIssueItemId(consumption.getIssueItemId())
                                .sourceOrderItemId(consumption.getOrderItemId())
                                .quantity(commandValidator.normalizeQuantity(consumption.getQuantity())).build();
                mapping.setTenantId(TenantContextHolder.getRequiredTenantId());
                requireSingleRow(consumptionMappingMapper.insert(mapping));
            }
        }
        return values;
    }

    public List<ProjectOutsourcingReceiptConsumptionMappingDO> persistResolvedMappings(
            List<ProjectOutsourcingReceiptConsumptionMappingDO> original,
            List<ProjectOutsourcingReceiptConsumptionMappingDO> resolved) {
        Map<String, ProjectOutsourcingReceiptConsumptionMappingDO> explicit = new LinkedHashMap<>();
        Map<String, ProjectOutsourcingReceiptConsumptionMappingDO> automatic = new LinkedHashMap<>();
        Map<Long, Integer> nextSortNo = new LinkedHashMap<>();
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : original) {
            nextSortNo.merge(mapping.getOutputReceiptItemId(), mapping.getSortNo() + 1, Math::max);
            if (mapping.getSourceIssueItemId() != null) {
                explicit.put(mappingKey(mapping.getOutputReceiptItemId(), mapping.getSourceIssueItemId()), mapping);
            } else {
                automatic.put(mappingKey(mapping.getOutputReceiptItemId(), mapping.getSourceOrderItemId()), mapping);
            }
        }
        Set<Long> reusedIds = new HashSet<>();
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : resolved) {
            ProjectOutsourcingReceiptConsumptionMappingDO existing = explicit.get(
                    mappingKey(mapping.getOutputReceiptItemId(), mapping.getSourceIssueItemId()));
            if (existing == null) {
                existing = automatic.get(
                        mappingKey(mapping.getOutputReceiptItemId(), mapping.getSourceOrderItemId()));
                if (existing != null && reusedIds.contains(existing.getId())) {
                    existing = null;
                }
            }
            mapping.setTenantId(TenantContextHolder.getRequiredTenantId());
            if (existing != null) {
                // Retain the original record and its occupied unique sort slot.
                mapping.setId(existing.getId());
                mapping.setSortNo(existing.getSortNo());
                requireSingleRow(consumptionMappingMapper.updateById(mapping));
                reusedIds.add(existing.getId());
            } else {
                mapping.setId(null);
                int sortNo = nextSortNo.getOrDefault(mapping.getOutputReceiptItemId(), 0);
                mapping.setSortNo(sortNo);
                nextSortNo.put(mapping.getOutputReceiptItemId(), sortNo + 1);
                requireSingleRow(consumptionMappingMapper.insert(mapping));
                requireGeneratedId(mapping.getId());
            }
        }
        for (ProjectOutsourcingReceiptConsumptionMappingDO mapping : original) {
            if (!reusedIds.contains(mapping.getId())) {
                if (mapping.getSourceIssueItemId() != null) {
                    throw exception(OUTSOURCING_PERSISTENCE_FAILED);
                }
                // BaseDO.deleted is @TableLogic: preserve merged demand rows and their sort slots.
                requireSingleRow(consumptionMappingMapper.deleteById(mapping.getId()));
            }
        }
        return resolved;
    }

    private String mappingKey(Long outputReceiptItemId, Long sourceId) {
        return outputReceiptItemId + ":" + sourceId;
    }

    private void requireGeneratedId(Long id) {
        if (id == null) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

    private void requireSingleRow(int affectedRows) {
        if (affectedRows != 1) {
            throw exception(OUTSOURCING_PERSISTENCE_FAILED);
        }
    }

}
