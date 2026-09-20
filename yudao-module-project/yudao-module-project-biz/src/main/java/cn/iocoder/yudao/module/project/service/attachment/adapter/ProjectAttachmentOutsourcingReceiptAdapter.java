package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentOutsourcingReceiptAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_receipt";

    @Resource
    private ProjectOutsourcingReceiptService outsourcingReceiptService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectOutsourcingReceiptDO receipt = outsourcingReceiptService.getReceipt(bizId);
        return receipt != null ? receipt.getProjectId() : null;
    }

}
