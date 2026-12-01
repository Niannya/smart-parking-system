package org.example.backend.dto;

import com.fasterxml.jackson.databind.JsonNode;
import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;

/**
 * 新增停车位请求体：{@code {"areaId":2,"spaceCode":"011","description":null}}。
 *
 * <p>归属停车场不在请求里传，由 {@code parking_area -> parking_lot} 反查，避免请求体伪造 lotId。</p>
 */
public class ParkingSpaceCreateRequest extends RejectUnknownJsonRequest {

    private JsonNode areaId;
    private String spaceCode;
    private String description;

    public void setAreaId(JsonNode areaId) {
        this.areaId = areaId;
    }

    /** 只接受正的 JSON 整数，避免小数反序列化成 Long 时被截断为其他区域 ID。 */
    public long requireAreaId() {
        if (areaId == null || !areaId.isIntegralNumber() || !areaId.canConvertToLong() || areaId.longValue() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "areaId 必填，且必须为正整数");
        }
        return areaId.longValue();
    }

    public String getSpaceCode() {
        return spaceCode;
    }

    public void setSpaceCode(String spaceCode) {
        this.spaceCode = spaceCode;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
