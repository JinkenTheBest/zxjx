package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentMaterialRequisitionAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_material_requisition";

    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectMaterialRequisitionDO materialRequisition = projectMaterialRequisitionMapper.selectById(bizId);
        return materialRequisition != null ? materialRequisition.getProjectId() : null;
    }

}
