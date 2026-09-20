package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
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
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.FORM_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.LIST_VIEW_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OBJECT_DEF_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ProjectConfigReadServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectConfigReadServiceImpl projectConfigReadService;

    @Mock
    private ProjectObjectDefMapper objectDefMapper;
    @Mock
    private ProjectFieldDefMapper fieldDefMapper;
    @Mock
    private ProjectFieldPermissionMapper fieldPermissionMapper;
    @Mock
    private ProjectFormDefMapper formDefMapper;
    @Mock
    private ProjectFormGroupDefMapper formGroupDefMapper;
    @Mock
    private ProjectFormFieldDefMapper formFieldDefMapper;
    @Mock
    private ProjectListViewDefMapper listViewDefMapper;
    @Mock
    private ProjectListColumnDefMapper listColumnDefMapper;

    @Test
    void testGetFormConfig_success() {
        String objectCode = "project";
        String scene = "create";
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).objectName("项目").tableName("project_base").build();
        ProjectFormDefDO formDef = ProjectFormDefDO.builder()
                .id(10L).objectCode(objectCode).formCode("project_create").scene(scene).version(2).activeFlag(true).build();
        ProjectFieldDefDO fieldDef = ProjectFieldDefDO.builder()
                .id(20L).objectCode(objectCode).fieldCode("projectName").fieldName("项目名称").fieldType("text").sortNo(1).build();
        ProjectFormGroupDefDO groupDef = ProjectFormGroupDefDO.builder()
                .id(30L).formId(formDef.getId()).groupCode("base").groupName("基础信息").sortNo(1).build();
        ProjectFormFieldDefDO formFieldDef = ProjectFormFieldDefDO.builder()
                .id(40L).formId(formDef.getId()).groupId(groupDef.getId()).fieldCode("projectName").label("项目名称").sortNo(1).build();
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(objectDef);
        when(formDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(formDef));
        when(fieldDefMapper.selectListByObjectCode(eq(objectCode))).thenReturn(Collections.singletonList(fieldDef));
        when(formGroupDefMapper.selectListByFormId(eq(formDef.getId()))).thenReturn(Collections.singletonList(groupDef));
        when(formFieldDefMapper.selectListByFormId(eq(formDef.getId()))).thenReturn(Collections.singletonList(formFieldDef));

        ProjectFormConfigRespVO result = projectConfigReadService.getFormConfig(objectCode, scene);

        assertEquals(objectCode, result.getObject().getObjectCode());
        assertEquals("project_create", result.getForm().getFormCode());
        assertEquals(1, result.getFields().size());
        assertEquals("projectName", result.getFields().get(0).getFieldCode());
        assertEquals(1, result.getGroups().size());
        assertEquals("base", result.getGroups().get(0).getGroupCode());
        assertEquals(1, result.getFormFields().size());
        assertEquals("projectName", result.getFormFields().get(0).getFieldCode());
    }

    @Test
    void testGetFormConfigWithFieldPermission_hidesInvisibleAndMarksReadonly() {
        String objectCode = "project";
        String scene = "approve";
        Long userId = 99L;
        Long roleId = 200L;
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).objectName("项目").tableName("project_base").build();
        ProjectFormDefDO formDef = ProjectFormDefDO.builder()
                .id(10L).objectCode(objectCode).formCode("project_approve").scene(scene).version(1).activeFlag(true).build();
        ProjectFormGroupDefDO groupDef = ProjectFormGroupDefDO.builder()
                .id(30L).formId(formDef.getId()).groupCode("base").groupName("基础信息").sortNo(1).build();
        ProjectFieldDefDO nameField = ProjectFieldDefDO.builder()
                .id(20L).objectCode(objectCode).fieldCode("projectName").fieldName("项目名称").fieldType("text").sortNo(1).build();
        ProjectFieldDefDO amountField = ProjectFieldDefDO.builder()
                .id(21L).objectCode(objectCode).fieldCode("contractAmount").fieldName("合同金额").fieldType("money").sortNo(2).build();
        ProjectFieldDefDO remarkField = ProjectFieldDefDO.builder()
                .id(22L).objectCode(objectCode).fieldCode("remark").fieldName("备注").fieldType("textarea").sortNo(3).build();
        ProjectFormFieldDefDO nameFormField = ProjectFormFieldDefDO.builder()
                .id(40L).formId(formDef.getId()).groupId(groupDef.getId()).fieldCode("projectName").label("项目名称").sortNo(1).build();
        ProjectFormFieldDefDO amountFormField = ProjectFormFieldDefDO.builder()
                .id(41L).formId(formDef.getId()).groupId(groupDef.getId()).fieldCode("contractAmount").label("合同金额").sortNo(2).build();
        ProjectFormFieldDefDO remarkFormField = ProjectFormFieldDefDO.builder()
                .id(42L).formId(formDef.getId()).groupId(groupDef.getId()).fieldCode("remark").label("备注").readonly(false).sortNo(3).build();
        ProjectFieldPermissionDO hideAmount = ProjectFieldPermissionDO.builder()
                .objectCode(objectCode).fieldCode("contractAmount").scene(scene).roleId(roleId).visible(false).editable(true).build();
        ProjectFieldPermissionDO readonlyRemark = ProjectFieldPermissionDO.builder()
                .objectCode(objectCode).fieldCode("remark").scene(scene).roleId(roleId).visible(true).editable(false).build();
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(objectDef);
        when(formDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(formDef));
        when(fieldDefMapper.selectListByObjectCode(eq(objectCode))).thenReturn(Arrays.asList(nameField, amountField, remarkField));
        when(formGroupDefMapper.selectListByFormId(eq(formDef.getId()))).thenReturn(Collections.singletonList(groupDef));
        when(formFieldDefMapper.selectListByFormId(eq(formDef.getId())))
                .thenReturn(Arrays.asList(nameFormField, amountFormField, remarkFormField));
        when(fieldPermissionMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Arrays.asList(hideAmount, readonlyRemark));

        ProjectFormConfigRespVO result = projectConfigReadService.getFormConfig(objectCode, scene, userId,
                Collections.singleton(roleId));

        assertEquals(2, result.getFields().size());
        assertEquals("projectName", result.getFields().get(0).getFieldCode());
        assertEquals("remark", result.getFields().get(1).getFieldCode());
        assertTrue(result.getFields().get(1).getReadonlyFlag());
        assertEquals(2, result.getFormFields().size());
        assertEquals("projectName", result.getFormFields().get(0).getFieldCode());
        assertEquals("remark", result.getFormFields().get(1).getFieldCode());
        assertTrue(result.getFormFields().get(1).getReadonly());
    }

    @Test
    void testGetFormConfigWithFieldPermission_userPermissionOverridesRolePermission() {
        String objectCode = "project";
        String scene = "approve";
        Long userId = 99L;
        Long roleId = 200L;
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).objectName("项目").tableName("project_base").build();
        ProjectFormDefDO formDef = ProjectFormDefDO.builder()
                .id(10L).objectCode(objectCode).formCode("project_approve").scene(scene).version(1).activeFlag(true).build();
        ProjectFormGroupDefDO groupDef = ProjectFormGroupDefDO.builder()
                .id(30L).formId(formDef.getId()).groupCode("base").groupName("基础信息").sortNo(1).build();
        ProjectFieldDefDO amountField = ProjectFieldDefDO.builder()
                .id(21L).objectCode(objectCode).fieldCode("contractAmount").fieldName("合同金额").fieldType("money").sortNo(2)
                .readonlyFlag(false).build();
        ProjectFormFieldDefDO amountFormField = ProjectFormFieldDefDO.builder()
                .id(41L).formId(formDef.getId()).groupId(groupDef.getId()).fieldCode("contractAmount").label("合同金额")
                .readonly(false).sortNo(2).build();
        ProjectFieldPermissionDO roleHideAmount = ProjectFieldPermissionDO.builder()
                .objectCode(objectCode).fieldCode("contractAmount").scene(scene).roleId(roleId).visible(false).editable(false)
                .build();
        ProjectFieldPermissionDO userShowAmountReadonly = ProjectFieldPermissionDO.builder()
                .objectCode(objectCode).fieldCode("contractAmount").scene(scene).userId(userId).visible(true).editable(false)
                .build();
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(objectDef);
        when(formDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(formDef));
        when(fieldDefMapper.selectListByObjectCode(eq(objectCode))).thenReturn(Collections.singletonList(amountField));
        when(formGroupDefMapper.selectListByFormId(eq(formDef.getId()))).thenReturn(Collections.singletonList(groupDef));
        when(formFieldDefMapper.selectListByFormId(eq(formDef.getId()))).thenReturn(Collections.singletonList(amountFormField));
        when(fieldPermissionMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Arrays.asList(roleHideAmount, userShowAmountReadonly));

        ProjectFormConfigRespVO result = projectConfigReadService.getFormConfig(objectCode, scene, userId,
                Collections.singleton(roleId));

        assertEquals(1, result.getFields().size());
        assertEquals("contractAmount", result.getFields().get(0).getFieldCode());
        assertTrue(result.getFields().get(0).getReadonlyFlag());
        assertEquals(1, result.getFormFields().size());
        assertEquals("contractAmount", result.getFormFields().get(0).getFieldCode());
        assertTrue(result.getFormFields().get(0).getReadonly());
    }

    @Test
    void testGetFormConfig_objectNotExists() {
        assertServiceException(() -> projectConfigReadService.getFormConfig("missing", "create"),
                OBJECT_DEF_NOT_EXISTS);
    }

    @Test
    void testGetFormConfig_formNotExists() {
        String objectCode = "project";
        String scene = "create";
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).build());
        when(formDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectConfigReadService.getFormConfig(objectCode, scene),
                FORM_DEF_NOT_EXISTS);
    }

    @Test
    void testGetListConfig_success() {
        String objectCode = "project";
        String scene = "default";
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).objectName("项目").tableName("project_base").build();
        ProjectListViewDefDO listView = ProjectListViewDefDO.builder()
                .id(50L).objectCode(objectCode).viewCode("project_default").scene(scene).defaultFlag(true).pageSize(20).build();
        ProjectFieldDefDO nameField = ProjectFieldDefDO.builder()
                .id(20L).objectCode(objectCode).fieldCode("projectName").fieldName("项目名称").fieldType("text").sortNo(1).build();
        ProjectFieldDefDO amountField = ProjectFieldDefDO.builder()
                .id(21L).objectCode(objectCode).fieldCode("contractAmount").fieldName("合同金额").fieldType("money").sortNo(2).build();
        ProjectListColumnDefDO nameColumn = ProjectListColumnDefDO.builder()
                .id(60L).viewId(listView.getId()).fieldCode("projectName").title("项目名称").visible(true).sortNo(1).build();
        ProjectListColumnDefDO amountColumn = ProjectListColumnDefDO.builder()
                .id(61L).viewId(listView.getId()).fieldCode("contractAmount").title("合同金额").visible(true).sortNo(2).build();
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(objectDef);
        when(listViewDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(listView));
        when(fieldDefMapper.selectListByObjectCode(eq(objectCode))).thenReturn(Arrays.asList(nameField, amountField));
        when(listColumnDefMapper.selectListByViewId(eq(listView.getId()))).thenReturn(Arrays.asList(nameColumn, amountColumn));

        ProjectListConfigRespVO result = projectConfigReadService.getListConfig(objectCode, scene);

        assertEquals(objectCode, result.getObject().getObjectCode());
        assertEquals("project_default", result.getView().getViewCode());
        assertEquals(2, result.getFields().size());
        assertEquals("contractAmount", result.getFields().get(1).getFieldCode());
        assertEquals(2, result.getColumns().size());
        assertEquals("合同金额", result.getColumns().get(1).getTitle());
    }

    @Test
    void testGetListConfigWithFieldPermission_hidesInvisibleFieldsAndColumns() {
        String objectCode = "project";
        String scene = "list";
        Long roleId = 200L;
        ProjectObjectDefDO objectDef = ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).objectName("项目").tableName("project_base").build();
        ProjectListViewDefDO listView = ProjectListViewDefDO.builder()
                .id(50L).objectCode(objectCode).viewCode("project_default").scene(scene).defaultFlag(true).pageSize(20).build();
        ProjectFieldDefDO nameField = ProjectFieldDefDO.builder()
                .id(20L).objectCode(objectCode).fieldCode("projectName").fieldName("项目名称").fieldType("text").sortNo(1).build();
        ProjectFieldDefDO amountField = ProjectFieldDefDO.builder()
                .id(21L).objectCode(objectCode).fieldCode("contractAmount").fieldName("合同金额").fieldType("money").sortNo(2).build();
        ProjectListColumnDefDO nameColumn = ProjectListColumnDefDO.builder()
                .id(60L).viewId(listView.getId()).fieldCode("projectName").title("项目名称").visible(true).sortNo(1).build();
        ProjectListColumnDefDO amountColumn = ProjectListColumnDefDO.builder()
                .id(61L).viewId(listView.getId()).fieldCode("contractAmount").title("合同金额").visible(true).sortNo(2).build();
        ProjectFieldPermissionDO hideAmount = ProjectFieldPermissionDO.builder()
                .objectCode(objectCode).fieldCode("contractAmount").scene(scene).roleId(roleId).visible(false).editable(true).build();
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(objectDef);
        when(listViewDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(listView));
        when(fieldDefMapper.selectListByObjectCode(eq(objectCode))).thenReturn(Arrays.asList(nameField, amountField));
        when(listColumnDefMapper.selectListByViewId(eq(listView.getId()))).thenReturn(Arrays.asList(nameColumn, amountColumn));
        when(fieldPermissionMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.singletonList(hideAmount));

        ProjectListConfigRespVO result = projectConfigReadService.getListConfig(objectCode, scene, 99L,
                Collections.singleton(roleId));

        assertEquals(1, result.getFields().size());
        assertEquals("projectName", result.getFields().get(0).getFieldCode());
        assertEquals(1, result.getColumns().size());
        assertEquals("projectName", result.getColumns().get(0).getFieldCode());
    }

    @Test
    void testGetListConfig_viewNotExists() {
        String objectCode = "project";
        String scene = "default";
        when(objectDefMapper.selectByObjectCode(eq(objectCode))).thenReturn(ProjectObjectDefDO.builder()
                .id(1L).objectCode(objectCode).build());
        when(listViewDefMapper.selectListByObjectCodeAndScene(eq(objectCode), eq(scene)))
                .thenReturn(Collections.emptyList());

        assertServiceException(() -> projectConfigReadService.getListConfig(objectCode, scene),
                LIST_VIEW_NOT_EXISTS);
    }

}
