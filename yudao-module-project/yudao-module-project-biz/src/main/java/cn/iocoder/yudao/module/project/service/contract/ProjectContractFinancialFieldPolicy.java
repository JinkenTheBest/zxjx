package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import org.springframework.stereotype.Component;

import java.lang.reflect.Array;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_FINANCIAL_FIELD_FORBIDDEN;

@Component
public class ProjectContractFinancialFieldPolicy {

    private static final Set<String> FORBIDDEN_FIELD_CODES = Collections.unmodifiableSet(
            new java.util.HashSet<>(Arrays.asList(
                    "contractamount", "totalcostamount", "costamount", "receivedamount",
                    "profitamount", "profitrate", "incomeamount")));

    public void validateFieldDefinition(String objectCode, String fieldCode, String physicalColumn) {
        if (!ProjectBizTypeConstants.CONTRACT.equals(objectCode)) {
            return;
        }
        validateFieldCode(fieldCode);
        validateFieldCode(physicalColumn);
    }

    public void validateCustomData(String objectCode, Object customData) {
        if (!ProjectBizTypeConstants.CONTRACT.equals(objectCode) || customData == null) {
            return;
        }
        validateCustomData(customData, new IdentityHashMap<>());
    }

    private void validateCustomData(Object value, IdentityHashMap<Object, Boolean> visited) {
        if (value == null || visited.put(value, Boolean.TRUE) != null) {
            return;
        }
        if (value instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (entry.getKey() instanceof String) {
                    validateFieldCode((String) entry.getKey());
                }
                validateCustomData(entry.getValue(), visited);
            }
            return;
        }
        if (value instanceof Collection) {
            for (Object item : (Collection<?>) value) {
                validateCustomData(item, visited);
            }
            return;
        }
        if (value.getClass().isArray()) {
            for (int i = 0; i < Array.getLength(value); i++) {
                validateCustomData(Array.get(value, i), visited);
            }
        }
    }

    private void validateFieldCode(String fieldCode) {
        if (fieldCode != null && FORBIDDEN_FIELD_CODES.contains(normalize(fieldCode))) {
            throw exception(CONTRACT_FINANCIAL_FIELD_FORBIDDEN);
        }
    }

    private String normalize(String fieldCode) {
        String normalized = Normalizer.normalize(fieldCode, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(normalized.length());
        normalized.codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(result::appendCodePoint);
        return result.toString();
    }

}
