package cn.iocoder.yudao.module.project.service.technical;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPreparePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectTechnicalPrepareService {

    ProjectTechnicalPrepareDO getLatestByProject(Long projectId);

    List<Long> getUploadedProjectIds(List<Long> projectIds);

    Long createTechnicalPrepare(Long operatorUserId, @Valid ProjectTechnicalPrepareSaveReqVO createReqVO);

    void updateTechnicalPrepare(@Valid ProjectTechnicalPrepareSaveReqVO updateReqVO);

    void confirmTechnicalPrepare(Long operatorUserId, Long id, String reason);

    void returnTechnicalPrepare(Long operatorUserId, Long id, String reason);

    void voidTechnicalPrepare(Long operatorUserId, Long id, String reason);

    ProjectTechnicalPrepareDO getTechnicalPrepare(Long id);

    ProjectTechnicalPrepareDO validateTechnicalPrepare(Long id);

    void validateProjectTechnicalConfirmed(Long projectId);

    PageResult<ProjectTechnicalPrepareDO> getTechnicalPreparePage(ProjectTechnicalPreparePageReqVO pageReqVO);

}
