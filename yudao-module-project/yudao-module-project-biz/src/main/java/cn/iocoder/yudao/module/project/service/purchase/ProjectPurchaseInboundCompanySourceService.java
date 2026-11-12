package cn.iocoder.yudao.module.project.service.purchase;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourcePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.ProjectPurchaseInboundCompanySourceRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundCompanySourceMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;

/** 经入库菜单授权的公司来源读取，仅排除父采购申请人范围；不向项目来源传播排除上下文。 */
@Service
@Slf4j
public class ProjectPurchaseInboundCompanySourceService {
    @Resource private ProjectPurchaseInboundCompanySourceMapper mapper;

    /** 仅在原公司入库单已授权后读取父计划；历史及冲销不要求采购当前仍为批准状态。 */
    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    public ProjectPlanApprovalDO getOriginalPlan(Long id) {
        ProjectPlanApprovalDO plan = id == null ? null : mapper.selectOriginal(id, TenantContextHolder.getRequiredTenantId());
        if (plan == null) throw invalid("原公司采购计划不存在或来源归属无效");
        return plan;
    }

    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectPlanApprovalDO lockOriginalPlan(Long id) {
        ProjectPlanApprovalDO plan = id == null ? null : mapper.selectOriginalForUpdate(id, TenantContextHolder.getRequiredTenantId());
        if (plan == null) throw invalid("原公司采购计划不存在或来源归属无效");
        return plan;
    }

    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectPlanApprovalDO lockApprovedPlan(Long id) {
        ProjectPlanApprovalDO plan = id == null ? null : mapper.selectApprovedForUpdate(id, TenantContextHolder.getRequiredTenantId());
        if (plan == null) throw invalid("请选择含合法公司明细的已批准采购计划");
        return plan;
    }

    @DataPermission(excludeRules = DeptDataPermissionRule.class)
    public PageResult<ProjectPurchaseInboundCompanySourceRespVO> page(ProjectPurchaseInboundCompanySourcePageReqVO req) {
        if (req.getPageNo() == null || req.getPageNo() < 1 || req.getPageSize() == null
                || req.getPageSize() < 1 || req.getPageSize() > 200)
            throw invalid("请使用1至200条的有效分页参数");
        IPage<ProjectPurchaseInboundCompanySourceRespVO> result = mapper.selectPage(
                MyBatisUtils.buildPage(req), req, TenantContextHolder.getRequiredTenantId());
        return new PageResult<>(result.getRecords(), result.getTotal());
    }

    private RuntimeException invalid(String reason) {
        log.warn("公司采购入库来源查询失败：{}", reason);
        return exception0(BAD_REQUEST.getCode(), "公司采购入库来源查询失败：" + reason);
    }
}
