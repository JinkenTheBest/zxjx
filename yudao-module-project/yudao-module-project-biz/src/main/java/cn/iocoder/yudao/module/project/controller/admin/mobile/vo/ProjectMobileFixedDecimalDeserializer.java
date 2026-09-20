package cn.iocoder.yudao.module.project.controller.admin.mobile.vo;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Deserializes a plain fixed-point decimal without accepting scientific notation.
 */
public class ProjectMobileFixedDecimalDeserializer extends JsonDeserializer<BigDecimal> {

    private static final Pattern PLAIN_DECIMAL_PATTERN = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    @Override
    public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        JsonToken token = parser.currentToken();
        if (token != JsonToken.VALUE_NUMBER_INT
                && token != JsonToken.VALUE_NUMBER_FLOAT
                && token != JsonToken.VALUE_STRING) {
            return (BigDecimal) context.handleUnexpectedToken(BigDecimal.class, parser);
        }
        String source = parser.getText();
        if (!PLAIN_DECIMAL_PATTERN.matcher(source).matches()) {
            throw context.weirdStringException(source, BigDecimal.class,
                    "amount must use plain decimal notation");
        }
        return new BigDecimal(source);
    }

}
