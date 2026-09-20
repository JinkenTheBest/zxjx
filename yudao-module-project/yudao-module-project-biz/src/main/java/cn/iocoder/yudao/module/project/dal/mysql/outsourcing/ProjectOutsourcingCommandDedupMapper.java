package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingCommandDedupDO;
import cn.iocoder.yudao.module.project.enums.outsourcing.ProjectOutsourcingDedupStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Map;

/**
 * Project outsourcing command deduplication mapper.
 */
@Mapper
public interface ProjectOutsourcingCommandDedupMapper extends BaseMapperX<ProjectOutsourcingCommandDedupDO> {

    default ProjectOutsourcingCommandDedupDO selectByRequestIdAndAction(String requestId, String action) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingCommandDedupDO>()
                .eq(ProjectOutsourcingCommandDedupDO::getRequestId, requestId)
                .eq(ProjectOutsourcingCommandDedupDO::getAction, action));
    }

    default ProjectOutsourcingCommandDedupDO selectByRequestIdAndActionForUpdate(String requestId, String action) {
        return selectOne(new LambdaQueryWrapperX<ProjectOutsourcingCommandDedupDO>()
                .eq(ProjectOutsourcingCommandDedupDO::getRequestId, requestId)
                .eq(ProjectOutsourcingCommandDedupDO::getAction, action)
                .last("FOR UPDATE"));
    }

    default int updatePendingToSucceeded(Long id, Long businessId, Long resultId,
                                         Map<String, Object> resultJson) {
        ProjectOutsourcingCommandDedupDO update = ProjectOutsourcingCommandDedupDO.builder()
                .businessId(businessId)
                .status(ProjectOutsourcingDedupStatusEnum.SUCCEEDED.getStatus())
                .resultId(resultId)
                .resultJson(resultJson)
                .build();
        return update(update, new LambdaUpdateWrapper<ProjectOutsourcingCommandDedupDO>()
                .eq(ProjectOutsourcingCommandDedupDO::getId, id)
                .eq(ProjectOutsourcingCommandDedupDO::getStatus,
                        ProjectOutsourcingDedupStatusEnum.PENDING.getStatus()));
    }

}
