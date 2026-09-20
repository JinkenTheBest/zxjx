package cn.iocoder.yudao.module.project.dal.mysql.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project print template mapper.
 */
@Mapper
public interface ProjectPrintTemplateMapper extends BaseMapperX<ProjectPrintTemplateDO> {

    default PageResult<ProjectPrintTemplateDO> selectPage(ProjectPrintTemplatePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectPrintTemplateDO>()
                .eqIfPresent(ProjectPrintTemplateDO::getObjectCode, reqVO.getObjectCode())
                .likeIfPresent(ProjectPrintTemplateDO::getTemplateCode, reqVO.getTemplateCode())
                .likeIfPresent(ProjectPrintTemplateDO::getTemplateName, reqVO.getTemplateName())
                .eqIfPresent(ProjectPrintTemplateDO::getDocumentType, reqVO.getDocumentType())
                .eqIfPresent(ProjectPrintTemplateDO::getActiveFlag, reqVO.getActiveFlag())
                .orderByDesc(ProjectPrintTemplateDO::getId));
    }

    default Integer selectMaxVersion(String objectCode, String templateCode) {
        ProjectPrintTemplateDO template = selectOne(new LambdaQueryWrapper<ProjectPrintTemplateDO>()
                .select(ProjectPrintTemplateDO::getVersion)
                .eq(ProjectPrintTemplateDO::getObjectCode, objectCode)
                .eq(ProjectPrintTemplateDO::getTemplateCode, templateCode)
                .orderByDesc(ProjectPrintTemplateDO::getVersion)
                .last("LIMIT 1"));
        return template == null ? null : template.getVersion();
    }

    default ProjectPrintTemplateDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectPrintTemplateDO::getId, id);
    }

    default List<ProjectPrintTemplateDO> selectListByObjectCodeForUpdate(String objectCode) {
        return selectList(new LambdaQueryWrapper<ProjectPrintTemplateDO>()
                .eq(ProjectPrintTemplateDO::getObjectCode, objectCode)
                .orderByAsc(ProjectPrintTemplateDO::getId)
                .last("FOR UPDATE"));
    }

    default int deactivateByObjectCode(String objectCode) {
        return update(null, new LambdaUpdateWrapper<ProjectPrintTemplateDO>()
                .set(ProjectPrintTemplateDO::getActiveFlag, false)
                .eq(ProjectPrintTemplateDO::getObjectCode, objectCode)
                .eq(ProjectPrintTemplateDO::getActiveFlag, true));
    }

    default int updateActiveFlag(Long id, boolean activeFlag) {
        return update(null, new LambdaUpdateWrapper<ProjectPrintTemplateDO>()
                .set(ProjectPrintTemplateDO::getActiveFlag, activeFlag)
                .eq(ProjectPrintTemplateDO::getId, id));
    }

    default ProjectPrintTemplateDO selectActiveByObjectCode(String objectCode) {
        return selectOne(new LambdaQueryWrapper<ProjectPrintTemplateDO>()
                .eq(ProjectPrintTemplateDO::getObjectCode, objectCode)
                .eq(ProjectPrintTemplateDO::getActiveFlag, true));
    }

}
