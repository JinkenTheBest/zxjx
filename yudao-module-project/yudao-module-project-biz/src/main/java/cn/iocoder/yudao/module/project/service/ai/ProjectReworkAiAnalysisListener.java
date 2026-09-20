package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import javax.annotation.Resource;

@Component
public class ProjectReworkAiAnalysisListener {

    private static final Logger log = LoggerFactory.getLogger(ProjectReworkAiAnalysisListener.class);
    private static final String TRIGGER_PREFIX = "project_summary_rw_";

    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onReworkSubmitted(ProjectReworkSubmittedEvent event) {
        try {
            projectAiAnalysisService.createTask(new ProjectAiTaskCreateReqVO()
                    .setBizType(ProjectBizTypeConstants.PROJECT)
                    .setBizId(event.getProjectId())
                    .setTriggerType(TRIGGER_PREFIX + Long.toString(event.getReworkId(), Character.MAX_RADIX)));
        } catch (Exception ex) {
            log.error("Project rework AI task queue failed, projectId={}, reworkId={}",
                    event.getProjectId(), event.getReworkId(), ex);
        }
    }

}
