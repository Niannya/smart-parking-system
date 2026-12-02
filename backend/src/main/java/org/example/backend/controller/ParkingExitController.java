package org.example.backend.controller;

import org.example.backend.common.ApiResult;
import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;
import org.example.backend.dto.AbnormalExitRequest;
import org.example.backend.dto.ActiveRecordDto;
import org.example.backend.dto.ExitRequest;
import org.example.backend.dto.ExitResultDto;
import org.example.backend.dto.QuoteDto;
import org.example.backend.service.ParkingExitService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在场查询、费用预览、正常离场与异常离场（成员 3，M4-01/02/03，ADMIN）。
 *
 * <p>路径 /api/parking-exits/** 已由 members 1 的 SecurityConfig 限制为 ADMIN。
 * 本控制器只做请求绑定与统一响应包装；业务校验与事务全部在 {@link ParkingExitService}。</p>
 */
@RestController
@RequestMapping("/api/parking-exits")
public class ParkingExitController {

    private final ParkingExitService parkingExitService;

    public ParkingExitController(ParkingExitService parkingExitService) {
        this.parkingExitService = parkingExitService;
    }

    /** 按车牌或记录编号查在场记录；二者恰填一个，无则 404/4501 */
    @GetMapping("/active")
    public ApiResult<ActiveRecordDto> active(@RequestParam(required = false) String licensePlate,
                                             @RequestParam(required = false) String recordNo) {
        return ApiResult.ok(parkingExitService.findActive(licensePlate, recordNo));
    }

    /** 费用预览：只接受 PARKING；预览不锁定最终金额 */
    @GetMapping("/{recordId}/quote")
    public ApiResult<QuoteDto> quote(@PathVariable String recordId) {
        return ApiResult.ok(parkingExitService.quote(requirePositiveId(recordId)));
    }

    /** 正常离场 + 模拟确认收款；重复 POST 409/4502 */
    @PostMapping("/{recordId}")
    public ApiResult<ExitResultDto> exit(@PathVariable String recordId,
                                         @RequestBody ExitRequest request) {
        return ApiResult.ok(parkingExitService.exit(requirePositiveId(recordId), request));
    }

    /** 异常离场：原因必填，不生成支付记录；重复操作 409/4502 */
    @PostMapping("/{recordId}/abnormal")
    public ApiResult<ExitResultDto> abnormal(@PathVariable String recordId,
                                             @RequestBody AbnormalExitRequest request) {
        return ApiResult.ok(parkingExitService.abnormal(requirePositiveId(recordId), request));
    }

    /** 路径参数手工校验（dev 无 Bean Validation），转换失败按 4000 返回 */
    private static Long requirePositiveId(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "recordId 必须为正整数");
        }
    }
}
