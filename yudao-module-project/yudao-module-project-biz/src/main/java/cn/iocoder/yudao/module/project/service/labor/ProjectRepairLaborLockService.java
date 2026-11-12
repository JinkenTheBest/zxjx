package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;

/** 以首次初验事实推导整项目普通工费锁；取消、不合格或作废不撤销首次提交事实。 */
@Service
public class ProjectRepairLaborLockService {
    @Resource private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource private ProjectAcceptanceRecordMapper acceptanceMapper;

    /** 调用方须已授权项目；写路径须先持有项目行锁并要求当前读，租户过滤始终保留。 */
    public boolean isLocked(Long projectId, boolean currentRead) {
        return DataPermissionUtils.executeIgnore(() -> {
            String limit = currentRead ? "FOR UPDATE" : "LIMIT 1";
            return !applicationMapper.selectList(new LambdaQueryWrapperX<ProjectAcceptanceApplicationDO>()
                    .select(ProjectAcceptanceApplicationDO::getId)
                    .eq(ProjectAcceptanceApplicationDO::getProjectId, projectId)
                    .eq(ProjectAcceptanceApplicationDO::getAcceptanceType, ProjectAcceptanceTypeEnum.INITIAL.getType())
                    .ne(ProjectAcceptanceApplicationDO::getStatus, ProjectAcceptanceApplicationStatusEnum.DRAFT.getStatus())
                    .isNotNull(ProjectAcceptanceApplicationDO::getApplyTime).last(limit)).isEmpty()
                    || !acceptanceMapper.selectList(new LambdaQueryWrapperX<ProjectAcceptanceRecordDO>()
                    .select(ProjectAcceptanceRecordDO::getId)
                    .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                    .eq(ProjectAcceptanceRecordDO::getAcceptanceType, ProjectAcceptanceTypeEnum.INITIAL.getType())
                    .last(limit)).isEmpty();
        });
    }
}
