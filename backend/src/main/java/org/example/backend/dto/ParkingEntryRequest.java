package org.example.backend.dto;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;

/**
 * 车辆入场请求体：{@code {"lotId":1,"licensePlate":"京A12345"}}。
 *
 * <p>管理员 ID、规则 ID、车位、入场时间、状态全部由服务端决定；请求里出现这些字段
 * 会被 {@link RejectUnknownJsonRequest} 收集并拒绝（4000）。</p>
 */
public class ParkingEntryRequest extends RejectUnknownJsonRequest {

    private JsonNode lotId;
    private String licensePlate;

    public void setLotId(JsonNode lotId) {
        this.lotId = lotId;
    }

    /** 只接受正的 JSON 整数，避免小数反序列化成 Long 时被截断为其他停车场 ID。 */
    public long requireLotId() {
        if (lotId == null || !lotId.isIntegralNumber() || !lotId.canConvertToLong() || lotId.longValue() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "lotId 必填，且必须为正整数");
        }
        return lotId.longValue();
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }
}
