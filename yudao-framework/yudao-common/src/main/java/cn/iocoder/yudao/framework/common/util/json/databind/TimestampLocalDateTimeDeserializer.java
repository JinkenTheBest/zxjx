package cn.iocoder.yudao.framework.common.util.json.databind;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 基于时间戳的 LocalDateTime 反序列化器
 *
 * @author 老五
 */
public class TimestampLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    public static final TimestampLocalDateTimeDeserializer INSTANCE = new TimestampLocalDateTimeDeserializer();

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String source = p.getValueAsString();
        long epochMilliseconds;
        if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
            epochMilliseconds = p.getLongValue();
        } else if (p.currentToken() == JsonToken.VALUE_STRING && isDigits(source)) {
            try {
                epochMilliseconds = Long.parseLong(source);
            } catch (NumberFormatException ex) {
                throw ctxt.weirdStringException(source, LocalDateTime.class, "时间戳超出 Long 范围");
            }
        } else {
            throw ctxt.weirdStringException(source, LocalDateTime.class, "时间必须是非负的 epoch 毫秒数");
        }
        if (epochMilliseconds < 0) {
            throw ctxt.weirdStringException(source, LocalDateTime.class, "时间必须是非负的 epoch 毫秒数");
        }
        try {
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilliseconds), ZoneId.systemDefault());
        } catch (DateTimeException ex) {
            throw ctxt.weirdStringException(source, LocalDateTime.class, "时间超出 LocalDateTime 可表示范围");
        }
    }

    private static boolean isDigits(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') {
                return false;
            }
        }
        return true;
    }

}
