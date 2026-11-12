package cn.iocoder.yudao.module.project.dal.mysql.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectCustomerMapper extends BaseMapperX<ProjectCustomerDO> {
    default ProjectCustomerDO selectByCustomerName(String customerName) {
        return selectOne(ProjectCustomerDO::getCustomerName, customerName);
    }

    default PageResult<ProjectCustomerDO> selectPage(ProjectCustomerPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectCustomerDO>()
                .likeIfPresent(ProjectCustomerDO::getCustomerName, reqVO.getCustomerName())
                .orderByDesc(ProjectCustomerDO::getId));
    }

    default List<ProjectCustomerDO> selectSimpleList() {
        return selectList(new LambdaQueryWrapperX<ProjectCustomerDO>()
                .select(ProjectCustomerDO::getId, ProjectCustomerDO::getCustomerName)
                .orderByDesc(ProjectCustomerDO::getId));
    }
}
