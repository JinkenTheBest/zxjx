package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionSaveReqVO;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warehouse.ProjectWarehouseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.approval.*;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.material.*;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import cn.iocoder.yudao.module.project.service.warehouse.ProjectWarehouseServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.*;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 真实MySQL/项目/领料/仓库Mapper、租户和部门插件、Spring事务；BPM、名称、索引、日志、事件为替身。 */
public abstract class ProjectMaterialRequisitionOwnershipMySqlSupport {
    static final String DATABASE="ph2_032_requisition_contract";
    static final String CONTAINER="ph2-032-requisition-contract-mysql-20261028";
    JdbcTemplate jdbc;
    ProjectMaterialRequisitionService service;
    ProjectMaterialRequisitionMapper headers;
    ProjectMaterialRequisitionResponseAssembler responses;
    ProjectPlanApprovalGateService gate;
    BpmProcessInstanceApi bpm;
    ProjectCustomIndexService index;
    ProjectOperationLogService logs;
    ApplicationEventPublisher events;
    PermissionCommonApi permissions;
    boolean verified;
    static final ObjectMapper JSON=new ObjectMapper().registerModule(new JavaTimeModule()).configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);

    public static void verifyIdentity() throws Exception {
        assertEquals("desktop-linux",docker("context","show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",docker("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"));
        String[] identity=docker("--context","desktop-linux","inspect",CONTAINER,"--format","{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}").split("\\|",-1);
        assertEquals(5,identity.length);assertEquals("/"+CONTAINER,identity[0]);
        assertEquals("PH2-032",JSON.readTree(identity[1]).path("codex.task").asText());
        assertEquals("requisition-contract-test",JSON.readTree(identity[1]).path("purpose").asText());
        JsonNode ports=JSON.readTree(identity[2]).path("3306/tcp");assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText());assertEquals("13344",ports.get(0).path("HostPort").asText());
        assertEquals("true",identity[3]);for(JsonNode mount:JSON.readTree(identity[4]))assertNotEquals("bind",mount.path("Type").asText());
    }
    static String docker(String... args) throws Exception {
        List<String> command=new ArrayList<>();command.add("docker");Collections.addAll(command,args);
        Process process=new ProcessBuilder(command).redirectErrorStream(true).start();
        java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[4096];int size;
        while((size=process.getInputStream().read(bytes))!=-1)output.write(bytes,0,size);
        assertTrue(process.waitFor(30,TimeUnit.SECONDS));String result=new String(output.toByteArray(),StandardCharsets.UTF_8).trim();
        assertEquals(0,process.exitValue(),result);return result;
    }
    @BeforeEach void setup() throws Exception {
        verifyIdentity();
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13344/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));verified=true;
        jdbc.execute("DROP TRIGGER IF EXISTS ph2032_fail_second_item");
        for(String table:Arrays.asList("project_material_requisition_item","project_material_requisition","project_stock_ledger","project_stock_balance","project_material","project_warehouse","project_base"))jdbc.execute("DELETE FROM "+table);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(200,'P200','原项目',99,99,1),(300,'P300','他租户',99,99,2)");
        jdbc.update("INSERT INTO project_warehouse(id,code,name,status,tenant_id) VALUES(11,'A','甲仓',0,1),(12,'B','乙仓',0,1)");
        jdbc.update("INSERT INTO project_material(id,material_code,material_name,unit,current_stock,available_stock,reference_price,tenant_id) VALUES(20,'M20','材料','件',30,30,2.35,1)");
        jdbc.update("INSERT INTO project_stock_balance(material_id,project_id,warehouse_code,warehouse_name,current_qty,available_qty,unit,tenant_id) VALUES(20,0,'A','甲仓',30,30,'件',1)");
        login(1L,7L); permissions=mock(PermissionCommonApi.class);restrictDepartments(8L);
        MybatisConfiguration config=new MybatisConfiguration();config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig();global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        global.setMetaObjectHandler(new cn.iocoder.yudao.framework.mybatis.core.handler.DefaultDBFieldHandler());
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> mapper:Arrays.asList(ProjectMaterialRequisitionMapper.class,ProjectMaterialRequisitionItemMapper.class,ProjectMaterialMapper.class,ProjectStockLedgerMapper.class,ProjectBaseMapper.class,ProjectWarehouseMapper.class))config.addMapper(mapper);
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions),departments)));
        plugin.addInnerInterceptor(new PaginationInnerInterceptor());
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean();factory.setDataSource(ds);factory.setConfiguration(config);factory.setGlobalConfig(global);factory.setPlugins(plugin);
        SqlSessionTemplate session=new SqlSessionTemplate(factory.getObject());headers=session.getMapper(ProjectMaterialRequisitionMapper.class);
        ProjectWarehouseServiceImpl warehouse=new ProjectWarehouseServiceImpl();set(warehouse,"warehouseMapper",session.getMapper(ProjectWarehouseMapper.class));
        ProjectMaterialRequisitionStockService stock=new ProjectMaterialRequisitionStockService();set(stock,"warehouseService",warehouse);
        ProjectMaterialRequisitionServiceImpl target=new ProjectMaterialRequisitionServiceImpl();
        set(target,"projectMaterialRequisitionMapper",headers);set(target,"projectMaterialRequisitionItemMapper",session.getMapper(ProjectMaterialRequisitionItemMapper.class));
        set(target,"projectMaterialMapper",session.getMapper(ProjectMaterialMapper.class));
        if(org.springframework.util.ReflectionUtils.findField(target.getClass(),"projectBaseMapper")!=null)set(target,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));
        if(org.springframework.util.ReflectionUtils.findField(target.getClass(),"ownershipPolicy")!=null){
            Object policy=Class.forName("cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionOwnershipPolicy").newInstance();
            set(policy,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));set(target,"ownershipPolicy",policy);
        }
        gate=mock(ProjectPlanApprovalGateService.class);
        if(org.springframework.util.ReflectionUtils.findField(target.getClass(),"projectPlanApprovalGateService")!=null)set(target,"projectPlanApprovalGateService",gate);
        set(target,"warehouseService",warehouse);set(target,"requisitionStockService",stock);set(target,"applicationActionPolicy",new ProjectApplicationActionPolicy());
        bpm=mock(BpmProcessInstanceApi.class);when(bpm.createProcessInstance(anyLong(),any())).thenReturn("process-032");set(target,"processInstanceApi",bpm);
        ProjectApplicationProcessConfigService configs=mock(ProjectApplicationProcessConfigService.class);when(configs.getMaterialRequisitionProcessKey()).thenReturn("material-flow");set(target,"projectApplicationProcessConfigService",configs);
        index=mock(ProjectCustomIndexService.class);logs=mock(ProjectOperationLogService.class);events=mock(ApplicationEventPublisher.class);
        set(target,"projectCustomIndexService",index);set(target,"projectOperationLogService",logs);set(target,"applicationEventPublisher",events);
        ProxyFactory proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(ds),new AnnotationTransactionAttributeSource()));
        service=(ProjectMaterialRequisitionService)proxy.getProxy();assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(service));
        responses=new ProjectMaterialRequisitionResponseAssembler();set(responses,"itemMapper",session.getMapper(ProjectMaterialRequisitionItemMapper.class));
        set(responses,"materialMapper",session.getMapper(ProjectMaterialMapper.class));set(responses,"applicationResponseAssembler",mock(ProjectApplicationResponseAssembler.class));
    }
    @AfterEach void finish(){try{if(verified)jdbc.execute("DROP TRIGGER IF EXISTS ph2032_fail_second_item");}finally{TenantContextHolder.clear();SecurityContextHolder.clearContext();}}
    static void set(Object target,String field,Object value){ReflectionTestUtils.setField(target,field,value);}
    void login(long tenant,long user){TenantContextHolder.setTenantId(tenant);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));}
    void restrictDepartments(long department){
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(false).setDeptIds(Collections.singleton(department)));
        // 权限DTO按LoginUser缓存；切换测试范围时建立同租户、同用户的新会话。
        LoginUser current=(LoginUser)SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        login(TenantContextHolder.getTenantId(),current.getId());
    }
    ProjectMaterialRequisitionSaveReqVO request(String owner,Long project){
        Map<String,Object> values=new HashMap<>();values.put("ownerType",owner);ProjectMaterialRequisitionSaveReqVO req=JSON.convertValue(values,ProjectMaterialRequisitionSaveReqVO.class);
        req.setProjectId(project);req.setRequisitionNo("LL-"+UUID.randomUUID());req.setApplicantUserId(7L);req.setApplicantDeptId(8L);req.setReason("归属验证");
        ProjectMaterialRequisitionSaveReqVO.Item item=new ProjectMaterialRequisitionSaveReqVO.Item();item.setWarehouseId(11L);item.setMaterialId(20L);item.setQty(new BigDecimal("3"));req.setItems(Collections.singletonList(item));return req;
    }
    long create(String owner,Long project){return service.createMaterialRequisition(7L,8L,request(owner,project));}
    int count(String table){return jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
    List<Map<String,Object>> rows(String table){return jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id");}
}
