package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssuePageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;

import java.util.List;

public interface ProjectOutsourcingIssueService {

    Long createIssue(ProjectOutsourcingIssueCreateDTO request, Long operatorUserId);

    void updateIssue(ProjectOutsourcingIssueUpdateDTO request, Long operatorUserId);

    void deleteIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    void confirmIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    void reverseIssue(Long issueId, ProjectOutsourcingActionDTO action, Long operatorUserId);

    ProjectOutsourcingIssueDO getIssue(Long id);

    ProjectOutsourcingIssueDetailDTO getIssueDetail(Long id);

    List<String> getFractionalOrderItemIds(Long orderId);

    List<ProjectOutsourcingIssueItemDO> getIssueItems(Long issueId);

    PageResult<ProjectOutsourcingIssueDO> getIssuePage(ProjectOutsourcingIssuePageDTO request);

}
