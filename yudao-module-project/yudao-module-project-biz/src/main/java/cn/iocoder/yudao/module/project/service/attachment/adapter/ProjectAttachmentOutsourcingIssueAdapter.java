package cn.iocoder.yudao.module.project.service.attachment.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

@Component
public class ProjectAttachmentOutsourcingIssueAdapter implements ProjectAttachmentObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_issue";

    @Resource
    private ProjectOutsourcingIssueService outsourcingIssueService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Long findProjectId(Long bizId) {
        ProjectOutsourcingIssueDO issue = outsourcingIssueService.getIssue(bizId);
        return issue != null ? issue.getProjectId() : null;
    }

}
