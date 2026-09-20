package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectFormConfigRespVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListConfigRespVO;

import java.util.Collection;

public interface ProjectConfigReadService {

    ProjectFormConfigRespVO getFormConfig(String objectCode, String scene);

    ProjectFormConfigRespVO getFormConfig(String objectCode, String scene, Long userId, Collection<Long> roleIds);

    ProjectListConfigRespVO getListConfig(String objectCode, String scene);

    ProjectListConfigRespVO getListConfig(String objectCode, String scene, Long userId, Collection<Long> roleIds);

}
