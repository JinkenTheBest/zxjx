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
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** Purchase details share the owning plan transaction and row lock. */
@Service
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
        return projectNames.fill(BeanUtils.toBean(itemMapper.selectListByPlanApprovalId(planId), ProjectPlanPurchaseItemVO.class));
    }

    public void replaceItems(Long planId, String planType, List<ProjectPlanPurchaseItemVO> items) {
        List<ProjectPlanPurchaseItemVO> accepted = isPurchase(planType) ? items : Collections.emptyList();
        if (isPurchase(planType)) validateAndCalculate(accepted);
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

    public BigDecimal validateForSubmit(Long planId, String planType) {
        return isPurchase(planType) ? validateAndCalculate(getItems(planId)) : null;
    }

    public static BigDecimal lineAmount(BigDecimal qty, BigDecimal unitPrice) {
        return qty.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal validateAndCalculate(List<ProjectPlanPurchaseItemVO> items) {
        if (items == null || items.isEmpty()) throw exception0(BAD_REQUEST.getCode(), "采购计划至少填写一条物料明细");
        if (items.size() > 500) throw exception0(BAD_REQUEST.getCode(), "采购明细不能超过 500 条");
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (ProjectPlanPurchaseItemVO item : items) {
            if (item == null || item.getMaterialId() == null) throw exception0(BAD_REQUEST.getCode(), "请选择采购物料");
            if (item.getProjectId() == null || projectMapper.selectByIdForApplication(item.getProjectId()) == null) {
                throw exception0(BAD_REQUEST.getCode(), "采购物料必须关联有效项目；旧采购单缺少项目归属，请重新申请");
            }
            ProjectMaterialDO material = materialMapper.selectById(item.getMaterialId());
            if (material == null || !CommonStatusEnum.ENABLE.getStatus().equals(material.getStatus())) {
                throw exception0(BAD_REQUEST.getCode(), "采购物料不存在或已停用，请选择已启用的物料档案");
            }
            validateDecimal(item.getQty(), 4, true, "采购数量必须大于 0，最多 14 位整数和 4 位小数");
            validateDecimal(item.getUnitPrice(), 2, false, "采购单价不能为空且不能小于 0，最多 16 位整数和 2 位小数");
            totalAmount = totalAmount.add(lineAmount(item.getQty(), item.getUnitPrice()));
            if (totalAmount.compareTo(new BigDecimal("10000000000000000")) >= 0) {
                throw exception0(BAD_REQUEST.getCode(), "采购明细总金额超出可存储范围，请调整数量或单价");
            }
            item.setMaterialName(material.getMaterialName());
            item.setUnit(material.getUnit());
        }
        return totalAmount.setScale(2, RoundingMode.HALF_UP);
    }

    private void validateDecimal(BigDecimal value, int scale, boolean positive, String message) {
        if (value == null || value.signum() < 0 || (positive && value.signum() == 0)
                || value.stripTrailingZeros().scale() > scale
                || value.precision() - value.scale() > 18 - scale) {
            throw exception0(BAD_REQUEST.getCode(), message);
        }
    }
}
