package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateItemMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 批量补齐工序模板分页的工序数量，避免列表逐行查询。 */
@Component
public class ProjectProcessTemplateResponseAssembler {

    @Resource
    private ProjectProcessTemplateItemMapper processTemplateItemMapper;

    public PageResult<ProjectProcessTemplateRespVO> assemble(PageResult<ProjectProcessTemplateDO> pageResult) {
        List<ProjectProcessTemplateRespVO> responses = BeanUtils.toBean(
                pageResult.getList(), ProjectProcessTemplateRespVO.class);
        if (responses.isEmpty()) {
            return new PageResult<>(responses, pageResult.getTotal());
        }
        List<Long> templateIds = responses.stream().map(ProjectProcessTemplateRespVO::getId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, Long> itemCounts = processTemplateItemMapper.selectListByTemplateIds(templateIds).stream()
                .map(ProjectProcessTemplateItemDO::getTemplateId)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        responses.forEach(response -> response.setItemCount(
                itemCounts.getOrDefault(response.getId(), 0L)));
        return new PageResult<>(responses, pageResult.getTotal());
    }
}
