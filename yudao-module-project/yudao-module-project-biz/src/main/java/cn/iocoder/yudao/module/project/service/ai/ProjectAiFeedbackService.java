package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackSubmitReqVO;

import java.util.List;

public interface ProjectAiFeedbackService {

    Long submitFeedback(Long loginUserId, ProjectAiFeedbackSubmitReqVO reqVO);

    List<ProjectAiFeedbackRespVO> getFeedbackList(Long resultId);

}
