package cn.iocoder.yudao.module.project.dal.mysql.warehouse;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectWarehousePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.warehouse.ProjectWarehouseDO;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface ProjectWarehouseMapper extends BaseMapperX<ProjectWarehouseDO> {
    default ProjectWarehouseDO selectByIdForShare(Long id, Long tenantId) {
        return selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getId, id).eq(ProjectWarehouseDO::getTenantId, tenantId).last("FOR SHARE"));
    }

    default ProjectWarehouseDO selectByCodeForShare(String code, Long tenantId) {
        return selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getCode, code).eq(ProjectWarehouseDO::getTenantId, tenantId).last("FOR SHARE"));
    }

    default ProjectWarehouseDO selectByIdForUpdate(Long id, Long tenantId) {
        return selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getId, id).eq(ProjectWarehouseDO::getTenantId, tenantId).last("FOR UPDATE"));
    }

    default int updateStatus(Long id, Integer status, Long tenantId) {
        return update(ProjectWarehouseDO.builder().status(status).build(), new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getId, id).eq(ProjectWarehouseDO::getTenantId, tenantId));
    }

    default ProjectWarehouseDO selectByCode(String code, Long tenantId) {
        return selectOne(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getCode, code).eq(ProjectWarehouseDO::getTenantId, tenantId));
    }

    default PageResult<ProjectWarehouseDO> selectPage(ProjectWarehousePageReqVO reqVO, Long tenantId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getTenantId, tenantId)
                .likeIfPresent(ProjectWarehouseDO::getName, reqVO.getName())
                .eqIfPresent(ProjectWarehouseDO::getStatus, reqVO.getStatus())
                .orderByDesc(ProjectWarehouseDO::getId));
    }

    default List<ProjectWarehouseDO> selectAvailableList(Long tenantId) {
        return selectList(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getTenantId, tenantId)
                .eq(ProjectWarehouseDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByDesc(ProjectWarehouseDO::getId));
    }

    default List<ProjectWarehouseDO> selectNavigationList(Long tenantId) {
        return selectList(new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .select(ProjectWarehouseDO::getId, ProjectWarehouseDO::getCode,
                        ProjectWarehouseDO::getName, ProjectWarehouseDO::getStatus)
                .eq(ProjectWarehouseDO::getTenantId, tenantId)
                .orderByDesc(ProjectWarehouseDO::getId));
    }

    default int updateSettings(Long id, String name, Boolean initialPriceRequired, Long tenantId) {
        return update(ProjectWarehouseDO.builder().name(name).initialPriceRequired(initialPriceRequired).build(), new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getId, id).eq(ProjectWarehouseDO::getTenantId, tenantId));
    }

    default int updateName(Long id, String name, Long tenantId) {
        return update(ProjectWarehouseDO.builder().name(name).build(), new LambdaQueryWrapperX<ProjectWarehouseDO>()
                .eq(ProjectWarehouseDO::getId, id).eq(ProjectWarehouseDO::getTenantId, tenantId));
    }
}
