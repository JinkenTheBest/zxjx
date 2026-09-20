package cn.iocoder.yudao.module.project.service.operationlog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;

public interface ProjectOperationLogService {

    long SYSTEM_OPERATOR_USER_ID = 0L;

    Long createOperationLog(ProjectOperationLogCreateReqDTO createReqDTO);

    PageResult<ProjectOperationLogDO> getOperationLogPage(ProjectOperationLogPageReqVO pageReqVO);

    PageResult<ProjectOperationLogDO> getProjectOperationLogPage(Long projectId, PageParam pageParam);

    PageResult<ProjectOperationLogDO> getContractOperationLogPage(Long contractId, PageParam pageParam);

}
