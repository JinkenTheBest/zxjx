package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.ProjectCustomerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import javax.annotation.Resource;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ProjectCustomerServiceImpl implements ProjectCustomerService {
    @Resource
    private ProjectCustomerMapper customerMapper;

    @Override
    public Long createCustomer(ProjectCustomerSaveReqVO reqVO) {
        validateSave(reqVO, "客户新增");
        validateNameUnique(null, reqVO.getCustomerName(), "客户新增");
        ProjectCustomerDO customer = buildCustomer(reqVO);
        try {
            if (customerMapper.insert(customer) != 1 || customer.getId() == null) {
                log.error("客户新增失败：客户档案写入结果异常");
                throw exception(CUSTOMER_SAVE_FAILED, "客户新增");
            }
        } catch (DuplicateKeyException ex) {
            log.warn("客户新增失败：客户名称已存在", ex);
            throw exception(CUSTOMER_NAME_DUPLICATE, "客户新增");
        } catch (DataAccessException ex) {
            log.error("客户新增失败：客户档案数据库写入异常", ex);
            throw exception(CUSTOMER_SAVE_FAILED, "客户新增");
        }
        log.info("客户新增成功：客户编号={}", customer.getId());
        return customer.getId();
    }

    @Override
    public void updateCustomer(ProjectCustomerSaveReqVO reqVO) {
        validateSave(reqVO, "客户编辑");
        validateId(reqVO.getId(), "客户编辑");
        requireCustomer(reqVO.getId(), "客户编辑");
        validateNameUnique(reqVO.getId(), reqVO.getCustomerName(), "客户编辑");
        ProjectCustomerDO customer = buildCustomer(reqVO);
        customer.setId(reqVO.getId());
        try {
            if (customerMapper.updateById(customer) != 1) {
                log.error("客户编辑失败：客户档案写入结果异常，客户编号={}", reqVO.getId());
                throw exception(CUSTOMER_SAVE_FAILED, "客户编辑");
            }
        } catch (DuplicateKeyException ex) {
            log.warn("客户编辑失败：客户名称已存在，客户编号={}", reqVO.getId(), ex);
            throw exception(CUSTOMER_NAME_DUPLICATE, "客户编辑");
        } catch (DataAccessException ex) {
            log.error("客户编辑失败：客户档案数据库写入异常，客户编号={}", reqVO.getId(), ex);
            throw exception(CUSTOMER_SAVE_FAILED, "客户编辑");
        }
        log.info("客户编辑成功：客户编号={}", customer.getId());
    }

    @Override
    public ProjectCustomerDO getCustomer(Long id) {
        validateId(id, "客户查询");
        return requireCustomer(id, "客户查询");
    }

    @Override
    public PageResult<ProjectCustomerDO> getCustomerPage(ProjectCustomerPageReqVO reqVO) {
        return query("客户分页查询", () -> customerMapper.selectPage(reqVO));
    }

    @Override
    public List<ProjectCustomerDO> getCustomerSimpleList() {
        return query("客户简表查询", () -> customerMapper.selectSimpleList());
    }

    private ProjectCustomerDO requireCustomer(Long id, String node) {
        ProjectCustomerDO customer = query(node, () -> customerMapper.selectById(id));
        if (customer == null) {
            log.warn("{}失败：客户不存在，客户编号={}", node, id);
            throw exception(CUSTOMER_NOT_EXISTS, node);
        }
        return customer;
    }

    private void validateNameUnique(Long id, String name, String node) {
        ProjectCustomerDO existing = query(node, () -> customerMapper.selectByCustomerName(name));
        if (existing != null && !Objects.equals(existing.getId(), id)) {
            log.warn("{}失败：客户名称已存在", node);
            throw exception(CUSTOMER_NAME_DUPLICATE, node);
        }
    }

    private ProjectCustomerDO buildCustomer(ProjectCustomerSaveReqVO reqVO) {
        return ProjectCustomerDO.builder().customerName(reqVO.getCustomerName())
                .customerDate(reqVO.getCustomerDate()).build();
    }

    private void validateSave(ProjectCustomerSaveReqVO reqVO, String node) {
        if (reqVO == null || reqVO.getCustomerName() == null || reqVO.getCustomerName().trim().isEmpty()) {
            invalid(node, "客户名称不能为空");
        }
        if (reqVO.getCustomerName().length() > 255) {
            invalid(node, "客户名称不能超过255个字符");
        }
        if (reqVO.getCustomerDate() == null) {
            invalid(node, "客户创建日期不能为空");
        }
    }

    private void validateId(Long id, String node) {
        if (id == null || id <= 0) {
            invalid(node, "客户编号必须大于零");
        }
    }

    private void invalid(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        throw exception(CUSTOMER_PARAMETER_INVALID, node, reason);
    }

    private <T> T query(String node, Supplier<T> action) {
        try {
            return action.get();
        } catch (DataAccessException ex) {
            log.error("{}失败：客户档案数据库读取异常", node, ex);
            throw exception(CUSTOMER_QUERY_FAILED, node);
        }
    }
}
