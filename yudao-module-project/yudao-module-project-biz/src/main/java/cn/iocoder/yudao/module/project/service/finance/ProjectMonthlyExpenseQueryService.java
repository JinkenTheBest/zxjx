package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.finance.*;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.finance.*;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import javax.annotation.Resource;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy.*;
import static cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseService.*;

/** 月费专用授权查询；不扩展普通项目或通用操作日志的可见范围。 */
@Service
@Slf4j
public class ProjectMonthlyExpenseQueryService {
    @Resource private ProjectMonthlyExpenseMapper expenseMapper;
    @Resource private ProjectMonthlyExpenseGroupMapper groupMapper;
    @Resource private ProjectOperationLogMapper operationLogMapper;
    @Resource private AdminUserApi userApi;
    @Resource private ProjectMonthlyExpenseResultService resultService;
    @Resource private ProjectMonthlyExpensePreviewService previewService;

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ProjectMonthlyExpenseDetailRespVO get(Long id) {
        return atNode("月度费用详情查询",()->{
            identity(id,"月度费用详情查询");
            ProjectMonthlyExpenseDO record=expenseMapper.selectById(id);requireRecord(record,"月度费用详情查询");
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectById(record.getGroupId());
            requireGroup(record,group,"月度费用详情查询");
            ProjectMonthlyExpenseDetailRespVO result=new ProjectMonthlyExpenseDetailRespVO();
            result.setRecord(resultService.record(record,group,users(Collections.singletonList(record))));
            result.setMonthly(resultService.get(group));
            result.setPreview(previewService.get(record,group));
            return result;
        });
    }

    /** 按真实月份类型分组读取当前结果；不把分组编号当成任意单笔费用编号。 */
    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ProjectMonthlyExpenseDetailRespVO.MonthlyResult getGroup(Long groupId) {
        return atNode("月度费用分组查询",()->{
            identity(groupId,"月度费用分组查询");
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectById(groupId);
            requireGroup(null,group,"月度费用分组查询");
            if(group.getVersion()==0L)
                throw invalidParamException("月度费用分组查询失败：尚无已确认分摊结果");
            return resultService.get(group);
        });
    }

    @Transactional(readOnly=true)
    public PageResult<ProjectMonthlyExpenseRespVO> page(ProjectMonthlyExpensePageReqVO request) {
        return atNode("月度费用列表查询",()->{
            if(request==null)throw invalidParamException("月度费用列表查询失败：查询参数不能为空");
            if(present(request.getExpenseMonth()))month(request.getExpenseMonth(),"月度费用列表查询");
            if(present(request.getExpenseType()))type(request.getExpenseType(),"月度费用列表查询");
            if(present(request.getStatus()) && !Arrays.asList("pending","confirmed").contains(request.getStatus()))
                throw invalidParamException("月度费用列表查询失败：状态只能为待确认或已确认");
            PageResult<ProjectMonthlyExpenseDO> page=expenseMapper.selectExpensePage(request);
            return new PageResult<>(assemble(page.getList()),page.getTotal());
        });
    }

    @Transactional(readOnly=true)
    public PageResult<ProjectMonthlyExpenseHistoryRespVO> history(Long groupId,PageParam page) {
        return atNode("月度费用历史查询",()->{
            identity(groupId,"月度费用历史查询");
            if(page==null)throw invalidParamException("月度费用历史查询失败：分页参数不能为空");
            ProjectMonthlyExpenseGroupDO group=groupMapper.selectById(groupId);
            if(group==null || !Objects.equals(group.getTenantId(),TenantContextHolder.getRequiredTenantId()))
                throw invalidParamException("月度费用历史查询失败：月份类型分组不存在或无权访问");
            // 入口已有月费query授权；仅按本租户真实分组、固定对象和空项目精确读取，不放开通用日志入口。
            PageResult<ProjectOperationLogDO> records=DataPermissionUtils.executeIgnore(()->operationLogMapper.selectPage(page,
                    new LambdaQueryWrapperX<ProjectOperationLogDO>().eq(ProjectOperationLogDO::getObjectCode,OBJECT)
                            .eq(ProjectOperationLogDO::getBizId,groupId).isNull(ProjectOperationLogDO::getProjectId)
                            .orderByDesc(ProjectOperationLogDO::getOperateTime).orderByDesc(ProjectOperationLogDO::getId)));
            Map<Long,AdminUserRespDTO> users=records.getList().isEmpty()?Collections.emptyMap():userApi.getUserMap(
                    records.getList().stream().map(ProjectOperationLogDO::getOperatorUserId).collect(Collectors.toSet()));
            List<ProjectMonthlyExpenseHistoryRespVO> result=new ArrayList<>();
            for(ProjectOperationLogDO row:records.getList()) {
                ProjectMonthlyExpenseHistoryRespVO item=new ProjectMonthlyExpenseHistoryRespVO();item.setId(row.getId().toString());
                item.setActionType(row.getActionType());item.setActionName(row.getActionName());
                item.setOperateTime(row.getOperateTime());item.setReason(row.getReason());
                item.setBeforeSnapshot(row.getBeforeSnapshot());item.setAfterSnapshot(row.getAfterSnapshot());
                if(row.getAfterSnapshot()!=null && row.getAfterSnapshot().get("record") instanceof Map) {
                    Object id=((Map<?,?>)row.getAfterSnapshot().get("record")).get("id");
                    if(id!=null)item.setRecordId(id.toString());
                }
                AdminUserRespDTO user=users.get(row.getOperatorUserId());if(user!=null)item.setOperatorName(user.getNickname());
                result.add(item);
            }
            return new PageResult<>(result,records.getTotal());
        });
    }

    private List<ProjectMonthlyExpenseRespVO> assemble(List<ProjectMonthlyExpenseDO> records) {
        if(records.isEmpty())return Collections.emptyList();
        Set<Long> ids=records.stream().map(ProjectMonthlyExpenseDO::getGroupId).collect(Collectors.toSet());
        Map<Long,ProjectMonthlyExpenseGroupDO> groups=groupMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(ProjectMonthlyExpenseGroupDO::getId,row->row));
        Map<Long,AdminUserRespDTO> users=users(records);
        List<ProjectMonthlyExpenseRespVO> result=new ArrayList<>();
        for(ProjectMonthlyExpenseDO record:records) {
            result.add(resultService.record(record,groups.get(record.getGroupId()),users));
        }
        return result;
    }
    private Map<Long,AdminUserRespDTO> users(List<ProjectMonthlyExpenseDO> records) {
        Set<Long> operators=records.stream().map(ProjectMonthlyExpenseDO::getOperatorUserId).collect(Collectors.toSet());
        records.stream().map(ProjectMonthlyExpenseDO::getConfirmUserId).filter(Objects::nonNull).forEach(operators::add);
        return userApi.getUserMap(operators);
    }
    private boolean present(String value){return value!=null && !value.isEmpty();}
    private <T>T atNode(String node,Supplier<T> action) {
        try{return action.get();}
        catch(ServiceException failure){log.warn("{}失败：{}",node,failure.getMessage());
            if(failure.getMessage()!=null && failure.getMessage().startsWith("月度费用"))throw failure;
            throw invalidParamException(node+"失败：关联数据读取未完成，请核对后重试");}
        catch(RuntimeException failure){log.error("{}失败：记录或操作历史读取异常",node,failure);
            throw invalidParamException(node+"失败：数据读取未完成，请稍后重试");}
    }
}
