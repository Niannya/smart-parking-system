package org.example.backend.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.math.BigDecimal;

/** 离场请求按契约读取 JSON 原始类型，不改变其他模块的反序列化配置。 */
public final class ExitJsonInput {
    private ExitJsonInput() {}

    public static final class Amount extends JsonDeserializer<BigDecimal> {
        @Override
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.currentToken().isNumeric()) {
                return context.reportInputMismatch(BigDecimal.class, "实收金额必须是 JSON 数字");
            }
            return parser.getDecimalValue();
        }
    }

    public static final class Text extends JsonDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "此字段必须是 JSON 字符串");
            }
            return parser.getText();
        }
    }
}
