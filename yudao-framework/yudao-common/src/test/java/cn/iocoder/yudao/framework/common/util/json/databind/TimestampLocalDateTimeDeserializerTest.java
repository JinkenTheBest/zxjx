package cn.iocoder.yudao.framework.common.util.json.databind;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TimestampLocalDateTimeDeserializerTest {

    private final ObjectMapper objectMapper = JsonUtils.getObjectMapper();

    @Test
    void deserialize_epochMilliseconds_number() throws Exception {
        long epochMilliseconds = 1_893_456_000_000L;

        LocalDateTime result = objectMapper.readValue(String.valueOf(epochMilliseconds), LocalDateTime.class);

        assertEquals(LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilliseconds), ZoneId.systemDefault()), result);
    }

    @Test
    void deserialize_epochMilliseconds_numericString() throws Exception {
        long epochMilliseconds = 1_893_456_000_000L;

        LocalDateTime result = objectMapper.readValue('"' + String.valueOf(epochMilliseconds) + '"', LocalDateTime.class);

        assertEquals(LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilliseconds), ZoneId.systemDefault()), result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"2029-12-31T00:00:00\"", "\"not-a-number\"", "\"\"", "-1", "\"9223372036854775808\""})
    void deserialize_invalidValue_rejected(String json) {
        assertThrows(Exception.class, () -> objectMapper.readValue(json, LocalDateTime.class));
    }

}
