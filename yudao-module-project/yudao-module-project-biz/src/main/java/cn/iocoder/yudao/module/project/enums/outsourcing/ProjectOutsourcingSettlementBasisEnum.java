package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingSettlementBasisEnum implements ArrayValuable<String> {

    FIXED("FIXED", "固定数量"),
    PROCESSED_OUTPUT("PROCESSED_OUTPUT", "加工产出数量"),
    REPAIRED_RETURN("REPAIRED_RETURN", "维修返还数量");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingSettlementBasisEnum::getBasis)
            .toArray(String[]::new);

    private final String basis;
    private final String name;

    public static boolean isValid(String basis) {
        return Arrays.stream(values()).anyMatch(item -> item.basis.equals(basis));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
