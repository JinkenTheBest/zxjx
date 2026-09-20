package cn.iocoder.yudao.module.project.service.ai.credential;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAiQwenCredentialApiPresenceTest {

    @Test
    void credentialApiTypesMustBePresentBeforeRuntimeContractTestsCanExecute() throws Exception {
        assertTrue(classExists("cn.iocoder.yudao.module.project.service.ai.credential.ProjectAiQwenCredentialService"));
        assertTrue(classExists("cn.iocoder.yudao.module.project.service.ai.credential.ProjectAiQwenCredentialServiceImpl"));
        assertTrue(classExists("cn.iocoder.yudao.module.project.controller.admin.ai.ProjectAiQwenCredentialController"));
        assertTrue(classExists("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRotateReqVO"));
        assertTrue(classExists("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialStatusReqVO"));
        assertTrue(classExists("cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiQwenCredentialRespVO"));
    }

    private boolean classExists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }
}
