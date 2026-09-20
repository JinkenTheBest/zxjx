package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiTaskCreateReqVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import javax.annotation.Resource;

@Component
public class ProjectInventoryWarningAiAnalysisListener {

    private static final Logger log = LoggerFactory.getLogger(ProjectInventoryWarningAiAnalysisListener.class);
    private static final String BIZ_TYPE_INVENTORY = "inventory";
    private static final String TRIGGER_TYPE = "inventory_warning";

    @Resource
    private ProjectAiAnalysisService projectAiAnalysisService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onInventoryWarning(ProjectInventoryWarningEvent event) {
        try {
            projectAiAnalysisService.createTask(new ProjectAiTaskCreateReqVO()
                    .setBizType(BIZ_TYPE_INVENTORY)
                    .setBizId(event.getMaterialId())
                    .setTriggerType(TRIGGER_TYPE));
        } catch (Exception ex) {
            log.error("Inventory warning AI task queue failed, materialId={}", event.getMaterialId(), ex);
        }
    }

}
