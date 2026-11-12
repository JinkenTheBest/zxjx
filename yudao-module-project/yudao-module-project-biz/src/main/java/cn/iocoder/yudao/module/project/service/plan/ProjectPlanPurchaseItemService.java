package cn.iocoder.yudao.module.project.service.plan;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** Purchase details share the owning plan transaction and row lock. */
@Service
@Slf4j
public class ProjectPlanPurchaseItemService {
    @Resource
    private ProjectPlanPurchaseItemMapper itemMapper;
    @Resource
    private ProjectMaterialMapper materialMapper;
    @Resource
    private ProjectBaseMapper projectMapper;
    @Resource
    private ProjectResponseNameAssembler projectNames;

    public static boolean isPurchase(String planType) {
        return "purchase".equalsIgnoreCase(planType == null ? null : planType.trim())
                || "采购".equals(planType == null ? null : planType.trim());
    }

    public List<ProjectPlanPurchaseItemVO> getItems(Long planId) {
        List<ProjectPlanPurchaseItemVO> items = projectNames.fill(BeanUtils.toBean(itemMapper.selectListByPlanApprovalId(planId), ProjectPlanPurchaseItemVO.class));
        if (items.isEmpty()) return items;
        Map<Long, ProjectMaterialDO> materials = materialMapper.selectBatchIds(items.stream()
                .map(ProjectPlanPurchaseItemVO::getMaterialId).distinct().collect(Collectors.toList())).stream()
                .collect(Collectors.toMap(ProjectMaterialDO::getId, material -> material));
        for (ProjectPlanPurchaseItemVO item : items) {
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            if (material != null) item.setSpecModel(material.getSpecModel());
        }
        return items;
    }

    public void replaceItems(Long planId, String planType, List<ProjectPlanPurchaseItemVO> items) {
        List<ProjectPlanPurchaseItemVO> accepted = isPurchase(planType) ? items : Collections.emptyList();
        if (isPurchase(planType)) validateForApplication(accepted);
        int previousCount = itemMapper.selectListByPlanApprovalId(planId).size();
        if (itemMapper.deleteByPlanApprovalId(planId) != previousCount) {
            throw new IllegalStateException("采购明细替换失败，请刷新后重试");
        }
        if (accepted == null) return;
        for (ProjectPlanPurchaseItemVO item : accepted) {
            ProjectPlanPurchaseItemDO row = BeanUtils.toBean(item, ProjectPlanPurchaseItemDO.class);
            row.setId(null);
            row.setPlanApprovalId(planId);
            if (itemMapper.insert(row) != 1) throw new IllegalStateException("采购明细保存失败");
        }
    }

    public void validateForSubmit(Long planId, String planType) {
        if (isPurchase(planType)) validateForApplication(getItems(planId));
    }

    public void validateLockedPricing(Long planId, BigDecimal amount) {
        validatePricingComplete(BeanUtils.toBean(itemMapper.selectListByPlanApprovalIdForUpdate(planId),
                ProjectPlanPurchaseItemVO.class), amount);
    }

    public static BigDecimal lineAmount(BigDecimal qty, BigDecimal unitPrice) {
        return qty.multiply(unitPrice);
    }

    public void validateForApplication(List<ProjectPlanPurchaseItemVO> items) {
        if (items == null || items.isEmpty()) throw exception0(BAD_REQUEST.getCode(), "采购计划至少填写一条物料明细");
        if (items.size() > 500) throw exception0(BAD_REQUEST.getCode(), "采购明细不能超过 500 条");

        for (ProjectPlanPurchaseItemVO item : items) {
            if (item == null || item.getMaterialId() == null) throw exception0(BAD_REQUEST.getCode(), "请选择采购物料");
            validateOwnership(item.getOwnerType(), item.getProjectId());
            if ("PROJECT".equals(item.getOwnerType()) && projectMapper.selectByIdForApplication(item.getProjectId()) == null)
                throw ownershipInvalid("项目采购必须关联有效项目");
            ProjectMaterialDO material = materialMapper.selectById(item.getMaterialId());
            if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) {
                throw exception0(BAD_REQUEST.getCode(), "采购物料不存在或已停用，请选择已启用的物料档案");
            }
            validateQuantity(item.getQty(), "采购申请");
            if (item.getUnitPrice() != null) throw applicationInvalid("申请阶段不能填写单价");
            item.setMaterialName(material.getMaterialName());
            item.setSpecModel(material.getSpecModel());
            item.setUnit(material.getUnit());
        }
    }

    public static void validatePricingComplete(List<ProjectPlanPurchaseItemVO> items, BigDecimal amount) {
        if (items == null || items.isEmpty()) throw pricingInvalid("采购审批", "尚未完成采购定价，明细不能为空");
        BigDecimal total = BigDecimal.ZERO;
        for (int index = 0; index < items.size(); index++) {
            ProjectPlanPurchaseItemVO item = items.get(index);
            String node = "采购审批第" + (index + 1) + "行";
            if (item == null) throw pricingInvalid(node, "采购明细不能为空");
            validateQuantity(item.getQty(), node);
            validatePrice(item.getUnitPrice(), node);
            total = total.add(lineAmount(item.getQty(), item.getUnitPrice()));
            validateMoney(total, node);
        }
        if (amount == null || amount.compareTo(total.setScale(2, RoundingMode.HALF_UP)) != 0)
            throw pricingInvalid("采购审批", "采购定价总额与明细计算结果不一致");
        validateMoney(amount, "采购审批");
    }

    public static void validateQuantity(BigDecimal value, String node) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 0
                || value.compareTo(new BigDecimal("99999999999999")) > 0)
            throw pricingInvalid(node, "采购数量必须为正整数，最多14位整数");
    }

    public static void validatePrice(BigDecimal value, String node) {
        if (value == null || value.signum() <= 0 || value.scale() > 8)
            throw pricingInvalid(node, "尚未完成采购定价，单价必须大于0且最多八位小数");
        validateMoney(value, node);
    }

    public static void validateMoney(BigDecimal value, String node) {
        if (value.compareTo(new BigDecimal("9999999999999999.99")) > 0)
            throw pricingInvalid(node, "采购金额超过数据库允许的最大值9999999999999999.99");
    }

    private static RuntimeException pricingInvalid(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        return exception0(BAD_REQUEST.getCode(), node + "失败：" + reason);
    }

    public static void validateApplicationAmount(BigDecimal amount) {
        if (amount != null) throw applicationInvalid("申请阶段不能填写采购总额");
    }

    private static RuntimeException applicationInvalid(String reason) {
        log.warn("采购申请失败：{}", reason);
        return exception0(BAD_REQUEST.getCode(), "采购申请失败：" + reason);
    }

    public static void validateOwnership(String ownerType, Long projectId) {
        if (!"PROJECT".equals(ownerType) && !"COMPANY".equals(ownerType))
            throw ownershipInvalid("请选择明确的采购归属类型：项目或公司");
        if ("PROJECT".equals(ownerType) && projectId == null)
            throw ownershipInvalid("项目采购必须关联有效项目");
        if ("COMPANY".equals(ownerType) && projectId != null)
            throw ownershipInvalid("公司采购不能关联项目");
    }

    private static RuntimeException ownershipInvalid(String reason) {
        log.warn("采购明细归属校验失败：{}", reason);
        return exception0(BAD_REQUEST.getCode(), "采购明细归属校验失败：" + reason);
    }

}
