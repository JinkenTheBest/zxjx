package cn.iocoder.yudao.module.project.service.progress;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.progress.vo.ProjectProgressRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.progress.ProjectProgressRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.progress.ProjectProgressRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROGRESS_RECORD_PERCENT_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;

@Service
@Validated
public class ProjectProgressRecordServiceImpl implements ProjectProgressRecordService {

    private static final BigDecimal MIN_PROGRESS = BigDecimal.ZERO;
    private static final BigDecimal MAX_PROGRESS = new BigDecimal("100.0000");

    @Resource
    private ProjectProgressRecordMapper projectProgressRecordMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProgressRecord(ProjectProgressRecordSaveReqVO createReqVO) {
        validateProgressPercent(createReqVO.getProgressPercent());
        validateProjectExists(createReqVO.getProjectId());
        ProjectProgressRecordDO record = BeanUtils.toBean(createReqVO, ProjectProgressRecordDO.class);
        projectProgressRecordMapper.insert(record);
        projectBaseMapper.updateById(ProjectBaseDO.builder()
                .id(createReqVO.getProjectId())
                .progressPercent(createReqVO.getProgressPercent())
                .status(createReqVO.getProjectStatus())
                .build());
        return record.getId();
    }

    @Override
    public List<ProjectProgressRecordDO> getProgressTimeline(Long projectId) {
        return projectProgressRecordMapper.selectTimelineByProjectId(projectId);
    }

    private void validateProjectExists(Long projectId) {
        if (projectBaseMapper.selectByIdForUpdate(projectId) == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
    }

    private void validateProgressPercent(BigDecimal progressPercent) {
        if (progressPercent == null || progressPercent.compareTo(MIN_PROGRESS) < 0
                || progressPercent.compareTo(MAX_PROGRESS) > 0) {
            throw exception(PROGRESS_RECORD_PERCENT_INVALID);
        }
    }

}
