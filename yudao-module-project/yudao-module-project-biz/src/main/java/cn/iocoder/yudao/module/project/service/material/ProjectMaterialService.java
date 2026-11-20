package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;

import javax.validation.Valid;
import java.math.BigDecimal;

public interface ProjectMaterialService {

    Long createMaterial(@Valid ProjectMaterialSaveReqVO createReqVO);

    void updateMaterial(@Valid ProjectMaterialSaveReqVO updateReqVO);

    void updateSafeStock(Long id, BigDecimal safeStock);

    void deleteMaterial(Long id, Long operatorUserId, String reason);

    ProjectMaterialDO getMaterial(Long id);

    ProjectMaterialDO validateMaterial(Long id);

    PageResult<ProjectMaterialDO> getMaterialPage(ProjectMaterialPageReqVO pageReqVO);

}
