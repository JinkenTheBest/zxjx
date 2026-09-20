package cn.iocoder.yudao.module.project.service.config;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormConfigRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListConfigRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldPermissionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFormGroupDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldPermissionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFormGroupDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;

@Service
@Validated
public class ProjectConfigReadServiceImpl implements ProjectConfigReadService {

    @Resource
    private ProjectObjectDefMapper objectDefMapper;
    @Resource
    private ProjectFieldDefMapper fieldDefMapper;
    @Resource
    private ProjectFieldPermissionMapper fieldPermissionMapper;
    @Resource
    private ProjectFormDefMapper formDefMapper;
    @Resource
    private ProjectFormGroupDefMapper formGroupDefMapper;
    @Resource
    private ProjectFormFieldDefMapper formFieldDefMapper;
    @Resource
    private ProjectListViewDefMapper listViewDefMapper;
    @Resource
    private ProjectListColumnDefMapper listColumnDefMapper;

    @Override
    public ProjectFormConfigRespVO getFormConfig(String objectCode, String scene) {
        return getFormConfig(objectCode, scene, null, null);
    }

    @Override
    public ProjectFormConfigRespVO getFormConfig(String objectCode, String scene, Long userId, Collection<Long> roleIds) {
        ProjectObjectDefDO objectDef = validateObjectDef(objectCode);
        ProjectFormDefDO formDef = firstFormDef(objectCode, scene);
        List<ProjectFieldDefDO> fields = fieldDefMapper.selectListByObjectCode(objectCode);
        List<ProjectFormGroupDefDO> groups = formGroupDefMapper.selectListByFormId(formDef.getId());
        List<ProjectFormFieldDefDO> formFields = formFieldDefMapper.selectListByFormId(formDef.getId());

        ProjectFormConfigRespVO respVO = new ProjectFormConfigRespVO();
        respVO.setObject(BeanUtils.toBean(objectDef, ProjectFormConfigRespVO.ObjectInfo.class));
        respVO.setForm(BeanUtils.toBean(formDef, ProjectFormConfigRespVO.FormInfo.class));
        respVO.setFields(BeanUtils.toBean(emptyIfNull(fields), ProjectFormConfigRespVO.FieldInfo.class));
        respVO.setGroups(BeanUtils.toBean(emptyIfNull(groups), ProjectFormConfigRespVO.GroupInfo.class));
        respVO.setFormFields(BeanUtils.toBean(emptyIfNull(formFields), ProjectFormConfigRespVO.FormFieldInfo.class));
        applyFormFieldPermissions(respVO, buildPermissionIndex(objectCode, scene, userId, roleIds));
        return respVO;
    }

    @Override
    public ProjectListConfigRespVO getListConfig(String objectCode, String scene) {
        return getListConfig(objectCode, scene, null, null);
    }

    @Override
    public ProjectListConfigRespVO getListConfig(String objectCode, String scene, Long userId, Collection<Long> roleIds) {
        ProjectObjectDefDO objectDef = validateObjectDef(objectCode);
        ProjectListViewDefDO listView = firstListView(objectCode, scene);
        List<ProjectFieldDefDO> fields = fieldDefMapper.selectListByObjectCode(objectCode);
        List<ProjectListColumnDefDO> columns = listColumnDefMapper.selectListByViewId(listView.getId());

        ProjectListConfigRespVO respVO = new ProjectListConfigRespVO();
        respVO.setObject(BeanUtils.toBean(objectDef, ProjectFormConfigRespVO.ObjectInfo.class));
        respVO.setView(BeanUtils.toBean(listView, ProjectListConfigRespVO.ViewInfo.class));
        respVO.setFields(BeanUtils.toBean(emptyIfNull(fields), ProjectFormConfigRespVO.FieldInfo.class));
        respVO.setColumns(BeanUtils.toBean(emptyIfNull(columns), ProjectListConfigRespVO.ColumnInfo.class));
        applyListFieldPermissions(respVO, buildPermissionIndex(objectCode, scene, userId, roleIds));
        return respVO;
    }

    private ProjectObjectDefDO validateObjectDef(String objectCode) {
        ProjectObjectDefDO objectDef = objectDefMapper.selectByObjectCode(objectCode);
        if (objectDef == null) {
            throw exception(OBJECT_DEF_NOT_EXISTS);
        }
        return objectDef;
    }

    private ProjectFormDefDO firstFormDef(String objectCode, String scene) {
        List<ProjectFormDefDO> forms = formDefMapper.selectListByObjectCodeAndScene(objectCode, scene);
        if (CollUtil.isEmpty(forms)) {
            throw exception(FORM_DEF_NOT_EXISTS);
        }
        return forms.get(0);
    }

    private ProjectListViewDefDO firstListView(String objectCode, String scene) {
        List<ProjectListViewDefDO> views = listViewDefMapper.selectListByObjectCodeAndScene(objectCode, scene);
        if (CollUtil.isEmpty(views)) {
            throw exception(LIST_VIEW_NOT_EXISTS);
        }
        return views.get(0);
    }

    private static <T> List<T> emptyIfNull(List<T> list) {
        return list == null ? Collections.emptyList() : list;
    }

    private FieldPermissionIndex buildPermissionIndex(String objectCode, String scene, Long userId,
                                                      Collection<Long> roleIds) {
        Set<Long> roleIdSet = roleIds == null ? Collections.emptySet() : new HashSet<>(roleIds);
        if (userId == null && roleIdSet.isEmpty()) {
            return FieldPermissionIndex.empty();
        }
        List<ProjectFieldPermissionDO> permissions = fieldPermissionMapper.selectListByObjectCodeAndScene(objectCode, scene);
        if (CollUtil.isEmpty(permissions)) {
            return FieldPermissionIndex.empty();
        }
        FieldPermissionIndex permissionIndex = FieldPermissionIndex.empty();
        for (ProjectFieldPermissionDO permission : permissions) {
            if (permission.getFieldCode() == null) {
                continue;
            }
            if (userId != null && userId.equals(permission.getUserId())) {
                permissionIndex.mergeUserPermission(permission);
            } else if (permission.getRoleId() != null && roleIdSet.contains(permission.getRoleId())) {
                permissionIndex.mergeRolePermission(permission);
            }
        }
        return permissionIndex;
    }

    private void applyFormFieldPermissions(ProjectFormConfigRespVO respVO, FieldPermissionIndex permissionIndex) {
        if (permissionIndex.isEmpty()) {
            return;
        }
        respVO.setFields(emptyIfNull(respVO.getFields()).stream()
                .filter(field -> permissionIndex.isVisible(field.getFieldCode()))
                .peek(field -> {
                    if (!permissionIndex.isEditable(field.getFieldCode())) {
                        field.setReadonlyFlag(true);
                    }
                })
                .collect(Collectors.toList()));
        respVO.setFormFields(emptyIfNull(respVO.getFormFields()).stream()
                .filter(field -> permissionIndex.isVisible(field.getFieldCode()))
                .peek(field -> {
                    if (!permissionIndex.isEditable(field.getFieldCode())) {
                        field.setReadonly(true);
                    }
                })
                .collect(Collectors.toList()));
    }

    private void applyListFieldPermissions(ProjectListConfigRespVO respVO, FieldPermissionIndex permissionIndex) {
        if (permissionIndex.isEmpty()) {
            return;
        }
        respVO.setFields(emptyIfNull(respVO.getFields()).stream()
                .filter(field -> permissionIndex.isVisible(field.getFieldCode()))
                .collect(Collectors.toList()));
        respVO.setColumns(emptyIfNull(respVO.getColumns()).stream()
                .filter(column -> permissionIndex.isVisible(column.getFieldCode()))
                .collect(Collectors.toList()));
    }

    private static final class FieldPermissionIndex {

        private final Map<String, EffectiveFieldPermission> userPermissions = new HashMap<>();
        private final Map<String, EffectiveFieldPermission> rolePermissions = new HashMap<>();

        static FieldPermissionIndex empty() {
            return new FieldPermissionIndex();
        }

        boolean isEmpty() {
            return userPermissions.isEmpty() && rolePermissions.isEmpty();
        }

        void mergeUserPermission(ProjectFieldPermissionDO permission) {
            mergePermission(userPermissions, permission);
        }

        void mergeRolePermission(ProjectFieldPermissionDO permission) {
            mergePermission(rolePermissions, permission);
        }

        boolean isVisible(String fieldCode) {
            EffectiveFieldPermission permission = getPermission(fieldCode);
            return permission == null || permission.visible;
        }

        boolean isEditable(String fieldCode) {
            EffectiveFieldPermission permission = getPermission(fieldCode);
            return permission == null || permission.editable;
        }

        private EffectiveFieldPermission getPermission(String fieldCode) {
            EffectiveFieldPermission userPermission = userPermissions.get(fieldCode);
            return userPermission != null ? userPermission : rolePermissions.get(fieldCode);
        }

        private static void mergePermission(Map<String, EffectiveFieldPermission> permissions,
                                            ProjectFieldPermissionDO permission) {
            EffectiveFieldPermission effectivePermission = permissions.computeIfAbsent(permission.getFieldCode(),
                    key -> new EffectiveFieldPermission());
            if (Boolean.FALSE.equals(permission.getVisible())) {
                effectivePermission.visible = false;
            }
            if (Boolean.FALSE.equals(permission.getEditable())) {
                effectivePermission.editable = false;
            }
        }

    }

    private static final class EffectiveFieldPermission {

        private boolean visible = true;
        private boolean editable = true;

    }

}
