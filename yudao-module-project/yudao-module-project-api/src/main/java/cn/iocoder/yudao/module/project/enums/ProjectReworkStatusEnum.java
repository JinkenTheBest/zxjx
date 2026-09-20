package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectReworkStatusEnum implements ArrayValuable<String> {

    PENDING_RECTIFICATION("pending_rectification", "待整改"),
    RECTIFYING("rectifying", "整改中"),
    PENDING_RECHECK("pending_recheck", "待复验"),
    RECHECK_QUALIFIED("recheck_qualified", "复验合格"),
    RECHECK_UNQUALIFIED("recheck_unqualified", "复验不合格"),
    VOIDED("voided", "已作废");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectReworkStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    public static boolean isValid(String status) {
        return Arrays.stream(values()).anyMatch(item -> item.status.equals(status));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
