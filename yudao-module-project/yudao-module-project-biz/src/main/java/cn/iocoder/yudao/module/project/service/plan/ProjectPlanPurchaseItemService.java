package cn.iocoder.yudao.module.project.service.plan;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanPurchaseItemVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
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
import java.util.Objects;
import java.util.Set;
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
        List<Long> legacyMaterialIds = items.stream().filter(item -> !Boolean.TRUE.equals(item.getManualMaterial()))
                .map(ProjectPlanPurchaseItemVO::getMaterialId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (legacyMaterialIds.isEmpty()) return items;
        Map<Long, ProjectMaterialDO> materials = materialMapper.selectBatchIds(legacyMaterialIds).stream()
                .collect(Collectors.toMap(ProjectMaterialDO::getId, material -> material));
        for (ProjectPlanPurchaseItemVO item : items) {
            if (Boolean.TRUE.equals(item.getManualMaterial())) continue;
            ProjectMaterialDO material = materials.get(item.getMaterialId());
            if (material != null) item.setSpecModel(material.getSpecModel());
        }
        return items;
    }

    public void fillOwnershipLabels(List<ProjectPlanApprovalRespVO> plans) {
        if (plans == null || plans.isEmpty()) return;
        List<ProjectPlanApprovalRespVO> purchases = plans.stream()
                .filter(plan -> isPurchase(plan.getPlanType())).collect(Collectors.toList());
        if (purchases.isEmpty()) return;
        List<Long> ids = purchases.stream().map(ProjectPlanApprovalRespVO::getId).collect(Collectors.toList());
        List<ProjectPlanPurchaseItemDO> ownership = itemMapper.selectOwnershipByPlanIds(ids);
        Map<Long, List<ProjectPlanPurchaseItemDO>> lines = ownership.stream()
                .collect(Collectors.groupingBy(ProjectPlanPurchaseItemDO::getPlanApprovalId));
        List<Long> projectIds = ownership.stream().filter(item -> "PROJECT".equals(item.getOwnerType()))
                .map(ProjectPlanPurchaseItemDO::getProjectId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        Map<Long, String> names = projectIds.isEmpty() ? Collections.emptyMap()
                : projectMapper.selectNamesByAuthorizedIds(projectIds).stream()
                .filter(project -> project.getProjectName() != null)
                .collect(Collectors.toMap(ProjectBaseDO::getId, ProjectBaseDO::getProjectName));
        for (ProjectPlanApprovalRespVO plan : purchases) {
            plan.setPurchaseOwnershipLabel(ownershipLabel(lines.getOrDefault(plan.getId(), Collections.emptyList()), names));
        }
    }

    private static String ownershipLabel(List<ProjectPlanPurchaseItemDO> items, Map<Long, String> names) {
        if (items.isEmpty() || items.stream().anyMatch(item ->
                !("PROJECT".equals(item.getOwnerType()) && item.getProjectId() != null)
                        && !("COMPANY".equals(item.getOwnerType()) && item.getProjectId() == null))) {
            return "采购归属未记录";
        }
        Set<Long> projects = items.stream().map(ProjectPlanPurchaseItemDO::getProjectId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        boolean company = items.stream().anyMatch(item -> "COMPANY".equals(item.getOwnerType()));
        if (projects.isEmpty()) return "公司采购";
        if (company) return "公司与项目采购";
        if (projects.size() > 1) return "多项目采购";
        return names.getOrDefault(projects.iterator().next(), "项目名称不可用");
    }

    public void replaceItems(Long planId, String planType, List<ProjectPlanPurchaseItemVO> items, boolean manualMaterial) {
        List<ProjectPlanPurchaseItemVO> accepted = isPurchase(planType) ? items : Collections.emptyList();
        if (isPurchase(planType)) validateForApplication(accepted, manualMaterial);
        int previousCount = itemMapper.selectListByPlanApprovalId(planId).size();
        if (itemMapper.deleteByPlanApprovalId(planId) != previousCount) {
            throw new IllegalStateException("采购明细替换失败，请刷新后重试");
        }
        if (accepted == null) return;
        for (ProjectPlanPurchaseItemVO item : accepted) {
            ProjectPlanPurchaseItemDO row = BeanUtils.toBean(item, ProjectPlanPurchaseItemDO.class);
            row.setId(null);
            row.setPlanApprovalId(planId);
            row.setManualMaterial(manualMaterial);
            if (!manualMaterial) row.setSpecModel(null);
            if (itemMapper.insert(row) != 1) throw new IllegalStateException("采购明细保存失败");
        }
    }

    public void validateForSubmit(Long planId, String planType, boolean manualMaterial) {
        if (!isPurchase(planType)) return;
        List<ProjectPlanPurchaseItemDO> rows = itemMapper.selectListByPlanApprovalId(planId);
        validateForApplication(BeanUtils.toBean(rows, ProjectPlanPurchaseItemVO.class), manualMaterial);
    }

    public void validateLockedPricing(Long planId, BigDecimal amount) {
        validatePricingComplete(BeanUtils.toBean(itemMapper.selectListByPlanApprovalIdForUpdate(planId),
                ProjectPlanPurchaseItemVO.class), amount);
    }

    public static BigDecimal lineAmount(BigDecimal qty, BigDecimal unitPrice) {
        return qty.multiply(unitPrice);
    }

    public void validateForApplication(List<ProjectPlanPurchaseItemVO> items, boolean manualMaterial) {
        if (items == null || items.isEmpty()) throw exception0(BAD_REQUEST.getCode(), "采购计划至少填写一条物料明细");
        if (items.size() > 500) throw exception0(BAD_REQUEST.getCode(), "采购明细不能超过 500 条");

        for (int index = 0; index < items.size(); index++) {
            ProjectPlanPurchaseItemVO item = items.get(index);
            String node = "采购申请第" + (index + 1) + "行";
            if (item == null) throw pricingInvalid(node, "采购明细不能为空");
            validateOwnership(item.getOwnerType(), item.getProjectId());
            if ("PROJECT".equals(item.getOwnerType()) && projectMapper.selectByIdForApplication(item.getProjectId()) == null)
                throw ownershipInvalid("项目采购必须关联有效项目");
            validateQuantity(item.getQty(), node);
            if (item.getUnitPrice() != null) throw applicationInvalid("申请阶段不能填写单价");
            if (manualMaterial) {
                if (item.getMaterialId() != null) throw pricingInvalid(node, "手填物料不能指定物料档案");
                item.setMaterialName(normalizeMaterialField(item.getMaterialName(), "物料名称", 200, node));
                item.setSpecModel(normalizeMaterialField(item.getSpecModel(), "规格型号", 200, node));
                item.setUnit(normalizeMaterialField(item.getUnit(), "单位", 32, node));
                continue;
            }
            if (item.getMaterialId() == null) throw pricingInvalid(node, "请选择采购物料");
            ProjectMaterialDO material = materialMapper.selectById(item.getMaterialId());
            if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) {
                throw exception0(BAD_REQUEST.getCode(), "采购物料不存在或已停用，请选择已启用的物料档案");
            }
            item.setMaterialName(material.getMaterialName());
            item.setSpecModel(material.getSpecModel());
            item.setUnit(material.getUnit());
        }
    }

    public static String normalizeMaterialField(String value, String field, int maxLength, String node) {
        String normalized = StrUtil.trim(value);
        if (StrUtil.isBlank(normalized)) throw pricingInvalid(node, field + "不能为空");
        if (normalized.length() > maxLength) throw pricingInvalid(node, field + "不能超过" + maxLength + "个字符");
        return normalized;
    }

    public static void validateManualMaterial(String materialName, String specModel, String unit, String node) {
        normalizeMaterialField(materialName, "物料名称", 200, node);
        normalizeMaterialField(specModel, "规格型号", 200, node);
        normalizeMaterialField(unit, "单位", 32, node);
    }

    public static void validatePricingComplete(List<ProjectPlanPurchaseItemVO> items, BigDecimal amount) {
        if (items == null || items.isEmpty()) throw pricingInvalid("采购审批", "尚未完成采购定价，明细不能为空");
        BigDecimal total = BigDecimal.ZERO;
        for (int index = 0; index < items.size(); index++) {
            ProjectPlanPurchaseItemVO item = items.get(index);
            String node = "采购审批第" + (index + 1) + "行";
            if (item == null) throw pricingInvalid(node, "采购明细不能为空");
            if (Boolean.TRUE.equals(item.getManualMaterial())) {
                validateManualMaterial(item.getMaterialName(), item.getSpecModel(), item.getUnit(), node);
            }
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
