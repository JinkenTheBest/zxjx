package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.purchase.ProjectPurchaseInboundController;
import cn.iocoder.yudao.module.project.controller.admin.purchase.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.material.ProjectInboundQueryController;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInboundQueryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.material.ProjectInboundQueryService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundService;
import cn.iocoder.yudao.module.project.service.purchase.ProjectPurchaseInboundDetailQueryService;
import cn.iocoder.yudao.module.project.dal.mysql.purchase.ProjectPurchaseInboundDetailQueryMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** B1使用A的精确容器防护及真实事务/Mapper；只替换外围权限来源，不使用all范围。 */
abstract class ProjectPurchaseInboundAccessMySqlSupport extends ProjectPurchaseInboundCompanyMySqlSupport {
    final Set<String> grants = new HashSet<>();
    DeptDataPermissionRespDTO scope;
    AnnotationConfigApplicationContext context;
    ProjectPurchaseInboundController controller;
    ProjectInboundQueryController union;
    ProjectPlanApprovalMapper plans;
    PermissionFactsMapper facts;
    static final String PREFIX = "project:product-inbound:";

    @Override void configureAccess(SqlSessionTemplate session, ProjectPurchaseInboundService target, PermissionCommonApi permissions) throws Exception {
        when(permissions.getDeptDataPermission(anyLong())).thenAnswer(call -> scope);
        // Mockito varargs在调用中展开；只替身配置来源，ss及方法权限表达式均执行真实实现。
        doAnswer(call -> Arrays.stream(call.getArguments()).skip(1).anyMatch(grants::contains))
                .when(permissions).hasAnyPermissions(anyLong(), anyString());
        doAnswer(call -> Arrays.stream(call.getArguments()).skip(1).anyMatch(grants::contains))
                .when(permissions).hasAnyPermissions(anyLong(), anyString(), anyString(), anyString());
        scope("none"); grants.add(PREFIX + "query"); grants.add(PREFIX + "create"); grants.add(PREFIX + "update");
        jdbc.update("UPDATE project_plan_approval SET applicant_user_id=99,applicant_dept_id=9 WHERE id=100");
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(201,'P201','不可见项目',8,8,1)");
        jdbc.update("INSERT INTO project_plan_purchase_item(id,plan_approval_id,material_id,owner_type,project_id,material_name,unit,qty,unit_price,tenant_id) VALUES(104,100,21,'PROJECT',201,'物料乙','件',5,1.11,1)");
        String schema=read("db/schema.sql").replace("`", "");
        for(String table:Arrays.asList("project_product_inbound_item","project_product_inbound","project_process_handover_review")) {
            assertTrue(verified); jdbc.execute("DROP TABLE IF EXISTS "+table); jdbc.execute(tableDdl(schema,table));
        }
        session.getConfiguration().addMapper(ProjectInboundQueryMapper.class);
        session.getConfiguration().addMapper(cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper.class);
        session.getConfiguration().addMapper(PermissionFactsMapper.class);
        plans=session.getMapper(ProjectPlanApprovalMapper.class); facts=session.getMapper(PermissionFactsMapper.class);
        ProjectResponseNameAssembler names=new ProjectResponseNameAssembler(); set(names,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));
        ProjectInboundQueryService query=new ProjectInboundQueryService(); set(query,"mapper",session.getMapper(ProjectInboundQueryMapper.class)); set(query,"nameAssembler",names);
        context=new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("ss",new SecurityFrameworkServiceImpl(permissions));
        context.getBeanFactory().registerSingleton("purchaseInboundService",service);
        context.getBeanFactory().registerSingleton("companySourceService",org.springframework.test.util.ReflectionTestUtils.getField(target,"companySourceService"));
        context.getBeanFactory().registerSingleton("inboundQueryService",query);
        session.getConfiguration().addMapper(ProjectPurchaseInboundDetailQueryMapper.class);
        ProjectPurchaseInboundDetailQueryService detail=new ProjectPurchaseInboundDetailQueryService();
        set(detail,"inboundService",service);set(detail,"mapper",session.getMapper(ProjectPurchaseInboundDetailQueryMapper.class));
        set(detail,"adminUserApi",mock(AdminUserApi.class));
        context.getBeanFactory().registerSingleton("detailQueryService",proxy(detail));
        context.register(Security.class,ProjectPurchaseInboundController.class,ProjectInboundQueryController.class); context.refresh();
        controller=context.getBean(ProjectPurchaseInboundController.class); union=context.getBean(ProjectInboundQueryController.class);
    }

    void scope(String name) {
        scope=new DeptDataPermissionRespDTO().setAll(false).setSelf("self".equals(name))
                .setDeptIds("dept".equals(name)?Collections.singleton(7L):Collections.emptySet()); login(1L);
    }
    void grant(String... values) { grants.clear(); for(String value:values)grants.add(PREFIX+value); }
    void seedPurchase(long id, Long project, long plan, long source, long tenant) {
        jdbc.update("INSERT INTO project_purchase_inbound(id,inbound_no,plan_approval_id,plan_no,project_id,inbound_date,total_qty,status,create_time,tenant_id) VALUES(?, ?, ?, 'CG-100', ?, '2026-10-27', 3, 'draft','2026-10-27 10:00:00',?)",id,"RK-"+id,plan,project,tenant);
        jdbc.update("INSERT INTO project_purchase_inbound_item(id,inbound_id,plan_item_id,material_id,warehouse_id,warehouse_code,warehouse_name,material_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,?,20,11,'A','甲仓','物料甲','件',3,2.35,7.05,?)",id,id,source,tenant);
    }
    void seedAcceptance(long id,long project) {
        jdbc.update("INSERT INTO project_product_inbound(id,inbound_no,project_id,inbound_date,total_qty,status,create_time,tenant_id) VALUES(?, ?, ?, '2026-10-27',2,'draft','2026-10-27 10:00:00',1)",id,"YS-"+id,project);
        jdbc.update("INSERT INTO project_product_inbound_item(id,inbound_id,acceptance_record_id,material_id,warehouse_id,warehouse_code,warehouse_name,product_name,unit,qty,unit_price,amount,tenant_id) VALUES(?,?,800,20,11,'A','甲仓','产品','件',2,1,2,1)",id,id);
    }
    PageResult<ProjectPurchaseInboundCompanySourceRespVO> choices(int pageNo,int pageSize,String no) {
        ProjectPurchaseInboundCompanySourcePageReqVO req=new ProjectPurchaseInboundCompanySourcePageReqVO();
        req.setPageNo(pageNo); req.setPageSize(pageSize); req.setPlanNo(no);
        return controller.companySourcePage(req).getData();
    }
    List<ProjectPurchasePlanProjectRespVO> groups(long id,String owner) {
        return controller.planProjects(id,owner).getData();
    }
    @AfterEach void closeContext(){ if(context!=null)context.close(); }
    @Configuration @EnableGlobalMethodSecurity(prePostEnabled=true,proxyTargetClass=true) static class Security { }
    interface PermissionFactsMapper {
        @Select("SELECT id FROM project_stock_ledger ORDER BY id") List<Long> ledgerIds();
        @Select("SELECT id FROM project_process_handover_review ORDER BY id") List<Long> handoverIds();
    }
}
