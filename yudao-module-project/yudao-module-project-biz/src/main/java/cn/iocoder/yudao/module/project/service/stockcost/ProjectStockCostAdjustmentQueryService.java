package cn.iocoder.yudao.module.project.service.stockcost;

import cn.hutool.core.bean.BeanUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.stockcost.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.mysql.stockcost.ProjectStockCostAdjustmentQueryMapper;
import cn.iocoder.yudao.module.project.enums.ProjectStockCostAdjustmentStatusEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.fasterxml.jackson.databind.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.module.project.controller.admin.stockcost.vo.ProjectStockCostAdjustmentRespVO.*;

/** 授权独立对象的只读一致快照；不调用过账、补历史或任何锁写接口。 */
@Service @Slf4j
public class ProjectStockCostAdjustmentQueryService {
    @Resource private ProjectStockCostAdjustmentQueryMapper mapper;
    @Resource private PermissionApi permissionApi;
    @Resource private AdminUserApi adminUserApi;
    @Resource private ProjectStockCostImpactPreviewService impactPreviewService;
    @Resource private ProjectStockCostImpactBatchQuery batchQuery;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ObjectMapper JSON=new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS);

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<Summary> page(ProjectStockCostAdjustmentPageReqVO q,Long actor){
        permit(actor,"query");validatePage(q);return guarded(()->DataPermissionUtils.executeIgnore(()->{
            long count=mapper.count(tenant(),q);List<Summary> rows=new ArrayList<>();
            for(ProjectStockCostAdjustmentDO a:mapper.page(tenant(),q,offset(q),q.getPageSize()))rows.add(summary(a,new Summary()));
            return new PageResult<>(rows,count);
        }));
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResult<Source> sources(ProjectStockCostAdjustmentPageReqVO q,Long actor){
        permit(actor,"create");validatePage(q);
        // 与B1原采购入库读取一致，绝不忽略来源的项目数据权限。
        return guarded(()->new PageResult<>(mapper.sources(tenant(),q,offset(q),q.getPageSize()),mapper.sourceCount(tenant(),q)));
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Detail get(Long id,Long actor){
        permit(actor,"query");require(id!=null && id>0,"调整单编号无效");
        return guarded(()->DataPermissionUtils.executeIgnore(()->{
            ProjectStockCostAdjustmentDO a=mapper.find(tenant(),id);require(a!=null,"调整单不存在或无权访问");
            Detail d=summary(a,new Detail());ProjectStockBatchDO batch=mapper.batch(tenant(),a.getBatchId());
            require(batch!=null && Objects.equals(batch.getSourceDocumentId(),a.getSourceDocumentId()) && Objects.equals(batch.getSourceId(),a.getSourceItemId())
                    && Objects.equals(batch.getWarehouseId(),a.getWarehouseId()) && Objects.equals(batch.getMaterialId(),a.getMaterialId()),"原入库批次关联不完整");
            require(batch.getEffectiveUnitPrice()!=null && batch.getEffectiveUnitPrice().signum()>=0 && batch.getPriceVersion()!=null,"批次有效价格或版本异常");
            d.setCurrentUnitPrice(text(batch.getEffectiveUnitPrice()));d.setCurrentPriceVersion(batch.getPriceVersion());d.setCurrentRemainingQty(text(batch.getRemainingQty()));
            d.setCurrentGrossUnitPrice(text(ProjectStockCostAdjustmentCalculator.grossPrice(batch)));
            d.setCurrentTaxRate(text(batch.getEffectiveTaxRate()));d.setCurrentNetUnitPrice(text(batch.getEffectiveNetUnitPrice()));
            List<ProjectStockCostVoucherDO> vouchers=mapper.vouchers(tenant(),id);List<ProjectStockCostImpactDO> impacts=mapper.impacts(tenant(),id);
            List<ProjectStockCostAdjustmentQueryMapper.LogRow> logs=mapper.logs(tenant(),id);
            d.setLogs(new ArrayList<>());for(ProjectStockCostAdjustmentQueryMapper.LogRow row:logs){require(!Boolean.TRUE.equals(row.getDeleted()),"原操作日志已失效");Log l=copy(row,new Log());l.setBeforeSnapshot(snapshot(row.getBeforeJson()));l.setAfterSnapshot(snapshot(row.getAfterJson()));l.setOperatorName(user(row.getOperatorUserId()));d.getLogs().add(l);}
            if("posted".equals(a.getStatus()))verifyPosted(a,vouchers,impacts,d.getLogs());
            else require(vouchers.isEmpty() && impacts.isEmpty(),"未入账申请存在计价或成本影响事实");
            d.setVouchers(new ArrayList<>());for(ProjectStockCostVoucherDO v:vouchers){require(!Boolean.TRUE.equals(v.getDeleted()),"原计价凭证已失效");Voucher value=copy(v,new Voucher());value.setOperatorName(user(v.getOperatorUserId()));d.getVouchers().add(value);}
            d.setImpacts(new ArrayList<>());for(ProjectStockCostImpactDO i:impacts){require(!Boolean.TRUE.equals(i.getDeleted()),"原领料影响已失效");Impact value=copy(i,new Impact());value.setOperatorName(user(i.getOperatorUserId()));if(i.getProjectId()!=null)value.setProjectName(mapper.projectName(tenant(),i.getProjectId()));batchQuery.posted(tenant(),a,value);d.getImpacts().add(value);}
            if(Arrays.asList("draft","warehouse_pending","finance_pending").contains(a.getStatus()))d.setImpactPreview(impactPreviewService.preview(tenant(),a,batch));
            d.setCanUpdate("draft".equals(a.getStatus()) && allowed(actor,"update"));d.setCanSubmit("draft".equals(a.getStatus()) && allowed(actor,"submit"));return d;
        }));
    }
    public List<String> processKeys(Long actor){if(!allowed(actor,"query"))return Collections.emptyList();return guarded(()->mapper.processKeys(tenant()));}
    public ProjectStockCostAdjustmentDO findInstance(String instance,Long actor){if(!allowed(actor,"query"))return null;return guarded(()->mapper.byInstance(tenant(),instance));}
    public boolean allowed(Long actor,String action){return actor!=null && actor>0 && permissionApi.hasAnyPermissions(actor,"project:stock-cost-adjustment:"+action);}
    public void permit(Long actor,String action){require(allowed(actor,action),"当前用户没有成本调整"+("query".equals(action)?"查看":"create".equals(action)?"发起":"update".equals(action)?"修改草稿":"submit".equals(action)?"提交":"check".equals(action)?"仓库核对":"财务审核")+"权限");tenant();}
    public static String statusName(String status){for(ProjectStockCostAdjustmentStatusEnum s:ProjectStockCostAdjustmentStatusEnum.values())if(s.getStatus().equals(status))return s.getName();throw failure("调整状态无效");}

    private <T extends Summary>T summary(ProjectStockCostAdjustmentDO a,T value){
        copy(a,value);value.setEffectiveTargetUnitPrice(text(ProjectStockCostAdjustmentCalculator.targetPrice(a)));
        value.setStatusName(statusName(a.getStatus()));value.setApplicantName(user(a.getApplicantUserId()));value.setCheckerName(user(a.getCheckerUserId()));value.setFinanceName(user(a.getFinanceUserId()));return value;
    }
    private void verifyPosted(ProjectStockCostAdjustmentDO a,List<ProjectStockCostVoucherDO> vouchers,List<ProjectStockCostImpactDO> impacts,List<Log> logs){
        require(vouchers.size()==2 && a.getFinanceUserId()!=null && a.getFinanceTime()!=null,"已入账计价凭证或审核事实缺失");
        Set<String> types=new HashSet<>();for(ProjectStockCostVoucherDO v:vouchers){boolean red="RED".equals(v.getVoucherType());
            require(types.add(v.getVoucherType()) && (red || "BLUE".equals(v.getVoucherType())) && v.getQuantity()!=null && v.getUnitPrice()!=null && v.getAmount()!=null
                    && v.getQuantity().compareTo(red?a.getInboundQty().negate():a.getInboundQty())==0 && v.getAmount().compareTo(v.getQuantity().multiply(v.getUnitPrice()))==0
                    && Objects.equals(v.getBatchId(),a.getBatchId()) && Objects.equals(v.getSourceItemId(),a.getSourceItemId()),"原红蓝计价事实异常");}
        List<Log> posted=logs.stream().filter(l->"stock_cost_post".equals(l.getActionType())).collect(Collectors.toList());require(posted.size()==1,"原入账操作审计缺失或重复");
        Object saved=posted.get(0).getAfterSnapshot().get("affectedRequisitionIds");require(saved instanceof List,"原领料影响集合审计缺失");
        Set<String> expected=new TreeSet<>(),actual=new TreeSet<>();for(Object id:(List<?>)saved)require(id instanceof String && expected.add((String)id),"原影响集合审计异常");
        for(ProjectStockCostImpactDO impact:impacts)require(actual.add(String.valueOf(impact.getRequisitionId())) && impact.getOccurDate()!=null && impact.getBeforeAmount()!=null && impact.getAfterAmount()!=null,"原领料影响事实异常");
        require(expected.equals(actual),"原领料影响集合缺失或存在额外记录");
    }
    private void validatePage(ProjectStockCostAdjustmentPageReqVO q){require(q!=null && q.getPageNo()!=null && q.getPageNo()>0 && q.getPageSize()!=null && q.getPageSize()>0 && q.getPageSize()<=100,"分页参数无效");if(q.getWarehouseId()!=null)ProjectStockCostAdjustmentCommandReqVO.id(q.getWarehouseId());if(q.getBatchId()!=null)ProjectStockCostAdjustmentCommandReqVO.id(q.getBatchId());if(q.getStatus()!=null && !q.getStatus().isEmpty())statusName(q.getStatus());}
    private long offset(ProjectStockCostAdjustmentPageReqVO q){return ((long)q.getPageNo()-1)*q.getPageSize();}
    private String user(Long id){if(id==null)return null;AdminUserRespDTO u=adminUserApi.getUser(id);return u==null?null:u.getNickname();}
    static <T>T copy(Object source,T target){BeanWrapperImpl wrapper=new BeanWrapperImpl(target);BeanUtil.beanToMap(source).forEach((key,value)->{if(wrapper.isWritableProperty(key)){wrapper.setPropertyValue(key,wrapper.getPropertyType(key)==String.class?text(value):value);}});return target;}
    private static String text(Object value){if(value==null)return null;if(value instanceof BigDecimal)return ((BigDecimal)value).toPlainString();if(value instanceof LocalDateTime)return TIME.format((LocalDateTime)value);return value.toString();}
    @SuppressWarnings("unchecked") private static Map<String,Object> snapshot(String json){require(json!=null,"原操作日志快照缺失");try{Map<String,Object> value=JSON.readValue(json,Map.class);require(value!=null,"原操作日志快照不可读取");return (Map<String,Object>)normalize(value);}catch(Exception e){throw failure("原操作日志快照不可读取");}}
    private static Object normalize(Object value){if(value instanceof Map){Map<String,Object> result=new LinkedHashMap<>();((Map<?,?>)value).forEach((k,v)->result.put(String.valueOf(k),normalize(v)));return result;}if(value instanceof List)return ((List<?>)value).stream().map(ProjectStockCostAdjustmentQueryService::normalize).collect(Collectors.toList());if(value instanceof Number)return text(value);return value;}
    public static Long tenant(){Long id=TenantContextHolder.getTenantId();require(id!=null && id>=0,"租户信息缺失");return id;}
    private static <T>T guarded(Supplier<T> action){try{return action.get();}catch(ServiceException e){throw e;}catch(RuntimeException e){log.error("库存成本调整查询失败：事实读取失败",e);throw failure("事实读取失败，请重试或联系管理员核对");}}
    public static void require(boolean valid,String reason){if(!valid)throw failure(reason);}
    private static ServiceException failure(String reason){return new ServiceException(400,"库存成本调整查询失败："+reason);}
}
