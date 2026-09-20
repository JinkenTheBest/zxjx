package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import javax.annotation.Resource;

@Component
public class ProjectApplicationAiAnalysisEventListener {

    private static final Logger log = LoggerFactory.getLogger(ProjectApplicationAiAnalysisEventListener.class);

    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationSubmitted(ProjectApplicationSubmittedEvent event) {
        try {
            if (ProjectBizTypeConstants.COST_APPLY.equals(event.getBizType())) {
                projectAiAnalysisService.analyzeCostApply(event.getBizId());
                return;
            }
            if (ProjectBizTypeConstants.MATERIAL_REQUISITION.equals(event.getBizType())) {
                projectAiAnalysisService.analyzeMaterialRequisition(event.getBizId());
                return;
            }
            log.warn("Unsupported project application AI analysis event, bizType={}, bizId={}",
                    event.getBizType(), event.getBizId());
        } catch (Exception ex) {
            log.error("Project application AI pre-analysis failed, bizType={}, bizId={}",
                    event.getBizType(), event.getBizId(), ex);
        }
    }

}
