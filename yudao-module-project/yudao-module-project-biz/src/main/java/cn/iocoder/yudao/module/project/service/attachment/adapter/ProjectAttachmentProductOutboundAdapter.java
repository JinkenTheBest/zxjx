package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentProductOutboundAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_product_outbound";

    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectProductOutboundDO productOutbound = projectProductOutboundMapper.selectById(bizId);
        return productOutbound != null ? productOutbound.getProjectId() : null;
    }

}
