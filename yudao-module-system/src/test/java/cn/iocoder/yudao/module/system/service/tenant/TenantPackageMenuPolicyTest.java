package cn.iocoder.yudao.module.system.service.tenant;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantPackageDO;
import cn.iocoder.yudao.module.system.dal.mysql.tenant.TenantPackageMapper;
import cn.iocoder.yudao.module.system.service.permission.MenuServiceImpl;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Import({TenantPackageServiceImpl.class, MenuServiceImpl.class})
public class TenantPackageMenuPolicyTest extends BaseDbUnitTest {

    @Resource
    private TenantPackageServiceImpl tenantPackageService;

    @Resource
    private TenantPackageMapper tenantPackageMapper;

    @Resource
    private cn.iocoder.yudao.module.system.dal.mysql.permission.MenuMapper menuMapper;

    @MockBean
    private TenantService tenantService;

    @MockBean
    private PermissionService permissionService;

    @Test
    public void testCreateTenantPackage_enforcesActiveProjectTreeAndExcludesPlatformTrees() {
        insertPolicyMenus();

        cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO reqVO =
                new cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO()
                        .setName("policy-test")
                        .setStatus(CommonStatusEnum.ENABLE.getStatus())
                        .setMenuIds(new HashSet<>(Arrays.asList(1139L, 1226L)));

        Long packageId = tenantPackageService.createTenantPackage(reqVO);

        TenantPackageDO saved = tenantPackageMapper.selectById(packageId);
        assertEquals(asSet(7800L, 7801L, 7802L), saved.getMenuIds());
    }

    @Test
    public void testUpdateTenantPackage_enforcesActiveProjectTreeAndExcludesPlatformTrees() {
        insertPolicyMenus();
        TenantPackageDO tenantPackage = randomPojo(TenantPackageDO.class,
                packageDO -> packageDO.setMenuIds(new HashSet<>(Arrays.asList(7801L, 1139L, 1226L))));
        tenantPackageMapper.insert(tenantPackage);

        cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO reqVO =
                new cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO()
                        .setId(tenantPackage.getId())
                        .setName(tenantPackage.getName())
                        .setStatus(tenantPackage.getStatus())
                        .setMenuIds(new HashSet<>(Arrays.asList(1139L, 1226L)));

        tenantPackageService.updateTenantPackage(reqVO);

        TenantPackageDO saved = tenantPackageMapper.selectById(tenantPackage.getId());
        assertEquals(asSet(7800L, 7801L, 7802L), saved.getMenuIds());
    }

    private void insertPolicyMenus() {
        insertMenu(7800L, 0L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(7801L, 7800L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(7802L, 7801L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(7803L, 7800L, CommonStatusEnum.DISABLE.getStatus(), false);
        insertMenu(7804L, 7803L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(1138L, 0L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(1139L, 1138L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(1225L, 0L, CommonStatusEnum.ENABLE.getStatus(), false);
        insertMenu(1226L, 1225L, CommonStatusEnum.ENABLE.getStatus(), false);
    }

    private void insertMenu(Long id, Long parentId, Integer status, boolean deleted) {
        menuMapper.insert(randomPojo(MenuDO.class, menu -> menu.setId(id).setParentId(parentId)
                .setStatus(status).setDeleted(deleted)));
    }
}
