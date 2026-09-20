package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordRespVO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 只为已授权返回的附件补上传人名称，不改变附件权限和文件地址。 */
@Component
public class ProjectAttachmentRecordResponseAssembler {

    @Resource
    private AdminUserApi adminUserApi;

    public List<ProjectAttachmentRecordRespVO> fill(List<ProjectAttachmentRecordRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        List<Long> userIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectAttachmentRecordRespVO::getUploadUserId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        if (userIds.isEmpty()) return responses;
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(userIds);
        for (ProjectAttachmentRecordRespVO response : responses) {
            if (response == null) continue;
            AdminUserRespDTO user = users.get(response.getUploadUserId());
            if (user != null) response.setUploadUserName(user.getNickname());
        }
        return responses;
    }
}
