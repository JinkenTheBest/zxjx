package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/**
 * Project product inbound mapper.
 */
@Mapper
public interface ProjectProductInboundMapper extends BaseMapperX<ProjectProductInboundDO> {

    default PageResult<ProjectProductInboundDO> selectPage(ProjectProductInboundPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectProductInboundDO>()
                .likeIfPresent(ProjectProductInboundDO::getInboundNo, reqVO.getInboundNo())
                .eqIfPresent(ProjectProductInboundDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(ProjectProductInboundDO::getDeliveryUnit, reqVO.getDeliveryUnit())
                .eqIfPresent(ProjectProductInboundDO::getStatus, reqVO.getStatus())
                .apply(reqVO.getWarehouseId() != null, "EXISTS (SELECT 1 FROM project_product_inbound_item wi"
                        + " WHERE wi.inbound_id = project_product_inbound.id"
                        + " AND wi.tenant_id = project_product_inbound.tenant_id"
                        + " AND wi.deleted = 0 AND wi.warehouse_id = {0})",
                        reqVO.getWarehouseId() == null ? null : Long.valueOf(reqVO.getWarehouseId()))
                .orderByDesc(ProjectProductInboundDO::getId));
    }

    default ProjectProductInboundDO selectByInboundNo(String inboundNo) {
        return selectOne(ProjectProductInboundDO::getInboundNo, inboundNo);
    }

    default ProjectProductInboundDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectProductInboundDO::getId, id);
    }

    default BigDecimal sumConfirmedQtyByProjectIdForUpdate(Long projectId) {
        QueryWrapper<ProjectProductInboundDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(total_qty), 0)")
                .eq("project_id", projectId)
                .eq("status", ProjectInboundStatusEnum.CONFIRMED.getStatus())
                .last("FOR UPDATE");
        return toBigDecimal(selectObjs(query));
    }

    default boolean existsByProjectId(Long projectId) {
        return selectCount(new LambdaQueryWrapperX<ProjectProductInboundDO>()
                .eq(ProjectProductInboundDO::getProjectId, projectId)) > 0;
    }

    default List<ProjectProductInboundDO> selectListByProjectIdAndStatus(Long projectId, Collection<String> statuses) {
        return selectList(new LambdaQueryWrapperX<ProjectProductInboundDO>()
                .eq(ProjectProductInboundDO::getProjectId, projectId)
                .inIfPresent(ProjectProductInboundDO::getStatus, statuses));
    }

    default List<ProjectProductInboundDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectProductInboundDO>()
                .eq(ProjectProductInboundDO::getProjectId, projectId)
                .orderByAsc(ProjectProductInboundDO::getInboundDate)
                .orderByAsc(ProjectProductInboundDO::getId)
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
