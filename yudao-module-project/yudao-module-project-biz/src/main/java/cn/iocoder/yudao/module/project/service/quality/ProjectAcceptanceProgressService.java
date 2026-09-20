package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;

/**
 * Recalculates order-level acceptance progress from persisted acceptance facts.
 */
public interface ProjectAcceptanceProgressService {

    /**
     * Recalculates only {@code project_base.acceptance_status}.
     *
     * @param lockedProject project row already locked by the calling command
     */
    void recalculateAcceptanceProgress(ProjectBaseDO lockedProject);

}
