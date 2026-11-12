package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
@InterceptorIgnore(dataPermission = "true")
public interface ProjectInitializationMaterialMapper {
    @Select("SELECT * FROM project_material WHERE tenant_id=#{tenant} AND deleted=0 "
            + "AND HEX(material_name)=HEX(#{name}) AND HEX(COALESCE(spec_model,''))=HEX(#{spec}) "
            + "AND HEX(unit)=HEX(#{unit}) ORDER BY id")
    List<ProjectMaterialDO> findIdentity(@Param("tenant") Long tenant, @Param("name") String name,
            @Param("spec") String spec, @Param("unit") String unit);

    @Insert("INSERT INTO project_material(material_code,material_name,spec_model,unit,creator,tenant_id) "
            + "VALUES(#{code},#{name},#{spec},#{unit},#{operator},#{tenant}) ON DUPLICATE KEY UPDATE id=id")
    int insertIdentity(@Param("tenant") Long tenant, @Param("code") String code, @Param("name") String name,
            @Param("spec") String spec, @Param("unit") String unit, @Param("operator") String operator);

    @Select("SELECT * FROM project_material WHERE tenant_id=#{tenant} AND material_code=#{code} FOR UPDATE")
    ProjectMaterialDO lockCode(@Param("tenant") Long tenant, @Param("code") String code);
}
