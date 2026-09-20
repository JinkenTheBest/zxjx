package cn.iocoder.yudao.module.bpm.controller.admin.definition;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.model.BpmModelSaveReqVO;
import cn.iocoder.yudao.module.bpm.service.definition.BpmModelService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.junit.jupiter.api.extension.ExtendWith(MockitoExtension.class)
class BpmModelControllerTest {

    @Mock
    private BpmModelService modelService;

    @InjectMocks
    private BpmModelController modelController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() throws Exception {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(modelController)
                .setValidator(validator)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper()))
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest(name = "create rejects category={0}")
    @MethodSource("invalidCategories")
    void createModel_rejectsMissingOrBlankCategoryBeforeService(
            String label, String category, boolean includeCategory) throws Exception {
        mockMvc.perform(post("/bpm/model/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelJson(category, false, includeCategory)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(modelService);
    }

    @ParameterizedTest(name = "update rejects category={0}")
    @MethodSource("invalidCategories")
    void updateModel_rejectsMissingOrBlankCategoryBeforeService(
            String label, String category, boolean includeCategory) throws Exception {
        mockMvc.perform(put("/bpm/model/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelJson(category, true, includeCategory)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(modelService);
    }

    @Test
    void createModel_acceptsProjectApprovalCategoryAndDelegates() throws Exception {
        when(modelService.createModel(any(BpmModelSaveReqVO.class))).thenReturn("model-1");

        mockMvc.perform(post("/bpm/model/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelJson("project_approval", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", is("model-1")));

        verify(modelService).createModel(argThat(req -> {
            assertEquals("project_approval", req.getCategory());
            return true;
        }));
    }

    @Test
    void updateModel_acceptsProjectApprovalCategoryAndDelegates() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new LoginUser().setId(30L), null, Collections.emptyList()));

        mockMvc.perform(put("/bpm/model/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(modelJson("project_approval", true)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", is(true)));

        verify(modelService).updateModel(org.mockito.ArgumentMatchers.eq(30L), argThat(req -> {
            assertEquals("project_approval", req.getCategory());
            return true;
        }));
    }

    static Stream<Arguments> invalidCategories() {
        return Stream.of(
                Arguments.of("missing", null, false),
                Arguments.of("null", null, true),
                Arguments.of("empty", "", true),
                Arguments.of("whitespace", "   ", true)
        );
    }

    private static String modelJson(String category, boolean update) {
        return modelJson(category, update, category != null);
    }

    private static String modelJson(String category, boolean update, boolean includeCategory) {
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        body.put("key", "project_approval");
        body.put("name", "项目审批");
        body.put("type", 10);
        body.put("formType", 10);
        body.put("visible", true);
        body.put("managerUserIds", new long[]{30L});
        if (includeCategory) {
            body.put("category", category);
        }
        if (update) {
            body.put("id", "model-1");
        }
        return JsonUtils.toJsonString(body);
    }

}
