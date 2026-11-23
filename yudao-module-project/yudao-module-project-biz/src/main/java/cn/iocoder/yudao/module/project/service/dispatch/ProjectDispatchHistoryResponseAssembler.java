package cn.iocoder.yudao.module.project.service.dispatch;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.dispatch.vo.ProjectDispatchHistoryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 仅补调度记录关联的工序名称，历史人员、部门名称快照保持不变。 */
@Component
public class ProjectDispatchHistoryResponseAssembler {

    @Resource
    private cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper processLaborMapper;

    @Resource
    private ProjectProcessTaskMapper processTaskMapper;

    public ProjectDispatchHistoryRespVO fill(ProjectDispatchHistoryRespVO response) {
        if (response != null) fill(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectDispatchHistoryRespVO> fill(PageResult<ProjectDispatchHistoryRespVO> page) {
        if (page != null) fill(page.getList());
        return page;
    }

    private void fill(List<ProjectDispatchHistoryRespVO> responses) {
        if (responses == null || responses.isEmpty()) return;
        List<Long> taskIds = responses.stream().filter(Objects::nonNull)
                .map(ProjectDispatchHistoryRespVO::getProcessTaskId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        if (taskIds.isEmpty()) return;
        Map<Long, ProjectProcessTaskDO> tasks = processTaskMapper.selectBatchIds(taskIds).stream()
                .collect(Collectors.toMap(ProjectProcessTaskDO::getId, Function.identity()));
        Map<Long, cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO> labor = processLaborMapper.selectByHistoryIds(
                responses.stream().filter(Objects::nonNull).map(ProjectDispatchHistoryRespVO::getId).filter(Objects::nonNull).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO::getDispatchHistoryId, Function.identity()));
        for (ProjectDispatchHistoryRespVO response : responses) {
            if (response == null) continue;
            cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO cost = labor.get(response.getId());
            if (cost != null) {
                response.setAdditionalLaborAmount(ProjectTaxMoney.effective(cost.getAmount(), cost.getNetAmount()));
                response.setGrossAdditionalLaborAmount(cost.getAmount());
                response.setTaxRate(cost.getTaxRate());
                response.setNetAdditionalLaborAmount(cost.getNetAmount());
                response.setFeeDate(cost.getFeeDate());
                response.setOccurDate(cost.getOccurDate()); response.setLaborMonth(cost.getOccurDate() == null ? null : cost.getOccurDate().toString().substring(0, 7));
                response.setTotalLaborAmount(cost.getTotalLaborAmount());
            }
            ProjectProcessTaskDO task = tasks.get(response.getProcessTaskId());
            if (task != null) response.setProcessName(task.getProcessName());
        }
    }
}
