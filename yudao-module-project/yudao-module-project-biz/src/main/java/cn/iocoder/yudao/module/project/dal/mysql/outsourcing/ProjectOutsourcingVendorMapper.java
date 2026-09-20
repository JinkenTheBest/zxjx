package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorPageDTO;
import org.apache.ibatis.annotations.Mapper;

/**
 * Project outsourcing vendor mapper.
 */
@Mapper
public interface ProjectOutsourcingVendorMapper extends BaseMapperX<ProjectOutsourcingVendorDO> {

    default PageResult<ProjectOutsourcingVendorDO> selectPage(ProjectOutsourcingVendorPageDTO request) {
        return selectPage(request, new LambdaQueryWrapperX<ProjectOutsourcingVendorDO>()
                .likeIfPresent(ProjectOutsourcingVendorDO::getVendorCode, request.getVendorCode())
                .likeIfPresent(ProjectOutsourcingVendorDO::getVendorName, request.getName())
                .eqIfPresent(ProjectOutsourcingVendorDO::getStatus, request.getStatus())
                .orderByDesc(ProjectOutsourcingVendorDO::getId));
    }

    default ProjectOutsourcingVendorDO selectByVendorCode(String vendorCode) {
        return selectOne(ProjectOutsourcingVendorDO::getVendorCode, vendorCode);
    }

    default ProjectOutsourcingVendorDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectOutsourcingVendorDO::getId, id);
    }

}
