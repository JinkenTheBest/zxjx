package cn.iocoder.yudao.module.project.service.lifecycle;

import java.time.LocalDate;

public interface ProjectLifecycleService {

    void transition(ProjectLifecycleTransitionReqDTO reqDTO);

    void transitionForProcessFlow(ProjectLifecycleTransitionReqDTO reqDTO);

    boolean completeExpiredWarranty(Long projectId, LocalDate asOfDate, Long operatorUserId);

}
