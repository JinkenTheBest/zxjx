package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;

import java.util.List;

/**
 * Project process handover service.
 */
public interface ProjectProcessHandoverService {

    ProjectProcessHandoverReviewDO getManagementReview(Long id);

    PageResult<ProjectProcessHandoverReviewDO> getManagementPage(ProjectProcessHandoverPageReqVO reqVO);

    Long submit(Long previousTaskId, Long submitterUserId, List<String> attachmentUrls, String remark);

    void approve(Long reviewId, Long reviewerUserId, String remark);

    void reject(Long reviewId, Long reviewerUserId, String reason);

    void validatePreviousTaskApproved(Long previousTaskId, Long nextTaskId);

    ProjectProcessHandoverReviewDO getHandoverReview(Long id, Long loginUserId);

    PageResult<ProjectProcessHandoverReviewDO> getHandoverReviewPage(Long loginUserId,
            ProjectProcessHandoverPageReqVO pageReqVO);

}
