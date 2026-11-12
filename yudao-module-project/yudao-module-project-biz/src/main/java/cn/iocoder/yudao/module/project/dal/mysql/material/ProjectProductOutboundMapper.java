package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * Project product outbound mapper.
 */
@Mapper
public interface ProjectProductOutboundMapper extends BaseMapperX<ProjectProductOutboundDO> {

    default PageResult<ProjectProductOutboundDO> selectPage(ProjectProductOutboundPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectProductOutboundDO>()
                .likeIfPresent(ProjectProductOutboundDO::getOutboundNo, reqVO.getOutboundNo())
                .eqIfPresent(ProjectProductOutboundDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(ProjectProductOutboundDO::getCustomerName, reqVO.getCustomerName())
                .eqIfPresent(ProjectProductOutboundDO::getStatus, reqVO.getStatus())
                .apply(reqVO.getWarehouseId() != null, "EXISTS (SELECT 1 FROM project_product_outbound_item wi"
                        + " WHERE wi.outbound_id = project_product_outbound.id"
                        + " AND wi.tenant_id = project_product_outbound.tenant_id"
                        + " AND wi.deleted = 0 AND wi.warehouse_id = {0})",
                        reqVO.getWarehouseId() == null ? null : Long.valueOf(reqVO.getWarehouseId()))
                .orderByDesc(ProjectProductOutboundDO::getId));
    }

    default ProjectProductOutboundDO selectByOutboundNo(String outboundNo) {
        return selectOne(ProjectProductOutboundDO::getOutboundNo, outboundNo);
    }

    default ProjectProductOutboundDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectProductOutboundDO::getId, id);
    }

    default BigDecimal sumConfirmedQtyByProjectIdForUpdate(Long projectId) {
        QueryWrapper<ProjectProductOutboundDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(total_qty), 0)")
                .eq("project_id", projectId)
                .in("status", Arrays.asList(ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                        ProjectOutboundStatusEnum.SIGNED.getStatus()))
                .last("FOR UPDATE");
        return toBigDecimal(selectObjs(query));
    }

    default List<ProjectProductOutboundDO> selectListByProjectIdAndStatus(Long projectId,
            Collection<String> statuses) {
        return selectList(new LambdaQueryWrapperX<ProjectProductOutboundDO>()
                .eq(ProjectProductOutboundDO::getProjectId, projectId)
                .inIfPresent(ProjectProductOutboundDO::getStatus, statuses));
    }

    default List<ProjectProductOutboundDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProductOutboundDO>()
                .eq(ProjectProductOutboundDO::getProjectId, projectId)
                .orderByAsc(ProjectProductOutboundDO::getOutboundDate)
                .orderByAsc(ProjectProductOutboundDO::getId)
                .last("LIMIT 10001"));
    }

    static BigDecimal toBigDecimal(List<Object> aggregateValues) {
        if (aggregateValues == null || aggregateValues.isEmpty() || aggregateValues.get(0) == null) {
            return BigDecimal.ZERO;
        }
        Object value = aggregateValues.get(0);
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
    }

}
