package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.framework.datapermission.core.rule.DataPermissionRuleFactoryImpl;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real service, MySQL, mappers, tenant and department/self interceptors.
 * Only the external permission API response is a fixture; no HTTP, menu or live-service evidence. */
public abstract class ProjectMaterialRequisitionLogMySqlSupport {
    static final String DATABASE="ph2_032_requisition_log", CONTAINER="ph2-032-requisition-log-mysql-20261028";
    static final String OBJECT="project_material_requisition";
    static final List<String> TABLES=Arrays.asList("project_operation_log","project_material_requisition","project_plan_approval","project_base");
    static final ObjectMapper JSON=new ObjectMapper().registerModule(new JavaTimeModule());
    JdbcTemplate jdbc;
    ProjectOperationLogServiceImpl service;
    ProjectOperationLogMapper logs;
    PermissionCommonApi permissions;
    final Trace trace=new Trace();
    public static void verifyIdentity() throws Exception {
        assertEquals("desktop-linux",docker("context","show"));
        assertEquals("npipe:////./pipe/dockerDesktopLinuxEngine",docker("--context","desktop-linux","context","inspect","desktop-linux","--format","{{.Endpoints.docker.Host}}"));
        String[] identity=docker("--context","desktop-linux","inspect",CONTAINER,"--format","{{.Name}}|{{json .Config.Labels}}|{{json .HostConfig.PortBindings}}|{{.State.Running}}|{{json .Mounts}}").split("\\|",-1);
        assertEquals(5,identity.length);assertEquals("/"+CONTAINER,identity[0]);
        assertEquals("PH2-032",JSON.readTree(identity[1]).path("codex.task").asText());
        assertEquals("requisition-log-test",JSON.readTree(identity[1]).path("purpose").asText());
        JsonNode ports=JSON.readTree(identity[2]).path("3306/tcp");assertEquals(1,ports.size());
        assertEquals("127.0.0.1",ports.get(0).path("HostIp").asText());assertEquals("13347",ports.get(0).path("HostPort").asText());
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
        DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:13347/"+DATABASE+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai","root","");
        jdbc=new JdbcTemplate(ds);
        assertEquals(DATABASE,jdbc.queryForObject("SELECT DATABASE()",String.class));
        for(String table:TABLES) jdbc.execute("DELETE FROM "+table);
        jdbc.update("INSERT INTO project_base(id,project_code,project_name,owner_user_id,owner_dept_id,tenant_id) VALUES(100,'P100','可见项目',7,8,1),(200,'P200','不可见项目',99,99,1)");
        requisition(10,null,7,8,1); requisition(11,null,99,8,1); requisition(12,null,7,99,1);
        requisition(13,null,99,99,1); requisition(14,null,7,8,2); requisition(15,null,7,8,1);
        jdbc.update("UPDATE project_material_requisition SET deleted=1 WHERE id=15");
        requisition(20,100L,7,8,1); requisition(21,200L,7,8,1); requisition(22,100L,99,99,1);
        jdbc.update("INSERT INTO project_plan_approval(id,plan_no,project_id,plan_type,applicant_user_id,applicant_dept_id,tenant_id) VALUES(30,'PLAN30',NULL,'purchase',7,8,1),(31,'PLAN31',NULL,'production',7,8,1),(32,'PLAN32',NULL,'purchase',99,99,1)");
        permissions=mock(PermissionCommonApi.class); scope(1,7,false,8L);
        MybatisConfiguration config=new MybatisConfiguration(); config.setMapUnderscoreToCamelCase(true);
        GlobalConfig global=new GlobalConfig(); global.setDbConfig(new GlobalConfig.DbConfig().setIdType(IdType.AUTO));
        com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils.setGlobalConfig(config,global);
        for(Class<?> mapper:Arrays.asList(ProjectMaterialRequisitionMapper.class,ProjectOperationLogMapper.class,ProjectBaseMapper.class,ProjectPlanApprovalMapper.class)) config.addMapper(mapper);
        MybatisPlusInterceptor plugin=new MybatisPlusInterceptor();
        plugin.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties())));
        ProjectDataPermissionConfiguration permissionConfig=new ProjectDataPermissionConfiguration();
        DeptDataPermissionRule departments=new DeptDataPermissionRule(permissions);
        permissionConfig.projectDeptDataPermissionRuleCustomizer().customize(departments);
        new YudaoDataPermissionAutoConfiguration().dataPermissionRuleHandler(plugin,new DataPermissionRuleFactoryImpl(Arrays.asList(permissionConfig.projectResourceDataPermissionRule(permissions),departments)));
        plugin.addInnerInterceptor(new PaginationInnerInterceptor(com.baomidou.mybatisplus.annotation.DbType.MYSQL));
        MybatisSqlSessionFactoryBean factory=new MybatisSqlSessionFactoryBean(); factory.setDataSource(ds); factory.setConfiguration(config); factory.setGlobalConfig(global); factory.setPlugins(plugin,trace);
        SqlSessionTemplate session=new SqlSessionTemplate(factory.getObject());
        service=new ProjectOperationLogServiceImpl(); logs=session.getMapper(ProjectOperationLogMapper.class);
        ReflectionTestUtils.setField(service,"projectOperationLogMapper",logs);
        ReflectionTestUtils.setField(service,"projectMaterialRequisitionMapper",session.getMapper(ProjectMaterialRequisitionMapper.class));
        ReflectionTestUtils.setField(service,"projectBaseMapper",session.getMapper(ProjectBaseMapper.class));
        ReflectionTestUtils.setField(service,"projectPlanApprovalMapper",session.getMapper(ProjectPlanApprovalMapper.class));
        trace.sql.clear();
    }
    @AfterEach void finish(){DataPermissionContextHolder.clear(); TenantContextHolder.clear(); SecurityContextHolder.clearContext();}
    void scope(long tenant,long user,boolean self,Long... departments){
        DataPermissionContextHolder.clear();
        when(permissions.getDeptDataPermission(anyLong())).thenReturn(new DeptDataPermissionRespDTO().setAll(false).setSelf(self).setDeptIds(new HashSet<>(Arrays.asList(departments))));
        TenantContextHolder.setTenantId(tenant);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(user).setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(tenant).setVisitTenantId(tenant),null,Collections.emptyList()));
    }
    void requisition(long id,Long project,long user,long dept,long tenant){
        jdbc.update("INSERT INTO project_material_requisition(id,requisition_no,project_id,applicant_user_id,applicant_dept_id,tenant_id) VALUES(?,?,?,?,?,?)",id,"LL-"+id,project,user,dept,tenant);
    }
    void log(long id,String object,long biz,Long project,long tenant){
        jdbc.update("INSERT INTO project_operation_log(id,object_code,biz_id,project_id,action_type,action_name,operator_user_id,operator_dept_id,operate_time,before_snapshot,after_snapshot,tenant_id) VALUES(?,?,?,?, 'approve','审批通过',99,99,'2026-10-28 15:00:00','{}','{}',?)",id,object,biz,project,tenant);
    }
    ProjectOperationLogPageReqVO request(Long project,String object,long id){
        ProjectOperationLogPageReqVO req=new ProjectOperationLogPageReqVO(); req.setProjectId(project); req.setObjectCode(object); req.setBizId(id); req.setPageNo(1); req.setPageSize(10); return req;
    }
    PageResult<ProjectOperationLogDO> page(Long project,long id){return service.getOperationLogPage(request(project,OBJECT,id));}
    List<Long> ids(PageResult<ProjectOperationLogDO> result){return result.getList().stream().map(ProjectOperationLogDO::getId).collect(Collectors.toList());}
    String snapshot() throws Exception {
        Map<String,Object> result=new LinkedHashMap<>(); for(String table:TABLES) result.put(table,jdbc.queryForList("SELECT * FROM "+table+" ORDER BY id")); return JSON.writeValueAsString(result);
    }
    void deniedBeforeLogs(ProjectOperationLogPageReqVO req,int code) throws Exception {
        String before=snapshot(); trace.sql.clear();
        cn.iocoder.yudao.framework.common.exception.ServiceException error=assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.getOperationLogPage(req));
        assertEquals(code,error.getCode()); assertFalse(trace.sql.stream().anyMatch(s->s.contains("project_operation_log")),trace.sql.toString()); assertEquals(before,snapshot());
    }
    @Intercepts(@Signature(type=StatementHandler.class,method="prepare",args={Connection.class,Integer.class}))
    public static class Trace implements Interceptor {
        final List<String> sql=new ArrayList<>();
        @Override public Object intercept(Invocation inv)throws Throwable {
            sql.add(((StatementHandler)inv.getTarget()).getBoundSql().getSql().toLowerCase(Locale.ROOT).replaceAll("\\s+"," "));
            return inv.proceed();
        }
    }
}
