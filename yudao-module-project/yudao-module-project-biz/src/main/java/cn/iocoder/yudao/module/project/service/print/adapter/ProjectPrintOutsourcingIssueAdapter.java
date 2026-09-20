package cn.iocoder.yudao.module.project.service.print.adapter;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Print field adapter for project outsourcing issues.
 */
@Component
public class ProjectPrintOutsourcingIssueAdapter implements ProjectPrintObjectAdapter {

    private static final String OBJECT_CODE = "project_outsourcing_issue";
    private static final String FIELD_ID = "id";
    private static final String FIELD_ISSUE_NO = "issueNo";
    private static final String FIELD_ORDER_ID = "orderId";
    private static final String FIELD_PROJECT_ID = "projectId";
    private static final String FIELD_STATUS = "status";
    private static final String FIELD_CONFIRMED_BY = "confirmedBy";
    private static final String FIELD_CONFIRMED_AT = "confirmedAt";
    private static final String FIELD_REVERSED_BY = "reversedBy";
    private static final String FIELD_REVERSED_AT = "reversedAt";
    private static final String FIELD_REVERSE_REASON = "reverseReason";
    private static final String FIELD_REMARK = "remark";
    private static final Set<String> FIXED_FIELD_CODES = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            FIELD_ID, FIELD_ISSUE_NO, FIELD_ORDER_ID, FIELD_PROJECT_ID, FIELD_STATUS, FIELD_CONFIRMED_BY,
            FIELD_CONFIRMED_AT, FIELD_REVERSED_BY, FIELD_REVERSED_AT, FIELD_REVERSE_REASON, FIELD_REMARK)));

    @Resource
    private ProjectOutsourcingIssueService outsourcingIssueService;

    @Override
    public String getObjectCode() {
        return OBJECT_CODE;
    }

    @Override
    public Set<String> getFixedFieldCodes() {
        return FIXED_FIELD_CODES;
    }

    @Override
    public ProjectPrintFieldData loadFieldData(Long bizId) {
        ProjectOutsourcingIssueDO issue = outsourcingIssueService.getIssue(bizId);
        if (issue == null) {
            return null;
        }
        Map<String, Object> fixedFields = new LinkedHashMap<>();
        fixedFields.put(FIELD_ID, issue.getId());
        fixedFields.put(FIELD_ISSUE_NO, issue.getIssueNo());
        fixedFields.put(FIELD_ORDER_ID, issue.getOrderId());
        fixedFields.put(FIELD_PROJECT_ID, issue.getProjectId());
        fixedFields.put(FIELD_STATUS, issue.getStatus());
        fixedFields.put(FIELD_CONFIRMED_BY, issue.getConfirmedBy());
        fixedFields.put(FIELD_CONFIRMED_AT, issue.getConfirmedAt());
        fixedFields.put(FIELD_REVERSED_BY, issue.getReversedBy());
        fixedFields.put(FIELD_REVERSED_AT, issue.getReversedAt());
        fixedFields.put(FIELD_REVERSE_REASON, issue.getReverseReason());
        fixedFields.put(FIELD_REMARK, issue.getRemark());
        return new ProjectPrintFieldData(fixedFields, null);
    }

}
