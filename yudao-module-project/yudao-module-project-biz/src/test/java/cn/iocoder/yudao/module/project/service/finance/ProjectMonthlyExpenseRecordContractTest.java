package cn.iocoder.yudao.module.project.service.finance;

import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.ProjectCompanyCostRespVO;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.ProjectMonthlyExpenseController;
import cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.vo.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 月费入口独立授权；PH2-048 来源查询不授予原单权限或增加成本写入口。 */
class ProjectMonthlyExpenseRecordContractTest {
    private static final Long GROUP_ID=9007199254740993L;
    private static final Long RECORD_ID=9007199254740995L;
    private static final String[] SOURCE_FIELDS={"sourceDocumentNo","sourceExpenseMonth","sourceExpenseType"};
    private AnnotationConfigApplicationContext context;
    private PermissionCommonApi permissions;
    private ProjectMonthlyExpenseService service;
    private ProjectMonthlyExpenseQueryService query;
    private ProjectMonthlyExpenseController controller;

    @BeforeEach void setup() {
        permissions=mock(PermissionCommonApi.class);
        service=mock(ProjectMonthlyExpenseService.class);query=mock(ProjectMonthlyExpenseQueryService.class);
        // 边界替身直接注册，避免 Spring 对 mock 类继承的 @Resource 再做依赖注入。
        context=new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("service",service);
        context.getBeanFactory().registerSingleton("query",query);
        context.getBeanFactory().registerSingleton("ss",new SecurityFrameworkServiceImpl(permissions));
        context.register(Security.class,ProjectMonthlyExpenseController.class);context.refresh();
        controller=context.getBean(ProjectMonthlyExpenseController.class);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(30L).setTenantId(1L).setVisitTenantId(1L)
                        .setUserType(UserTypeEnum.ADMIN.getValue()),null,Collections.emptyList()));
    }
    @AfterEach void cleanup() {
        SecurityContextHolder.clearContext();
        if(context!=null)context.close();
    }

    @Test void monthlyExpenseApiRequiresDedicatedPermissionsAndDoesNotExposeDeletion() {
        Class<?> type=assertDoesNotThrow(() -> Class.forName(
                "cn.iocoder.yudao.module.project.controller.admin.finance.monthlyexpense.ProjectMonthlyExpenseController"),
                "月度费用待确认记录入口尚未实现");
        assertEquals("/project/monthly-expense",type.getAnnotation(RequestMapping.class).value()[0]);
        Map<String,String> expected=new LinkedHashMap<>();
        expected.put("/create","create");expected.put("/update","update");expected.put("/confirm","confirm");
        expected.put("/page","query");expected.put("/get","query");expected.put("/history-page","query");
        expected.put("/group-get","query");
        Map<String,String> actual=new LinkedHashMap<>();
        for(Method method:type.getDeclaredMethods()) {
            String route=null;
            if(method.isAnnotationPresent(GetMapping.class)) route=method.getAnnotation(GetMapping.class).value()[0];
            if(method.isAnnotationPresent(PostMapping.class)) route=method.getAnnotation(PostMapping.class).value()[0];
            if(method.isAnnotationPresent(PutMapping.class)) route=method.getAnnotation(PutMapping.class).value()[0];
            if(route==null) continue;
            assertNotNull(method.getAnnotation(PreAuthorize.class),"月费入口必须独立授权");
            actual.put(route,method.getAnnotation(PreAuthorize.class).value());
        }
        assertEquals(expected.keySet(),actual.keySet(),"月费不应暴露删除或作废入口");
        expected.forEach((route,permission)->assertEquals(
                "@ss.hasPermission('project:monthly-expense:"+permission+"')",actual.get(route)));
    }

    @Test void groupEndpointUsesGroupIdAndExistingMonthlyResultContract() {
        Method method=groupMethod(ProjectMonthlyExpenseController.class);
        assertArrayEquals(new String[]{"/group-get"},method.getAnnotation(GetMapping.class).value());
        assertEquals("groupId",method.getParameters()[0].getAnnotation(RequestParam.class).value());
        assertEquals(CommonResult.class,method.getReturnType());
        assertEquals(ProjectMonthlyExpenseDetailRespVO.MonthlyResult.class,
                ((ParameterizedType)method.getGenericReturnType()).getActualTypeArguments()[0]);
        assertEquals(ProjectMonthlyExpenseDetailRespVO.MonthlyResult.class,
                groupMethod(ProjectMonthlyExpenseQueryService.class).getReturnType());
    }

    @Test void companyQueryPermissionCannotReadMonthlyGroupOrReachServices() {
        when(permissions.hasAnyPermissions(30L,"project:company-cost:query")).thenReturn(true);
        Method method=groupMethod(ProjectMonthlyExpenseController.class);
        assertThrows(AccessDeniedException.class,()->invoke(method,controller,GROUP_ID));
        verify(permissions).hasAnyPermissions(30L,"project:monthly-expense:query");
        verifyNoInteractions(query,service);
    }

    @Test void monthlyQueryReadsExactGroupWithoutRecordOrWriteCalls() throws Throwable {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:query")).thenReturn(true);
        ProjectMonthlyExpenseDetailRespVO.MonthlyResult monthly=new ProjectMonthlyExpenseDetailRespVO.MonthlyResult();
        monthly.setGroupId(GROUP_ID.toString());monthly.setExpenseMonth("2026-10");monthly.setExpenseType("manufacturing");
        monthly.setVersion("7");monthly.setConfirmedTotalAmount("1700.00");monthly.setTotalBasis("0.00");
        monthly.setProjectAmount("0.00");monthly.setCompanyAmount("1700.00");monthly.setAllocatedTotal("1700.00");
        monthly.setAllocations(Collections.emptyList());
        Method queryMethod=groupMethod(ProjectMonthlyExpenseQueryService.class);
        invoke(queryMethod,doReturn(monthly).when(query),GROUP_ID);
        CommonResult<?> result=(CommonResult<?>)invoke(groupMethod(ProjectMonthlyExpenseController.class),controller,GROUP_ID);
        assertEquals(Integer.valueOf(0),result.getCode());assertSame(monthly,result.getData());
        JsonNode json=JsonUtils.getObjectMapper().valueToTree(result.getData());
        assertTrue(json.get("groupId").isTextual());assertEquals(GROUP_ID.toString(),json.get("groupId").asText());
        assertEquals("1700.00",json.get("confirmedTotalAmount").asText());
        assertEquals("7",json.get("version").asText());assertTrue(json.get("allocations").isArray());
        assertFalse(json.has("record"));assertFalse(json.has("monthly"));
        invoke(queryMethod,verify(query),GROUP_ID);
        verifyNoMoreInteractions(query);verifyNoInteractions(service);
    }

    @Test void originalRecordAndHistoryRemainSeparateReadContracts() throws Exception {
        when(permissions.hasAnyPermissions(30L,"project:monthly-expense:query")).thenReturn(true);
        ProjectMonthlyExpenseDetailRespVO detail=new ProjectMonthlyExpenseDetailRespVO();
        ProjectMonthlyExpenseRespVO record=new ProjectMonthlyExpenseRespVO();record.setId(RECORD_ID.toString());
        detail.setRecord(record);when(query.get(RECORD_ID)).thenReturn(detail);
        PageParam page=new PageParam();
        PageResult<ProjectMonthlyExpenseHistoryRespVO> history=new PageResult<>(Collections.emptyList(),0L);
        when(query.history(GROUP_ID,page)).thenReturn(history);
        assertSame(detail,controller.get(RECORD_ID).getData());
        assertSame(record,controller.get(RECORD_ID).getData().getRecord());
        assertSame(history,controller.history(GROUP_ID,page).getData());
        Method get=ProjectMonthlyExpenseController.class.getMethod("get",Long.class);
        assertEquals("id",get.getParameters()[0].getAnnotation(RequestParam.class).value());
        Method historyMethod=ProjectMonthlyExpenseController.class.getMethod("history",Long.class,PageParam.class);
        assertEquals("groupId",historyMethod.getParameters()[0].getAnnotation(RequestParam.class).value());
        verify(query,times(2)).get(RECORD_ID);verify(query).history(GROUP_ID,page);
        verifyNoMoreInteractions(query);verifyNoInteractions(service);
    }

    @Test void companyCostResponseKeepsExactTaxAmountsAndNullableSourceReferences() throws Exception {
        Set<String> expected=new HashSet<>(Arrays.asList("id","occurDate","costType","amount","purpose","remark",
                "taxRate","netAmount","effectiveAmount",
                "sourceType","sourceId","sourceDocumentId","operatorUserId","operatorName","createTime",
                "sourceDocumentNo","sourceExpenseMonth","sourceExpenseType"));
        Set<String> actual=Arrays.stream(ProjectCompanyCostRespVO.class.getDeclaredFields())
                .filter(field->!field.isSynthetic() && !Modifier.isStatic(field.getModifiers()))
                .map(Field::getName).collect(Collectors.toSet());
        assertEquals(expected,actual,"公司成本响应包含价税与来源引用字段，不返回原单明细、分摊或历史");
        ProjectCompanyCostRespVO response=new ProjectCompanyCostRespVO();
        response.setSourceType("MANUAL");response.setCostType("自填会务类型");
        response.setAmount(new BigDecimal("9999999999999999.99"));
        response.setTaxRate(new BigDecimal("0.00000001"));
        response.setNetAmount(new BigDecimal("9999999998999999.99010000"));
        response.setEffectiveAmount(response.getNetAmount());
        ObjectMapper mapper=JsonUtils.getObjectMapper().copy().setSerializationInclusion(JsonInclude.Include.NON_NULL);
        JsonNode json=mapper.valueToTree(response);
        for(String name:SOURCE_FIELDS) {
            Field field=sourceField(name);assertEquals(String.class,field.getType());
            assertNotNull(field.getAnnotation(JsonInclude.class),name+"必须明确保留null");
            assertEquals(JsonInclude.Include.ALWAYS,field.getAnnotation(JsonInclude.class).value());
            assertTrue(json.has(name),name+"不能因null被省略");assertTrue(json.get(name).isNull());
        }
        assertTrue(json.get("amount").isTextual());assertEquals("9999999999999999.99",json.get("amount").asText());
        assertTrue(json.get("taxRate").isTextual());assertEquals("0.00000001",json.get("taxRate").asText());
        assertTrue(json.get("netAmount").isTextual());assertEquals("9999999998999999.99010000",json.get("netAmount").asText());
        assertEquals(json.get("netAmount"),json.get("effectiveAmount"));
        assertEquals("自填会务类型",json.get("costType").asText());
    }

    @Test void sourceMetadataSerializesReadableDocumentAndActualMonthType() throws Exception {
        ProjectCompanyCostRespVO response=new ProjectCompanyCostRespVO();
        String[] values={"LL-20261029-0008","2026-10","manufacturing"};
        for(int index=0;index<SOURCE_FIELDS.length;index++) {
            Field field=sourceField(SOURCE_FIELDS[index]);field.setAccessible(true);field.set(response,values[index]);
        }
        JsonNode json=JsonUtils.getObjectMapper().valueToTree(response);
        for(int index=0;index<SOURCE_FIELDS.length;index++) {
            assertTrue(json.get(SOURCE_FIELDS[index]).isTextual());
            assertEquals(values[index],json.get(SOURCE_FIELDS[index]).asText());
        }
    }

    private static Method groupMethod(Class<?> type) {
        return assertDoesNotThrow(()->type.getMethod("getGroup",Long.class),"PH2-048缺少按真实groupId查询入口："+type.getSimpleName());
    }
    private static Field sourceField(String name) {
        return assertDoesNotThrow(()->ProjectCompanyCostRespVO.class.getDeclaredField(name),"PH2-048缺少来源字段："+name);
    }
    private static Object invoke(Method method,Object target,Object... args) throws Throwable {
        try{return method.invoke(target,args);}
        catch(InvocationTargetException failure){throw failure.getCause();}
    }
    @Configuration(proxyBeanMethods=false)
    @EnableMethodSecurity(proxyTargetClass=true)
    static class Security { }
}
