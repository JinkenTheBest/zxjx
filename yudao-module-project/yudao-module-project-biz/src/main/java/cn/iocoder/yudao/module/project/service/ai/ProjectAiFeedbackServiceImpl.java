package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackRespVO;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiFeedbackSubmitReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiAnalysisResultDO;
import cn.iocoder.yudao.module.project.dal.dataobject.ai.ProjectAiFeedbackDO;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiAnalysisResultMapper;
import cn.iocoder.yudao.module.project.dal.mysql.ai.ProjectAiFeedbackMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAiFeedbackTypeEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.List;
import java.util.Locale;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_FEEDBACK_TYPE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.AI_RESULT_NOT_EXISTS;

@Service
@Validated
public class ProjectAiFeedbackServiceImpl implements ProjectAiFeedbackService {

    @Resource
    private ProjectAiAnalysisResultMapper projectAiAnalysisResultMapper;
    @Resource
    private ProjectAiFeedbackMapper projectAiFeedbackMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitFeedback(Long loginUserId, ProjectAiFeedbackSubmitReqVO reqVO) {
        String feedbackType = normalizeFeedbackType(reqVO.getFeedbackType());
        validateFeedbackType(feedbackType);
        ProjectAiAnalysisResultDO result = validateResultExists(reqVO.getResultId());

        ProjectAiFeedbackDO feedback = ProjectAiFeedbackDO.builder()
                .resultId(result.getId())
                .taskId(result.getTaskId())
                .bizType(result.getBizType())
                .bizId(result.getBizId())
                .feedbackType(feedbackType)
                .feedbackContent(reqVO.getFeedbackContent())
                .feedbackUserId(loginUserId)
                .build();
        projectAiFeedbackMapper.insert(feedback);
        return feedback.getId();
    }

    @Override
    public List<ProjectAiFeedbackRespVO> getFeedbackList(Long resultId) {
        validateResultExists(resultId);
        return BeanUtils.toBean(projectAiFeedbackMapper.selectListByResultId(resultId),
                ProjectAiFeedbackRespVO.class);
    }

    private ProjectAiAnalysisResultDO validateResultExists(Long resultId) {
        ProjectAiAnalysisResultDO result = projectAiAnalysisResultMapper.selectById(resultId);
        if (result == null) {
            throw exception(AI_RESULT_NOT_EXISTS);
        }
        return result;
    }

    private void validateFeedbackType(String feedbackType) {
        if (!ProjectAiFeedbackTypeEnum.isValid(feedbackType)) {
            throw exception(AI_FEEDBACK_TYPE_INVALID);
        }
    }

    private String normalizeFeedbackType(String feedbackType) {
        return feedbackType == null ? "" : feedbackType.trim().toLowerCase(Locale.ROOT);
    }

}
