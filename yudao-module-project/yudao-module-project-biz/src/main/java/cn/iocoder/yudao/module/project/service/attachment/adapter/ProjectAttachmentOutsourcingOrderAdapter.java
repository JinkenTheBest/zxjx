package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentOutsourcingOrderAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_order";

    @Resource
    private ProjectOutsourcingOrderService outsourcingOrderService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectOutsourcingOrderDO order = outsourcingOrderService.getOrder(bizId);
        return order != null ? order.getProjectId() : null;
    }

}
