package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentOutsourcingReconciliationAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_reconciliation";

    @Resource
    private ProjectOutsourcingReconciliationService outsourcingReconciliationService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectOutsourcingReconciliationDO reconciliation =
                outsourcingReconciliationService.getReconciliation(bizId);
        return reconciliation != null ? reconciliation.getProjectId() : null;
    }

}
