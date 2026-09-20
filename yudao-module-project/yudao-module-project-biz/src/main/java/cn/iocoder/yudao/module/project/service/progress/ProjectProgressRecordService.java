package cn.iocoder.yudao.module.project.service.progress;

import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectProgressRecordService {

    Long createProgressRecord(@Valid ProjectProgressRecordSaveReqVO createReqVO);

    List<ProjectProgressRecordDO> getProgressTimeline(Long projectId);

}
