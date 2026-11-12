package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.labor.ProjectRepairLaborLockService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;

/** 维修初验提交联动；提交事实与状态推进随申请事务一起提交或回滚。 */
@Service
@Slf4j
public class ProjectRepairInitialSubmissionService {
    @Resource private ProjectRepairLaborLockService lockService;
    @Resource private ProjectLifecycleService lifecycleService;

    /** 仅由维修 INITIAL 入口在项目授权、资格/容量校验和项目行锁之后，写入提交事实之前调用。 */
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void beforeSubmit(ProjectBaseDO project, Long operatorUserId) {
        if (lockService.isLocked(project.getId(), true)) return;
        if (!ProjectMainStatusEnum.PRODUCING.getStatus().equals(project.getStatus())) return;
        // 两个现有提交入口均沿项目范围授权；状态联动继续使用相同数据权限和租户过滤。
        lifecycleService.transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(project.getId()).targetStatus(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .actionType("repair_initial_submit").actionName("维修首批初验提交，锁定全部普通工费")
                .operatorUserId(operatorUserId).build());
        log.info("维修首批初验提交联动：项目编号={}，进入验收中并锁定全部普通工费，操作人={}",
                project.getId(), operatorUserId);
    }
}
