package cn.iocoder.yudao.module.system.integration;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.tenant.TenantSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2ClientDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantPackageDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.tenant.TenantMapper;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2ClientService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenServiceImpl;
import cn.iocoder.yudao.module.system.service.permission.MenuService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import cn.iocoder.yudao.module.system.service.tenant.TenantServiceImpl;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.MockedStatic;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@Import({TenantServiceImpl.class, OAuth2TokenServiceImpl.class,
        cn.iocoder.yudao.module.system.dal.redis.oauth2.OAuth2AccessTokenRedisDAO.class})
@SqlMergeMode(SqlMergeMode.MergeMode.OVERRIDE)
@Sql(scripts = "/sql/clean-mysql.sql", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
@EnabledIfEnvironmentVariable(named = "HANDOVER_JDBC_URL",
        matches = "jdbc:mysql://host\\.docker\\.internal:[0-9]+/ruoyi-vue-pro\\?.*")
class TenantLifecycleMySqlIT extends BaseDbAndRedisUnitTest {

    private static final Long TARGET_TENANT_ID = 910001L;
    private static final Long OTHER_TENANT_ID = 910002L;

    @Resource
    private TenantService tenantService;
    @Resource
    private TenantMapper tenantMapper;
    @Resource
    private OAuth2TokenService oauth2TokenService;

    @MockBean
    private TenantPackageService tenantPackageService;
    @MockBean
    private OAuth2ClientService oauth2ClientService;
    @MockBean
    private AdminUserService adminUserService;
    @MockBean
    private RoleService roleService;
    @MockBean
    private MenuService menuService;
    @MockBean
    private PermissionService permissionService;

    @BeforeEach
    void setUp() {
        TenantContextHolder.clear();
        OAuth2ClientDO client = new OAuth2ClientDO().setClientId("default")
                .setAccessTokenValiditySeconds(600).setRefreshTokenValiditySeconds(3600);
        when(oauth2ClientService.validOAuthClientFromCache(eq("default"))).thenReturn(client);
        when(adminUserService.getUser(any())).thenReturn(new AdminUserDO()
                .setNickname("tenant-user").setDeptId(1L));
        when(tenantPackageService.validTenantPackage(any())).thenReturn(
                new TenantPackageDO().setMenuIds(Collections.emptySet()));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void disableRevokeAndReenableRequiresNewLogin() {
        TenantDO targetTenant = new TenantDO();
        targetTenant.setId(TARGET_TENANT_ID).setName("target-tenant").setContactName("target-contact")
                .setPackageId(100L).setExpireTime(LocalDateTime.now().plusDays(1))
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setAccountCount(0)
                .setCreator("it").setUpdater("it");
        tenantMapper.insert(targetTenant);
        TenantDO otherTenant = new TenantDO();
        otherTenant.setId(OTHER_TENANT_ID).setName("other-tenant").setContactName("other-contact")
                .setPackageId(100L).setExpireTime(LocalDateTime.now().plusDays(1))
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setAccountCount(0)
                .setCreator("it").setUpdater("it");
        tenantMapper.insert(otherTenant);

        OAuth2AccessTokenDO targetTokenOne = createToken(TARGET_TENANT_ID, 1001L);
        OAuth2AccessTokenDO targetTokenTwo = createToken(TARGET_TENANT_ID, 1002L);
        OAuth2AccessTokenDO otherToken = createToken(OTHER_TENANT_ID, 2001L);

        updateTenantStatus(TARGET_TENANT_ID, CommonStatusEnum.DISABLE.getStatus());

        assertThrows(ServiceException.class, () -> oauth2TokenService.checkAccessToken(targetTokenOne.getAccessToken()));
        assertThrows(ServiceException.class, () -> oauth2TokenService.checkAccessToken(targetTokenTwo.getAccessToken()));
        assertThrows(ServiceException.class, () -> oauth2TokenService.refreshAccessToken(
                targetTokenOne.getRefreshToken(), "default"));
        assertEquals(otherToken.getAccessToken(), oauth2TokenService
                .checkAccessToken(otherToken.getAccessToken()).getAccessToken());

        updateTenantStatus(TARGET_TENANT_ID, CommonStatusEnum.ENABLE.getStatus());
        assertThrows(ServiceException.class, () -> oauth2TokenService.checkAccessToken(targetTokenOne.getAccessToken()));

        OAuth2AccessTokenDO newToken = createToken(TARGET_TENANT_ID, 1001L);
        assertEquals(newToken.getAccessToken(), oauth2TokenService
                .checkAccessToken(newToken.getAccessToken()).getAccessToken());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), tenantMapper.selectById(TARGET_TENANT_ID).getStatus());
    }

    @Test
    void createTenantContactNameBoundaryUsesRealMysql() {
        try (MockedStatic<SecurityFrameworkUtils> securityFrameworkUtilsMock
                     = mockStatic(SecurityFrameworkUtils.class)) {
            securityFrameworkUtilsMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            when(roleService.createRole(any(), any(Integer.class))).thenReturn(920001L);
            when(adminUserService.createUser(any())).thenReturn(920002L);

            long countBefore = tenantMapper.selectCount();
            TenantSaveReqVO validReq = createTenantRequest("mysql-contact-valid", repeat('a', 30));
            Long tenantId = tenantService.createTenant(validReq);

            assertNotNull(tenantId);
            assertEquals(30, tenantMapper.selectById(tenantId).getContactName().length());
            assertEquals(countBefore + 1, tenantMapper.selectCount());

            TenantSaveReqVO invalidReq = createTenantRequest("mysql-contact-invalid", repeat('b', 31));
            assertThrows(ServiceException.class, () -> tenantService.createTenant(invalidReq));

            assertNull(tenantMapper.selectByName("mysql-contact-invalid"));
            assertEquals(countBefore + 1, tenantMapper.selectCount());
        }
    }

    private TenantSaveReqVO createTenantRequest(String name, String contactName) {
        return new TenantSaveReqVO().setName(name).setContactName(contactName)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPackageId(100L)
                .setExpireTime(LocalDateTime.now().plusDays(1)).setAccountCount(1)
                .setUsername(name.replace('-', 'a')).setPassword("pass1");
    }

    private String repeat(char value, int count) {
        return String.join("", Collections.nCopies(count, String.valueOf(value)));
    }

    private OAuth2AccessTokenDO createToken(Long tenantId, Long userId) {
        TenantContextHolder.setTenantId(tenantId);
        return oauth2TokenService.createAccessToken(userId, UserTypeEnum.ADMIN.getValue(), "default", null);
    }

    private void updateTenantStatus(Long tenantId, Integer status) {
        TenantDO tenant = tenantMapper.selectById(tenantId);
        TenantSaveReqVO reqVO = new TenantSaveReqVO().setId(tenantId).setName(tenant.getName())
                .setContactName(tenant.getContactName()).setPackageId(tenant.getPackageId()).setStatus(status).setExpireTime(
                        LocalDateTime.now().plusDays(1));
        tenantService.updateTenant(reqVO);
    }

}
