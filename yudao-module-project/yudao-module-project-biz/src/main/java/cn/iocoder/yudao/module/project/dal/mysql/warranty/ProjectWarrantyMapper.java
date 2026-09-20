package cn.iocoder.yudao.module.project.dal.mysql.warranty;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProjectWarrantyMapper extends BaseMapperX<ProjectWarrantyDO> {

    default PageResult<ProjectWarrantyDO> selectPage(ProjectWarrantyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectWarrantyDO>()
                .eqIfPresent(ProjectWarrantyDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectWarrantyDO::getSignoffId, reqVO.getSignoffId())
                .eqIfPresent(ProjectWarrantyDO::getWarrantyStatus, reqVO.getWarrantyStatus())
                .eqIfPresent(ProjectWarrantyDO::getAfterSaleStatus, reqVO.getAfterSaleStatus())
                .orderByDesc(ProjectWarrantyDO::getId));
    }

    default ProjectWarrantyDO selectBySignoffIdForUpdate(Long signoffId) {
        return selectOneForUpdate(new LambdaQueryWrapperX<ProjectWarrantyDO>()
                .eq(ProjectWarrantyDO::getSignoffId, signoffId));
    }

    default ProjectWarrantyDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectWarrantyDO::getId, id);
    }
}
