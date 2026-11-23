package cn.iocoder.yudao.module.project.dal.mysql.companycost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Mapper
public interface ProjectCompanyCostMapper extends BaseMapperX<ProjectCompanyCostDO> {
    /** 仅首次批准的可见冲突检查，不用于重放或证明跨事务幂等。 */
    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_company_cost WHERE tenant_id=#{tenantId} AND source_type='MATERIAL_REQUISITION' AND source_id=#{sourceId}")
    List<ProjectCompanyCostDO> readMaterialRequisition(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("sourceId") Long sourceId);

    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_company_cost WHERE tenant_id=#{tenantId} AND id=#{id} FOR UPDATE")
    ProjectCompanyCostDO lockMaterialRequisitionById(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("id") Long id);

    /** source索引不是唯一键；调用方必须持真实源领料单锁，并在同一事务中使用。 */
    @com.baomidou.mybatisplus.annotation.InterceptorIgnore(dataPermission = "true")
    @org.apache.ibatis.annotations.Select("SELECT * FROM project_company_cost WHERE tenant_id=#{tenantId} AND source_type='MATERIAL_REQUISITION' AND source_id=#{sourceId} FOR UPDATE")
    List<ProjectCompanyCostDO> selectMaterialRequisitionCurrent(@org.apache.ibatis.annotations.Param("tenantId") Long tenantId,
            @org.apache.ibatis.annotations.Param("sourceId") Long sourceId);
    default List<ProjectCompanyCostDO> selectMonthlyExpenseForUpdate(Long tenantId, Long groupId) {
        return selectList(new LambdaQueryWrapperX<ProjectCompanyCostDO>()
                .eq(ProjectCompanyCostDO::getTenantId, tenantId)
                .eq(ProjectCompanyCostDO::getSourceType, "MONTHLY_EXPENSE")
                .eq(ProjectCompanyCostDO::getSourceId, groupId)
                .last("FOR UPDATE"));
    }
    default int updateMonthlyExpenseAmount(Long tenantId, Long groupId, Long id, BigDecimal amount) {
        ProjectCompanyCostDO change = new ProjectCompanyCostDO();
        change.setAmount(amount);
        return update(change, new LambdaQueryWrapperX<ProjectCompanyCostDO>()
                .eq(ProjectCompanyCostDO::getTenantId, tenantId)
                .eq(ProjectCompanyCostDO::getSourceType, "MONTHLY_EXPENSE")
                .eq(ProjectCompanyCostDO::getSourceId, groupId).eq(ProjectCompanyCostDO::getId, id));
    }
    default ProjectCompanyCostDO selectRequestCurrent(Long userId, String requestId) {
        // 插入唯一键冲突后使用当前读，保留共享锁，避免多次重试升级排他锁造成死锁。
        return selectOne(new LambdaQueryWrapperX<ProjectCompanyCostDO>()
                .eq(ProjectCompanyCostDO::getOperatorUserId, userId)
                .eq(ProjectCompanyCostDO::getRequestId, requestId).last("FOR SHARE"));
    }
    default QueryWrapper<ProjectCompanyCostDO> filtered(ProjectCompanyCostPageReqVO req) {
        return new QueryWrapper<ProjectCompanyCostDO>()
                .ge(req.getStartDate() != null, "occur_date", req.getStartDate())
                .le(req.getEndDate() != null, "occur_date", req.getEndDate())
                .eq(req.getCostType() != null && !req.getCostType().isEmpty(), "cost_type", req.getCostType())
                .eq(req.getSourceType() != null && !req.getSourceType().isEmpty(), "source_type", req.getSourceType());
    }
    default PageResult<ProjectCompanyCostDO> selectCostPage(ProjectCompanyCostPageReqVO req) {
        return selectPage(req, filtered(req).orderByDesc("occur_date", "id"));
    }
    default Map<String, Object> selectSummary(ProjectCompanyCostPageReqVO req) {
        return selectMaps(filtered(req).select("COALESCE(SUM(COALESCE(net_amount, amount)),0) AS totalAmount",
                "COUNT(*) AS totalCount")).get(0);
    }
    default List<Map<String, Object>> selectSummaryByType(ProjectCompanyCostPageReqVO req) {
        return selectMaps(filtered(req).select("cost_type AS costType", "SUM(COALESCE(net_amount, amount)) AS totalAmount",
                        "COUNT(*) AS totalCount")
                .groupBy("cost_type").orderByDesc("totalAmount").orderByAsc("cost_type"));
    }
}
