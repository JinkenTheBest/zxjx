package cn.iocoder.yudao.module.project.service.outsourcing.policy;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ProjectOutsourcingRequestHasher {

    public String hash(Object request) {
        byte[] canonical = encode(request, new IdentityHashMap<>());
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical);
            return toLowerHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private byte[] encode(Object value, IdentityHashMap<Object, Boolean> visiting) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(bytes);
            writeValue(output, value, visiting);
            output.flush();
            return bytes.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to canonicalize outsourcing request", ex);
        }
    }

    private void writeValue(DataOutputStream output, Object value,
                            IdentityHashMap<Object, Boolean> visiting) throws IOException {
        if (value == null) {
            output.writeByte('N');
        } else if (value instanceof CharSequence || value instanceof Character) {
            writeText(output, 'S', trimUnicodeBoundary(value.toString()));
        } else if (value instanceof Number) {
            writeText(output, 'D', normalizeNumber((Number) value));
        } else if (value instanceof Boolean) {
            output.writeByte('B');
            output.writeBoolean((Boolean) value);
        } else if (value instanceof Enum<?>) {
            writeText(output, 'E', ((Enum<?>) value).name());
        } else if (value instanceof TemporalAccessor) {
            writeText(output, 'T', value.getClass().getName() + ":" + value);
        } else if (value instanceof Map<?, ?>) {
            writeMap(output, (Map<?, ?>) value, visiting);
        } else if (value instanceof List<?>) {
            writeList(output, (List<?>) value, visiting);
        } else if (value.getClass().isArray()) {
            writeArray(output, value, visiting);
        } else {
            throw new IllegalArgumentException("Unsupported request hash value type: "
                    + value.getClass().getName());
        }
    }

    private void writeMap(DataOutputStream output, Map<?, ?> value,
                          IdentityHashMap<Object, Boolean> visiting) throws IOException {
        enter(value, visiting);
        try {
            List<EncodedMapEntry> entries = new ArrayList<>(value.size());
            for (Map.Entry<?, ?> entry : value.entrySet()) {
                byte[] key = encode(entry.getKey(), visiting);
                byte[] entryValue = encode(entry.getValue(), visiting);
                entries.add(new EncodedMapEntry(key, entryValue));
            }
            entries.sort(Comparator.comparing(EncodedMapEntry::getKey, ProjectOutsourcingRequestHasher::compareBytes)
                    .thenComparing(EncodedMapEntry::getValue, ProjectOutsourcingRequestHasher::compareBytes));
            output.writeByte('M');
            output.writeInt(entries.size());
            for (EncodedMapEntry entry : entries) {
                writeBytes(output, entry.getKey());
                writeBytes(output, entry.getValue());
            }
        } finally {
            visiting.remove(value);
        }
    }

    private void writeList(DataOutputStream output, List<?> value,
                           IdentityHashMap<Object, Boolean> visiting) throws IOException {
        enter(value, visiting);
        try {
            output.writeByte('L');
            output.writeInt(value.size());
            for (Object item : value) {
                writeBytes(output, encode(item, visiting));
            }
        } finally {
            visiting.remove(value);
        }
    }

    private void writeArray(DataOutputStream output, Object value,
                            IdentityHashMap<Object, Boolean> visiting) throws IOException {
        enter(value, visiting);
        try {
            int length = Array.getLength(value);
            output.writeByte('L');
            output.writeInt(length);
            for (int index = 0; index < length; index++) {
                writeBytes(output, encode(Array.get(value, index), visiting));
            }
        } finally {
            visiting.remove(value);
        }
    }

    private static void enter(Object value, IdentityHashMap<Object, Boolean> visiting) {
        if (visiting.put(value, Boolean.TRUE) != null) {
            throw new IllegalArgumentException("Cyclic request hash value is not supported");
        }
    }

    private static String normalizeNumber(Number value) {
        if (value instanceof Double && !Double.isFinite((Double) value)
                || value instanceof Float && !Float.isFinite((Float) value)) {
            throw new IllegalArgumentException("Non-finite request hash number is not supported");
        }
        BigDecimal decimal;
        if (value instanceof BigDecimal) {
            decimal = (BigDecimal) value;
        } else if (value instanceof Double || value instanceof Float) {
            decimal = BigDecimal.valueOf(value.doubleValue());
        } else {
            try {
                decimal = new BigDecimal(value.toString());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Unsupported request hash number: " + value, ex);
            }
        }
        if (decimal.signum() == 0) {
            return "0";
        }
        return decimal.stripTrailingZeros().toPlainString();
    }

    private static String trimUnicodeBoundary(String value) {
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private static boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private static void writeText(DataOutputStream output, int type, String value) throws IOException {
        output.writeByte(type);
        writeBytes(output, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void writeBytes(DataOutputStream output, byte[] value) throws IOException {
        output.writeInt(value.length);
        output.write(value);
    }

    private static int compareBytes(byte[] first, byte[] second) {
        int length = Math.min(first.length, second.length);
        for (int index = 0; index < length; index++) {
            int comparison = Integer.compare(first[index] & 0xff, second[index] & 0xff);
            if (comparison != 0) {
                return comparison;
            }
        }
        return Integer.compare(first.length, second.length);
    }

    private static String toLowerHex(byte[] value) {
        char[] result = new char[value.length * 2];
        for (int index = 0; index < value.length; index++) {
            int unsigned = value[index] & 0xff;
            result[index * 2] = Character.forDigit(unsigned >>> 4, 16);
            result[index * 2 + 1] = Character.forDigit(unsigned & 0x0f, 16);
        }
        return new String(result);
    }

    private static final class EncodedMapEntry {

        private final byte[] key;
        private final byte[] value;

        private EncodedMapEntry(byte[] key, byte[] value) {
            this.key = key;
            this.value = value;
        }

        private byte[] getKey() {
            return key;
        }

        private byte[] getValue() {
            return value;
        }

    }

}
