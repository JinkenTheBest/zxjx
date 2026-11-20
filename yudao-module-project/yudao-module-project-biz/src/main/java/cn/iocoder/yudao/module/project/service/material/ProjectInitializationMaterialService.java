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
import java.util.UUID;
import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;

/** 仓库确认时复用名称、规格和单位匹配的物料，编码唯一键串行化相同的新档案。 */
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
            throw failure("库存初始化", "名称必填且最多200个字符，规格最多200个字符，单位最多32个字符");
        if (request.getMaterialId() != null) throw failure("库存初始化", "名称建档与旧物料编号不能同时提交");
        return resolveIdentity(name, spec, unit, tenant, operator, "库存初始化", true);
    }

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public ProjectMaterialDO resolveForPurchase(String name, String spec, String unit, Long tenant, Long operator) {
        // 采购单可能含多种物料，已存在的档案留给入库服务按物料 ID 统一锁定和复核。
        return resolveIdentity(name, spec, unit, tenant, operator, "采购入库确认", false);
    }

    private ProjectMaterialDO resolveIdentity(String name, String spec, String unit, Long tenant, Long operator,
            String node, boolean lockExisting) {
        ProjectMaterialDO existing = findUniqueIdentity(tenant, name, spec, unit, node);
        if (existing != null) {
            return lockExisting ? lockIdentity(existing.getId(), name, spec, unit, node) : existing;
        }
        // 长度前缀避免字段拼接歧义；唯一编码仅作并发身份键，读取后仍验证完整原文，碰撞显式拒绝。
        String code = DigestUtil.sha256Hex(name.length() + ":" + name + spec.length() + ":" + spec + unit.length() + ":" + unit);
        identityMapper.insertIdentity(tenant, code, name, spec, unit, operator.toString());
        ProjectMaterialDO row = identityMapper.lockCode(tenant, code);
        if (!lockExisting && row != null && !matches(row, name, spec, unit)) {
            // 原编码可能已随旧档案改名或软删。持原编码锁重新查找，再建新档，避免并发重复。
            existing = findUniqueIdentity(tenant, name, spec, unit, node);
            if (existing != null) return existing;
            String freshCode = DigestUtil.sha256Hex(code + ":" + UUID.randomUUID());
            identityMapper.insertIdentity(tenant, freshCode, name, spec, unit, operator.toString());
            row = identityMapper.lockCode(tenant, freshCode);
        }
        if (!matches(row, name, spec, unit))
            throw failure(node, "自动档案编码与名称规格单位不一致，请联系管理员核对");
        return lockExisting ? lockIdentity(row.getId(), name, spec, unit, node) : row;
    }

    private ProjectMaterialDO findUniqueIdentity(Long tenant, String name, String spec, String unit, String node) {
        List<ProjectMaterialDO> matches = identityMapper.findIdentity(tenant, name, spec, unit);
        if (matches.size() > 1) throw failure(node, "存在多个同名称、规格和单位的档案，请先核对档案");
        return matches.isEmpty() ? null : matches.get(0);
    }

    private boolean matches(ProjectMaterialDO row, String name, String spec, String unit) {
        return row != null && !Boolean.TRUE.equals(row.getDeleted()) && Objects.equals(name, row.getMaterialName())
                && Objects.equals(spec, row.getSpecModel() == null ? "" : row.getSpecModel())
                && Objects.equals(unit, row.getUnit());
    }
    private ProjectMaterialDO lockIdentity(Long id, String name, String spec, String unit, String node) {
        ProjectMaterialDO material = unifiedStockService.lockMaterial(id);
        if (material == null || !Objects.equals(name, material.getMaterialName())
                || !Objects.equals(spec, material.getSpecModel() == null ? "" : material.getSpecModel())
                || !Objects.equals(unit, material.getUnit()))
            throw failure(node, "名称规格单位已变化，请刷新后重试");
        return material;
    }
    private ServiceException failure(String node, String reason) {
        return new ServiceException(BAD_REQUEST.getCode(), node + "失败：" + reason);
    }
}
