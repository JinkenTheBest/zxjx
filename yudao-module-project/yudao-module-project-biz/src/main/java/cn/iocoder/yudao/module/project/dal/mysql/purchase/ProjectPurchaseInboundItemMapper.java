package cn.iocoder.yudao.module.project.dal.mysql.purchase;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.*;
@Mapper
public interface ProjectPurchaseInboundItemMapper extends BaseMapperX<ProjectPurchaseInboundItemDO> {
    default List<ProjectPurchaseInboundItemDO> selectByInboundId(Long id) {
        return selectList(new LambdaQueryWrapperX<ProjectPurchaseInboundItemDO>()
                .eq(ProjectPurchaseInboundItemDO::getInboundId, id)
                .orderByAsc(ProjectPurchaseInboundItemDO::getId));
    }
    default List<ProjectPurchaseInboundItemDO> selectByInboundIds(Collection<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyList();
        return selectList(new LambdaQueryWrapperX<ProjectPurchaseInboundItemDO>()
                .in(ProjectPurchaseInboundItemDO::getInboundId, ids));
    }
    default int deleteByInboundId(Long id) {
        return delete(ProjectPurchaseInboundItemDO::getInboundId, id);
    }
}
