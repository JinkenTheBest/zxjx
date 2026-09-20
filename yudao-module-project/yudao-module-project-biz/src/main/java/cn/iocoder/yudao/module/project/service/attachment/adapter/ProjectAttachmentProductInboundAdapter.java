package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentProductInboundAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_product_inbound";

    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectProductInboundDO productInbound = projectProductInboundMapper.selectById(bizId);
        return productInbound != null ? productInbound.getProjectId() : null;
    }

}
