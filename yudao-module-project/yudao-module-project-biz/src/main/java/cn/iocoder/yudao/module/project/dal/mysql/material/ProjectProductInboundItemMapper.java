package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Project product inbound item mapper.
 */
@Mapper
public interface ProjectProductInboundItemMapper extends BaseMapperX<ProjectProductInboundItemDO> {

    default List<ProjectProductInboundItemDO> selectListByInboundId(Long inboundId) {
        return selectList(new LambdaQueryWrapperX<ProjectProductInboundItemDO>()
                .eq(ProjectProductInboundItemDO::getInboundId, inboundId)
                .orderByDesc(ProjectProductInboundItemDO::getId));
    }

    default List<ProjectProductInboundItemDO> selectListByInboundIds(Collection<Long> inboundIds) {
        if (inboundIds == null || inboundIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectProductInboundItemDO>()
                .in(ProjectProductInboundItemDO::getInboundId, inboundIds)
                .orderByAsc(ProjectProductInboundItemDO::getInboundId)
                .orderByAsc(ProjectProductInboundItemDO::getId)
                .last("LIMIT 10001"));
    }

    default int deleteByInboundId(Long inboundId) {
        return delete(ProjectProductInboundItemDO::getInboundId, inboundId);
    }

    default BigDecimal sumConfirmedQtyByAcceptanceRecordIdForUpdate(Long acceptanceRecordId) {
        QueryWrapper<ProjectProductInboundItemDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(qty), 0)")
                .eq("acceptance_record_id", acceptanceRecordId)
                .inSql("inbound_id", "SELECT id FROM project_product_inbound WHERE status = '"
                        + ProjectInboundStatusEnum.CONFIRMED.getStatus() + "' FOR UPDATE")
                .last("FOR UPDATE");
        return toBigDecimal(selectObjs(query));
    }

    default BigDecimal sumConfirmedQtyByAcceptanceRecordId(Long acceptanceRecordId) {
        QueryWrapper<ProjectProductInboundItemDO> query = new QueryWrapper<>();
        query.select("COALESCE(SUM(qty), 0)")
                .eq("acceptance_record_id", acceptanceRecordId)
                .inSql("inbound_id", "SELECT id FROM project_product_inbound WHERE status = '"
                        + ProjectInboundStatusEnum.CONFIRMED.getStatus() + "'");
        return toBigDecimal(selectObjs(query));
    }

    static BigDecimal toBigDecimal(List<Object> aggregateValues) {
        if (aggregateValues == null || aggregateValues.isEmpty() || aggregateValues.get(0) == null) {
            return BigDecimal.ZERO;
        }
        Object value = aggregateValues.get(0);
        return value instanceof BigDecimal ? (BigDecimal) value : new BigDecimal(value.toString());
    }

}
