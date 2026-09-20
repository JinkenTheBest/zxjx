package cn.iocoder.yudao.module.project.service.attachment;

import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import java.util.List;

public interface ProjectAttachmentRecordService {

    Long create(@Valid ProjectAttachmentRecordSaveReqVO reqVO, Long operatorUserId);

    void delete(Long id, Long operatorUserId,
            @NotBlank(message = "删除原因不能为空") String reason);

    List<ProjectAttachmentRecordDO> list(String objectCode, Long bizId);

}
