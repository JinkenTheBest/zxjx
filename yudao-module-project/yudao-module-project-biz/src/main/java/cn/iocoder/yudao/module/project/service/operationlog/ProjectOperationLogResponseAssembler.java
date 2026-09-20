package cn.iocoder.yudao.module.project.service.operationlog;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService.SYSTEM_OPERATOR_USER_ID;

/** 只为已授权返回的日志补快照来源、操作人和日志记录部门名称，不改变业务查询范围。 */
@Component
public class ProjectOperationLogResponseAssembler {

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    public PageResult<ProjectOperationLogRespVO> assemble(PageResult<ProjectOperationLogDO> authorizedPage) {
        if (authorizedPage == null) return null;
        List<ProjectOperationLogRespVO> responses = authorizedPage.getList() == null ? null
                : authorizedPage.getList().stream().filter(Objects::nonNull).map(log -> {
                    ProjectOperationLogRespVO response = BeanUtils.toBean(log, ProjectOperationLogRespVO.class);
                    ProjectOperationLogBusinessSnapshotReader.fill(response, log);
                    return response;
                }).collect(Collectors.toList());
        return fill(new PageResult<>(responses, authorizedPage.getTotal()));
    }

    public PageResult<ProjectOperationLogRespVO> fill(PageResult<ProjectOperationLogRespVO> page) {
        if (page == null || page.getList() == null || page.getList().isEmpty()) return page;
        List<ProjectOperationLogRespVO> responses = page.getList();
        List<Long> userIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectOperationLogRespVO::getOperatorUserId).filter(Objects::nonNull)
                .filter(userId -> userId != SYSTEM_OPERATOR_USER_ID)
                .distinct().collect(Collectors.toList());
        List<Long> deptIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectOperationLogRespVO::getOperatorDeptId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty()
                ? Collections.emptyMap() : adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> depts = deptIds.isEmpty()
                ? Collections.emptyMap() : deptApi.getDeptMap(deptIds);
        for (ProjectOperationLogRespVO response : responses) {
            if (response == null) continue;
            response.setActionName(ProjectOperationLogActionNameResolver.resolve(
                    response.getActionType(), response.getActionName()));
            if (Objects.equals(response.getOperatorUserId(), SYSTEM_OPERATOR_USER_ID)) {
                response.setOperatorUserName("系统定时任务");
            } else {
                AdminUserRespDTO user = users.get(response.getOperatorUserId());
                if (user != null) response.setOperatorUserName(user.getNickname());
            }
            DeptRespDTO dept = depts.get(response.getOperatorDeptId());
            if (dept != null) response.setOperatorDeptName(dept.getName());
        }
        return page;
    }
}
