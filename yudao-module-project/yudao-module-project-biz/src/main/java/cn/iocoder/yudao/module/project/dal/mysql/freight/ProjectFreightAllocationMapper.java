package cn.iocoder.yudao.module.project.dal.mysql.freight;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.freight.ProjectFreightAllocationDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.List;
@Mapper
public interface ProjectFreightAllocationMapper extends BaseMapperX<ProjectFreightAllocationDO> {
    default List<ProjectFreightAllocationDO> selectByFreights(Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<ProjectFreightAllocationDO>()
                .in(ProjectFreightAllocationDO::getFreightId, ids).orderByAsc(ProjectFreightAllocationDO::getId));
    }
}
