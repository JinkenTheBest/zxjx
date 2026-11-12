package cn.iocoder.yudao.module.project.service.material;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.warehouse.vo.ProjectStockInitializationReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectInitializationMaterialMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.util.List;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 初始化名称建档；档案创建及库存确认共享事务，编码唯一键串行化相同新身份。 */
@Service
public class ProjectInitializationMaterialService {
    @Resource private ProjectInitializationMaterialMapper identityMapper;
    @Resource private ProjectUnifiedStockService unifiedStockService;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectMaterialDO resolve(ProjectStockInitializationReqVO request, Long tenant, Long operator) {
        String name = request.getMaterialName();
        String spec = request.getSpecModel() == null ? "" : request.getSpecModel();
        String unit = request.getUnit() == null ? "" : request.getUnit();
        if (name == null || name.trim().isEmpty() || name.length() > 200 || spec.length() > 200 || unit.length() > 32)
            throw failure("名称必填且最多200个字符，规格最多200个字符，单位最多32个字符");
        if (request.getMaterialId() != null) throw failure("名称建档与旧物料编号不能同时提交");
        List<ProjectMaterialDO> matches = identityMapper.findIdentity(tenant, name, spec, unit);
        if (matches.size() > 1) throw failure("存在多个同名称、规格和单位的档案，请先核对档案");
        if (!matches.isEmpty()) return lockIdentity(matches.get(0).getId(), name, spec, unit);
        // 长度前缀避免字段拼接歧义；唯一编码仅作并发身份键，读取后仍验证完整原文，碰撞显式拒绝。
        String code = DigestUtil.sha256Hex(name.length() + ":" + name + spec.length() + ":" + spec + unit.length() + ":" + unit);
        identityMapper.insertIdentity(tenant, code, name, spec, unit, operator.toString());
        ProjectMaterialDO row = identityMapper.lockCode(tenant, code);
        if (row == null || Boolean.TRUE.equals(row.getDeleted()) || !Objects.equals(name, row.getMaterialName())
                || !Objects.equals(spec, row.getSpecModel() == null ? "" : row.getSpecModel()) || !Objects.equals(unit, row.getUnit()))
            throw failure("自动档案编码与名称规格单位不一致，请联系管理员核对");
        return lockIdentity(row.getId(), name, spec, unit);
    }
    private ProjectMaterialDO lockIdentity(Long id, String name, String spec, String unit) {
        ProjectMaterialDO material = unifiedStockService.lockMaterial(id);
        if (material == null || !Objects.equals(name, material.getMaterialName())
                || !Objects.equals(spec, material.getSpecModel() == null ? "" : material.getSpecModel())
                || !Objects.equals(unit, material.getUnit()))
            throw failure("名称规格单位已变化，请刷新后重试");
        return material;
    }
    private ServiceException failure(String reason) { return new ServiceException(BAD_REQUEST.getCode(), "库存初始化失败：" + reason); }
}
