package cn.iocoder.yudao.module.project.dal.mysql.attachment;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project attachment record mapper.
 */
@Mapper
public interface ProjectAttachmentRecordMapper extends BaseMapperX<ProjectAttachmentRecordDO> {

    default List<ProjectAttachmentRecordDO> selectListByObjectCodeAndBizId(String objectCode, Long bizId) {
        return selectList(new LambdaQueryWrapper<ProjectAttachmentRecordDO>()
                .eq(ProjectAttachmentRecordDO::getObjectCode, objectCode)
                .eq(ProjectAttachmentRecordDO::getBizId, bizId)
                .orderByDesc(ProjectAttachmentRecordDO::getUploadTime)
                .orderByDesc(ProjectAttachmentRecordDO::getId));
    }

    default List<ProjectAttachmentRecordDO> selectListByProjectIdAndFileUrls(Long projectId,
            List<String> fileUrls) {
        if (fileUrls == null || fileUrls.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<ProjectAttachmentRecordDO>()
                .eq(ProjectAttachmentRecordDO::getProjectId, projectId)
                .in(ProjectAttachmentRecordDO::getFileUrl, fileUrls));
    }

}
