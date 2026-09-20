package cn.iocoder.yudao.module.system.service.tenant;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackagePageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.packages.TenantPackageSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantPackageDO;
import cn.iocoder.yudao.module.system.dal.mysql.tenant.TenantPackageMapper;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.MenuDO;
import cn.iocoder.yudao.module.system.service.permission.MenuService;
import com.baomidou.dynamic.datasource.annotation.DSTransactional;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;

/**
 * 租户套餐 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TenantPackageServiceImpl implements TenantPackageService {

    private static final Long PROJECT_MENU_ROOT_ID = 7800L;
    private static final Set<Long> PLATFORM_MENU_ROOT_IDS = CollUtil.newHashSet(1138L, 1225L);

    @Resource
    private TenantPackageMapper tenantPackageMapper;

    @Resource
    private MenuService menuService;

    @Resource
    @Lazy // 避免循环依赖的报错
    private TenantService tenantService;

    @Override
    public Long createTenantPackage(TenantPackageSaveReqVO createReqVO) {
        // 校验套餐名是否重复
        validateTenantPackageNameUnique(null, createReqVO.getName());
        // 插入
        TenantPackageDO tenantPackage = BeanUtils.toBean(createReqVO, TenantPackageDO.class);
        tenantPackage.setMenuIds(normalizeMenuIds(tenantPackage.getMenuIds()));
        tenantPackageMapper.insert(tenantPackage);
        // 返回
        return tenantPackage.getId();
    }

    @Override
    @DSTransactional // 多数据源，使用 @DSTransactional 保证本地事务，以及数据源的切换
    public void updateTenantPackage(TenantPackageSaveReqVO updateReqVO) {
        // 校验存在
        TenantPackageDO tenantPackage = validateTenantPackageExists(updateReqVO.getId());
        // 校验套餐名是否重复
        validateTenantPackageNameUnique(updateReqVO.getId(), updateReqVO.getName());
        // 更新
        TenantPackageDO updateObj = BeanUtils.toBean(updateReqVO, TenantPackageDO.class);
        updateObj.setMenuIds(normalizeMenuIds(updateObj.getMenuIds()));
        tenantPackageMapper.updateById(updateObj);
        // 如果菜单发生变化，则修改每个租户的菜单
        if (!Objects.equals(tenantPackage.getMenuIds(), updateObj.getMenuIds())) {
            List<TenantDO> tenants = tenantService.getTenantListByPackageId(tenantPackage.getId());
            tenants.forEach(tenant -> tenantService.updateTenantRoleMenu(tenant.getId(), updateObj.getMenuIds()));
        }
    }

    @Override
    public void deleteTenantPackage(Long id) {
        // 校验存在
        validateTenantPackageExists(id);
        // 校验正在使用
        validateTenantUsed(id);
        // 删除
        tenantPackageMapper.deleteById(id);
    }

    @Override
    public void deleteTenantPackageList(List<Long> ids) {
        // 1. 校验是否有租户正在使用该套餐
        for (Long id : ids) {
            if (tenantService.getTenantCountByPackageId(id) > 0) {
                throw exception(TENANT_PACKAGE_USED);
            }
        }

        // 2. 批量删除
        tenantPackageMapper.deleteByIds(ids);
    }

    private TenantPackageDO validateTenantPackageExists(Long id) {
        TenantPackageDO tenantPackage = tenantPackageMapper.selectById(id);
        if (tenantPackage == null) {
            throw exception(TENANT_PACKAGE_NOT_EXISTS);
        }
        return tenantPackage;
    }

    private void validateTenantUsed(Long id) {
        if (tenantService.getTenantCountByPackageId(id) > 0) {
            throw exception(TENANT_PACKAGE_USED);
        }
    }

    @Override
    public TenantPackageDO getTenantPackage(Long id) {
        return normalizeTenantPackage(tenantPackageMapper.selectById(id));
    }

    @Override
    public PageResult<TenantPackageDO> getTenantPackagePage(TenantPackagePageReqVO pageReqVO) {
        PageResult<TenantPackageDO> pageResult = tenantPackageMapper.selectPage(pageReqVO);
        pageResult.getList().forEach(this::normalizeTenantPackage);
        return pageResult;
    }

    @Override
    public TenantPackageDO validTenantPackage(Long id) {
        TenantPackageDO tenantPackage = tenantPackageMapper.selectById(id);
        if (tenantPackage == null) {
            throw exception(TENANT_PACKAGE_NOT_EXISTS);
        }
        if (tenantPackage.getStatus().equals(CommonStatusEnum.DISABLE.getStatus())) {
            throw exception(TENANT_PACKAGE_DISABLE, tenantPackage.getName());
        }
        return normalizeTenantPackage(tenantPackage);
    }

    @Override
    public List<TenantPackageDO> getTenantPackageListByStatus(Integer status) {
        List<TenantPackageDO> packages = tenantPackageMapper.selectListByStatus(status);
        packages.forEach(this::normalizeTenantPackage);
        return packages;
    }

    private TenantPackageDO normalizeTenantPackage(TenantPackageDO tenantPackage) {
        if (tenantPackage == null || Objects.equals(tenantPackage.getId(), TenantDO.PACKAGE_ID_SYSTEM)) {
            return tenantPackage;
        }
        tenantPackage.setMenuIds(normalizeMenuIds(tenantPackage.getMenuIds()));
        return tenantPackage;
    }

    private Set<Long> normalizeMenuIds(Set<Long> requestedMenuIds) {
        List<MenuDO> menus = menuService.getMenuList();
        if (CollUtil.isEmpty(menus)) {
            return new HashSet<>(CollUtil.emptyIfNull(requestedMenuIds));
        }
        List<MenuDO> activeMenus = menuService.filterDisableMenus(menus);
        Map<Long, MenuDO> menuMap = new HashMap<>();
        activeMenus.forEach(menu -> menuMap.put(menu.getId(), menu));

        Set<Long> normalized = new HashSet<>(CollUtil.emptyIfNull(requestedMenuIds));
        normalized.retainAll(menuMap.keySet());
        normalized.addAll(collectTreeIds(menuMap, PROJECT_MENU_ROOT_ID));
        Set<Long> platformMenuIds = new HashSet<>();
        PLATFORM_MENU_ROOT_IDS.forEach(rootId -> platformMenuIds.addAll(collectTreeIds(menuMap, rootId)));
        normalized.removeAll(platformMenuIds);
        return normalized;
    }

    private Set<Long> collectTreeIds(Map<Long, MenuDO> menuMap, Long rootId) {
        if (!menuMap.containsKey(rootId)) {
            return Collections.emptySet();
        }
        Map<Long, Set<Long>> children = new HashMap<>();
        menuMap.values().forEach(menu -> children.computeIfAbsent(menu.getParentId(), ignored -> new HashSet<>())
                .add(menu.getId()));
        Set<Long> treeIds = new HashSet<>();
        Queue<Long> pending = new ArrayDeque<>();
        pending.add(rootId);
        while (!pending.isEmpty()) {
            Long currentId = pending.remove();
            if (!treeIds.add(currentId)) {
                continue;
            }
            pending.addAll(children.getOrDefault(currentId, Collections.emptySet()));
        }
        return treeIds;
    }


    @VisibleForTesting
    void validateTenantPackageNameUnique(Long id, String name) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        TenantPackageDO tenantPackage = tenantPackageMapper.selectByName(name);
        if (tenantPackage == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的用户
        if (id == null) {
            throw exception(TENANT_PACKAGE_NAME_DUPLICATE);
        }
        if (!tenantPackage.getId().equals(id)) {
            throw exception(TENANT_PACKAGE_NAME_DUPLICATE);
        }
    }

}
