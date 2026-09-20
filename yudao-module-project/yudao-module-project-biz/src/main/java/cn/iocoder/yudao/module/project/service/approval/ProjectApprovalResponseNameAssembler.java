package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.approval.vo.ProjectApprovalTaskRespVO;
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

/** 仅补已授权审批记录的申请人和申请部门名称，不改变审批可见范围。 */
@Component
public class ProjectApprovalResponseNameAssembler {

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    public ProjectApprovalTaskRespVO fill(ProjectApprovalTaskRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectApprovalTaskRespVO> fill(PageResult<ProjectApprovalTaskRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    private void fill(List<ProjectApprovalTaskRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        List<Long> userIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectApprovalTaskRespVO::getApplicantUserId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        List<Long> deptIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectApprovalTaskRespVO::getApplicantDeptId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);
        Map<Long, DeptRespDTO> depts = deptIds.isEmpty() ? Collections.emptyMap() : deptApi.getDeptMap(deptIds);
        for (ProjectApprovalTaskRespVO response : responses) {
            if (response == null) continue;
            AdminUserRespDTO user = users.get(response.getApplicantUserId());
            if (user != null) response.setApplicantUserName(user.getNickname());
            DeptRespDTO dept = depts.get(response.getApplicantDeptId());
            if (dept != null) response.setApplicantDeptName(dept.getName());
        }
    }
}
