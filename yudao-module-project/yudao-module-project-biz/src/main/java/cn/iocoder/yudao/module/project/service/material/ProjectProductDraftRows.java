package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
final class ProjectProductDraftRows {

    private ProjectProductDraftRows() {
    }

    static <T> Map<Long, T> originals(List<T> rows, Function<T, Long> id, Function<T, BigDecimal> rate,
                                      boolean hasSubmittedIds, String node) {
        if (!hasSubmittedIds && rows.stream().map(rate).anyMatch(value -> value != null && value.signum() > 0)) {
            throw failure(node, "原明细已保存税率，请重新加载并提交原明细编号");
        }
        return rows.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    static <T> T takeOriginal(Map<Long, T> originals, Long id, String node) {
        if (originals == null || id == null) {
            return null;
        }
        T original = originals.remove(id);
        if (original == null) {
            throw failure(node, "明细编号重复或不属于本单，请重新加载");
        }
        return original;
    }

    private static ServiceException failure(String node, String reason) {
        log.warn("{}失败：{}", node, reason);
        return new ServiceException(400, node + "失败：" + reason);
    }
}
