package org.example.backend.controller;

import org.example.backend.common.ApiResult;
import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;
import org.example.backend.dto.record.RecordDto;
import org.example.backend.dto.record.RecordFilter;
import org.example.backend.service.ParkingRecordQueryService;
import org.example.backend.support.PathIds;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

/** 管理端和车主端的只读记录查询，后者的身份只来自服务端会话。 */
@RestController
public class ParkingRecordQueryController {
    private final ParkingRecordQueryService service;

    public ParkingRecordQueryController(ParkingRecordQueryService service) {
        this.service = service;
    }

    @GetMapping("/api/parking-records")
    public ApiResult<List<RecordDto>> list(@RequestParam MultiValueMap<String, String> params) {
        checkKeys(params, Set.of("lotId", "spaceId", "licensePlate", "status", "from", "to"));
        RecordFilter filter = new RecordFilter();
        if (params.containsKey("lotId")) filter.setLotId(PathIds.parse(params.getFirst("lotId"), "lotId"));
        if (params.containsKey("spaceId")) filter.setSpaceId(PathIds.parse(params.getFirst("spaceId"), "spaceId"));
        filter.setLicensePlate(params.getFirst("licensePlate"));
        filter.setStatus(params.getFirst("status"));
        filter.setEntryFrom(time(params.getFirst("from")));
        filter.setEntryTo(time(params.getFirst("to")));
        return ApiResult.ok(service.listForAdmin(filter));
    }

    @GetMapping("/api/parking-records/{id}")
    public ApiResult<RecordDto> detail(@PathVariable("id") String id,
                                       @RequestParam MultiValueMap<String, String> params) {
        checkKeys(params, Set.of());
        return ApiResult.ok(service.getForAdmin(PathIds.parse(id, "停车记录 ID")));
    }

    @GetMapping("/api/owner/parking-records")
    public ApiResult<List<RecordDto>> listOwn(@RequestParam MultiValueMap<String, String> params) {
        checkKeys(params, Set.of("status"));
        return ApiResult.ok(service.listForOwner(params.getFirst("status")));
    }

    @GetMapping("/api/owner/parking-records/{id}")
    public ApiResult<RecordDto> detailOwn(@PathVariable("id") String id,
                                          @RequestParam MultiValueMap<String, String> params) {
        checkKeys(params, Set.of());
        return ApiResult.ok(service.getForOwner(PathIds.parse(id, "停车记录 ID")));
    }

    private static void checkKeys(MultiValueMap<String, String> params, Set<String> allowed) {
        if (!allowed.containsAll(params.keySet()) || params.values().stream().anyMatch(v -> v.size() != 1)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "存在不支持或重复的查询参数");
        }
    }

    private static OffsetDateTime time(String value) {
        if (value == null) return null;
        try {
            OffsetDateTime parsed = OffsetDateTime.parse(value);
            if (parsed.getYear() >= 1 && parsed.getYear() <= 9999) return parsed;
        } catch (DateTimeParseException ignored) {
            // 与统计接口一致，拒绝无偏移、无效日期。
        }
        throw new BusinessException(ErrorCode.INVALID_DATE_RANGE, "时间须为带偏移的 ISO 8601 时间，年份在 0001 至 9999 之间");
    }
}
