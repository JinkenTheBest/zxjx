package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingIssueMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReceiptMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 只给已授权库存流水补可见物料和业务名称，不改库存查询、数量或冲销语义。 */
@Component
public class ProjectStockLedgerResponseAssembler {

    @Resource private AdminUserApi adminUserApi;
    @Resource private ProjectMaterialMapper materialMapper;
    @Resource private ProjectMaterialRequisitionMapper requisitionMapper;
    @Resource private ProjectProductInboundMapper inboundMapper;
    @Resource private ProjectProductOutboundMapper outboundMapper;
    @Resource private ProjectPurchaseInboundMapper purchaseInboundMapper;
    @Resource private ProjectOutsourcingIssueMapper issueMapper;
    @Resource private ProjectOutsourcingReceiptMapper receiptMapper;
    @Resource private ProjectOutsourcingReconciliationMapper reconciliationMapper;

    public List<ProjectStockLedgerRespVO> assemble(List<ProjectStockLedgerDO> ledgers) {
        if (ledgers.isEmpty()) return Collections.emptyList();
        List<ProjectStockLedgerRespVO> responses = BeanUtils.toBean(ledgers, ProjectStockLedgerRespVO.class);
        fillMaterialNames(responses);
        fillOperators(responses);
        for (ProjectStockLedgerRespVO row : responses) {
            if (StrUtil.isBlank(row.getQuantityScope())) {
                String type = row.getBizType();
                if ("material_requisition".equals(type) || "MATERIAL_INITIAL".equals(type)
                        || "MATERIAL_ADJUSTMENT".equals(type) || "MATERIAL_RECONCILIATION".equals(type)) {
                    row.setQuantityScope("material");
                } else if ("product_inbound".equals(type) || "product_outbound".equals(type)
                        || (type != null && type.startsWith("outsourcing"))) {
                    row.setQuantityScope("warehouse");
                }
            }
            if ("system:MAT-115".equals(row.getCreator())) row.setOperatorName("系统库存补正（MAT-115）");
        }

        for (BusinessType type : BusinessType.values()) {
            List<ProjectStockLedgerRespVO> group = responses.stream()
                    .filter(row -> row.getBizId() != null && type.value.equals(row.getBizType()))
                    .collect(Collectors.toList());
            if (group.isEmpty()) continue;
            List<Long> ids = group.stream().map(ProjectStockLedgerRespVO::getBizId)
                    .distinct().collect(Collectors.toList());
            Map<Long, BusinessName> names = query(type, ids);
            for (ProjectStockLedgerRespVO response : group) {
                BusinessName name = names.get(response.getBizId());
                if (name != null) {
                    // 已授权流水的历史单号优先，关联单据只补缺失值。
                    if (StrUtil.isBlank(response.getBizNo())) response.setBizNo(name.no);
                    response.setBizDescription(name.description);
                }
            }
        }
        return responses;
    }

    private void fillOperators(List<ProjectStockLedgerRespVO> responses) {
        Map<String, Long> ids = new HashMap<>();
        for (ProjectStockLedgerRespVO row : responses) {
            String creator = row.getCreator();
            if (creator != null && creator.matches("[0-9]{1,19}")
                    && new java.math.BigInteger(creator).compareTo(java.math.BigInteger.valueOf(Long.MAX_VALUE)) <= 0) {
                ids.put(creator, Long.valueOf(creator));
            }
        }
        if (ids.isEmpty()) return;
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(ids.values());
        for (ProjectStockLedgerRespVO row : responses) {
            Long userId = ids.get(row.getCreator());
            AdminUserRespDTO user = userId == null ? null : users.get(userId);
            if (user != null) row.setOperatorName(user.getNickname());
        }
    }

    private void fillMaterialNames(List<ProjectStockLedgerRespVO> responses) {
        List<Long> ids = responses.stream().map(ProjectStockLedgerRespVO::getMaterialId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return;
        Map<Long, ProjectMaterialDO> materials = materialMapper.selectList(new LambdaQueryWrapperX<ProjectMaterialDO>()
                        .select(ProjectMaterialDO::getId, ProjectMaterialDO::getMaterialName)
                        .eq(ProjectMaterialDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                        .in(ProjectMaterialDO::getId, ids)).stream()
                .collect(Collectors.toMap(ProjectMaterialDO::getId, Function.identity()));
        responses.forEach(row -> {
            ProjectMaterialDO material = materials.get(row.getMaterialId());
            if (material != null) row.setMaterialName(material.getMaterialName());
        });
    }

    private Map<Long, BusinessName> query(BusinessType type, List<Long> ids) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Map<Long, BusinessName> names = new HashMap<>();
        switch (type) {
            case MATERIAL_REQUISITION:
                requisitionMapper.selectList(new LambdaQueryWrapperX<ProjectMaterialRequisitionDO>()
                        .select(ProjectMaterialRequisitionDO::getId, ProjectMaterialRequisitionDO::getRequisitionNo,
                                ProjectMaterialRequisitionDO::getReason)
                        .eq(ProjectMaterialRequisitionDO::getTenantId, tenantId).in(ProjectMaterialRequisitionDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getRequisitionNo(), row.getReason())));
                break;
            case PRODUCT_INBOUND:
                inboundMapper.selectList(new LambdaQueryWrapperX<ProjectProductInboundDO>()
                        .select(ProjectProductInboundDO::getId, ProjectProductInboundDO::getInboundNo, ProjectProductInboundDO::getRemark)
                        .eq(ProjectProductInboundDO::getTenantId, tenantId).in(ProjectProductInboundDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getInboundNo(), row.getRemark())));
                break;
            case PURCHASE_INBOUND:
                purchaseInboundMapper.selectList(new LambdaQueryWrapperX<ProjectPurchaseInboundDO>()
                        .select(ProjectPurchaseInboundDO::getId, ProjectPurchaseInboundDO::getInboundNo,
                                ProjectPurchaseInboundDO::getPlanNo)
                        .eq(ProjectPurchaseInboundDO::getTenantId, tenantId).in(ProjectPurchaseInboundDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getInboundNo(),
                                StrUtil.isBlank(row.getPlanNo()) ? "采购入库" : "采购计划：" + row.getPlanNo())));
                break;
            case PRODUCT_OUTBOUND:
                outboundMapper.selectList(new LambdaQueryWrapperX<ProjectProductOutboundDO>()
                        .select(ProjectProductOutboundDO::getId, ProjectProductOutboundDO::getOutboundNo, ProjectProductOutboundDO::getRemark)
                        .eq(ProjectProductOutboundDO::getTenantId, tenantId).in(ProjectProductOutboundDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getOutboundNo(), row.getRemark())));
                break;
            case OUTSOURCING_ISSUE:
                issueMapper.selectList(new LambdaQueryWrapperX<ProjectOutsourcingIssueDO>()
                        .select(ProjectOutsourcingIssueDO::getId, ProjectOutsourcingIssueDO::getIssueNo, ProjectOutsourcingIssueDO::getRemark)
                        .eq(ProjectOutsourcingIssueDO::getTenantId, tenantId).in(ProjectOutsourcingIssueDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getIssueNo(), row.getRemark())));
                break;
            case OUTSOURCING_RECEIPT:
                receiptMapper.selectList(new LambdaQueryWrapperX<ProjectOutsourcingReceiptDO>()
                        .select(ProjectOutsourcingReceiptDO::getId, ProjectOutsourcingReceiptDO::getReceiptNo,
                                ProjectOutsourcingReceiptDO::getRemark)
                        .eq(ProjectOutsourcingReceiptDO::getTenantId, tenantId).in(ProjectOutsourcingReceiptDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getReceiptNo(), row.getRemark())));
                break;
            case OUTSOURCING_RECONCILIATION:
                reconciliationMapper.selectList(new LambdaQueryWrapperX<ProjectOutsourcingReconciliationDO>()
                        .select(ProjectOutsourcingReconciliationDO::getId, ProjectOutsourcingReconciliationDO::getReconciliationNo,
                                ProjectOutsourcingReconciliationDO::getRemark)
                        .eq(ProjectOutsourcingReconciliationDO::getTenantId, tenantId)
                        .in(ProjectOutsourcingReconciliationDO::getId, ids))
                        .forEach(row -> names.put(row.getId(), new BusinessName(row.getReconciliationNo(), row.getRemark())));
                break;
            default:
                throw new IllegalArgumentException("Unsupported stock business: " + type);
        }
        return names;
    }

    @AllArgsConstructor
    private static class BusinessName {
        private final String no;
        private final String description;
    }

    @AllArgsConstructor
    private enum BusinessType {
        MATERIAL_REQUISITION(ProjectBizTypeConstants.MATERIAL_REQUISITION),
        PRODUCT_INBOUND(ProjectBizTypeConstants.PRODUCT_INBOUND),
        PURCHASE_INBOUND(ProjectBizTypeConstants.PURCHASE_INBOUND),
        PRODUCT_OUTBOUND(ProjectBizTypeConstants.PRODUCT_OUTBOUND),
        OUTSOURCING_ISSUE("OUTSOURCING_ISSUE"),
        OUTSOURCING_RECEIPT("OUTSOURCING_RECEIPT"),
        OUTSOURCING_RECONCILIATION("OUTSOURCING_RECONCILIATION");

        private final String value;
    }
}
