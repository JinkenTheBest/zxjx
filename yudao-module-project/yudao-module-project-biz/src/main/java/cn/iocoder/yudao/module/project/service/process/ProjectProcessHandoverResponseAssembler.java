package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessHandoverRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 仅补齐已授权交接记录的展示名称，不改变审核人快照、审核历史或查询范围。 */
@Component
public class ProjectProcessHandoverResponseAssembler {

    @Resource
    private ProjectResponseNameAssembler projectNameAssembler;
    @Resource
    private ProjectProcessTaskMapper processTaskMapper;
    @Resource
    private AdminUserApi adminUserApi;

    public List<ProjectProcessHandoverRespVO> assemble(List<ProjectProcessHandoverReviewDO> authorizedReviews) {
        if (authorizedReviews.isEmpty()) return Collections.emptyList();
        List<Long> taskIds = authorizedReviews.stream()
                .flatMap(review -> Stream.of(review.getPreviousTaskId(), review.getNextTaskId()))
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, ProjectProcessTaskDO> tasks = taskIds.isEmpty() ? Collections.emptyMap()
                : processTaskMapper.selectNamesByAuthorizedIds(taskIds).stream()
                .collect(Collectors.toMap(ProjectProcessTaskDO::getId, Function.identity()));
        List<Long> userIds = authorizedReviews.stream()
                .flatMap(review -> Stream.of(review.getSubmittedBy(), review.getReviewerUserId()))
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);
        List<ProjectProcessHandoverRespVO> responses = authorizedReviews.stream().map(review -> {
            ProjectProcessHandoverRespVO response = BeanUtils.toBean(review, ProjectProcessHandoverRespVO.class);
            ProjectProcessTaskDO previousTask = tasks.get(review.getPreviousTaskId());
            if (previousTask != null) response.setPreviousTaskName(previousTask.getProcessName());
            ProjectProcessTaskDO nextTask = tasks.get(review.getNextTaskId());
            if (nextTask != null) response.setNextTaskName(nextTask.getProcessName());
            AdminUserRespDTO submitter = users.get(review.getSubmittedBy());
            if (submitter != null) response.setSubmittedByName(submitter.getNickname());
            AdminUserRespDTO reviewer = users.get(review.getReviewerUserId());
            if (reviewer != null) response.setReviewerUserName(reviewer.getNickname());
            return response;
        }).collect(Collectors.toList());
        return projectNameAssembler.fill(responses);
    }
}
