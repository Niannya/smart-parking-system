package org.example.backend.service;

import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;
import org.example.backend.dto.AbnormalExitRequest;
import org.example.backend.dto.ActiveRecordDto;
import org.example.backend.dto.ExitRequest;
import org.example.backend.dto.ExitResultDto;
import org.example.backend.dto.ParkingRecordRow;
import org.example.backend.dto.PaymentInsert;
import org.example.backend.dto.QuoteDto;
import org.example.backend.mapper.ParkingExitMapper;
import org.example.backend.service.fee.FeeCalculator;
import org.example.backend.service.fee.FeeRuleQuery;
import org.example.backend.service.fee.FeeRuleSnapshot;
import org.example.backend.support.CurrentUserProvider;
import org.example.backend.support.CurrentUserView;
import org.example.backend.support.PlateNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;

/**
 * 离场与模拟支付（成员 3，M4-01/02/03）。
 *
 * <p>正常离场在一个事务内完成：锁在场记录 → 读取记录绑定的规则 → 用服务器当时 exitTime
 * 重新计算 → 校验支付 → 生成唯一 paymentNo → 插 payment_record → 条件更新记录 COMPLETED
 * 并写 exitTime/exitAdminId → 条件释放 OCCUPIED 车位；任一步行数不为 1 抛 4505 并回滚。
 * 重复操作 409/4502。异常离场不插 payment，默认不计收入。</p>
 *
 * <p>常量与方法签名遵循 01 契约；错误码使用 dev 的 {@link ErrorCode} 枚举，
 * 身份来自 {@link CurrentUserProvider}（服务端会话），车牌按 {@link PlateNormalizer} 规范化。</p>
 */
@Service
public class ParkingExitService {

    private static final int REMARK_MAX_LENGTH = 500;
    private static final int REASON_MAX_LENGTH = 500;
    private static final int PAYMENT_NO_ATTEMPTS = 5;

    private final ParkingExitMapper exitMapper;
    private final FeeRuleQuery feeRuleQuery;
    private final CurrentUserProvider currentUserProvider;
    private final Clock clock;

    @Autowired
    public ParkingExitService(ParkingExitMapper exitMapper, FeeRuleQuery feeRuleQuery,
                              CurrentUserProvider currentUserProvider) {
        this(exitMapper, feeRuleQuery, currentUserProvider, Clock.systemDefaultZone());
    }

    /** 包内可见：单测注入固定时钟，验证预览与确认跨分钟重新计价。 */
    ParkingExitService(ParkingExitMapper exitMapper, FeeRuleQuery feeRuleQuery,
                       CurrentUserProvider currentUserProvider, Clock clock) {
        this.exitMapper = exitMapper;
        this.feeRuleQuery = feeRuleQuery;
        this.currentUserProvider = currentUserProvider;
        this.clock = clock;
    }

    /** GET /api/parking-exits/active：车牌或记录编号恰填一个；无则 404/4501 */
    @Transactional(readOnly = true)
    public ActiveRecordDto findActive(String licensePlate, String recordNo) {
        boolean hasPlate = licensePlate != null && !licensePlate.isBlank();
        boolean hasRecordNo = recordNo != null && !recordNo.isBlank();
        if (hasPlate == hasRecordNo) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "车牌与记录编号必须且只能填写一个");
        }
        String plate = PlateNormalizer.normalize(licensePlate);
        if (hasPlate && !PlateNormalizer.isValid(plate)) {
            throw new BusinessException(ErrorCode.INVALID_LICENSE_PLATE, "车牌格式不正确");
        }
        ParkingRecordRow record = hasPlate
                ? exitMapper.selectActiveByPlate(plate)
                : exitMapper.selectActiveByRecordNo(recordNo.trim());
        if (record == null) {
            throw new BusinessException(ErrorCode.ACTIVE_RECORD_NOT_FOUND, "没有对应的在场停车记录");
        }
        return toActiveDto(record);
    }

    /** GET /api/parking-exits/{recordId}/quote：只接受 PARKING；读取记录绑定的规则而非场当前规则 */
    @Transactional(readOnly = true)
    public QuoteDto quote(Long recordId) {
        ParkingRecordRow record = exitMapper.selectById(requireRecordId(recordId));
        if (record == null) {
            throw new BusinessException(ErrorCode.ACTIVE_RECORD_NOT_FOUND, "停车记录不存在");
        }
        if (!"PARKING".equals(record.getStatus())) {
            throw new BusinessException(ErrorCode.RECORD_ALREADY_EXITED, "该记录已离场，无法预览费用");
        }
        FeeRuleSnapshot rule = feeRuleQuery.getSnapshotById(record.getFeeRuleId());
        OffsetDateTime quotedExitTime = OffsetDateTime.now(clock);
        FeeCalculator.FeeResult result = FeeCalculator.calculate(record.getEntryTime(), quotedExitTime, rule);
        return new QuoteDto(record.getId(), record.getEntryTime(), quotedExitTime,
                result.durationMinutes(), result.amountDue(), rule.feeRuleId());
    }

    /** POST /api/parking-exits/{recordId}：正常离场 + 模拟确认收款；重复 POST 409/4502 */
    @Transactional(rollbackFor = Exception.class)
    public ExitResultDto exit(Long recordId, ExitRequest request) {
        ParkingRecordRow record = exitMapper.selectByIdForUpdate(requireRecordId(recordId));
        if (record == null) {
            throw new BusinessException(ErrorCode.ACTIVE_RECORD_NOT_FOUND, "停车记录不存在");
        }
        if (!"PARKING".equals(record.getStatus())) {
            throw new BusinessException(ErrorCode.RECORD_ALREADY_EXITED, "该记录已离场，不能重复支付");
        }
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "离场请求不能为空");
        }

        // 规则取入场时绑定的 feeRuleId；规则后来切换也不影响已产生的停车记录
        FeeRuleSnapshot rule = feeRuleQuery.getSnapshotById(record.getFeeRuleId());
        OffsetDateTime exitTime = OffsetDateTime.now(clock);
        FeeCalculator.FeeResult result = FeeCalculator.calculate(record.getEntryTime(), exitTime, rule);
        String method = normalizePaymentMethod(request.getPaymentMethod());
        String remark = checkedText(request.getRemark(), "备注", REMARK_MAX_LENGTH);
        BigDecimal amountPaid = validatePayment(method, remark, request.getAmountPaid(), result.amountDue());

        Long adminId = requireAdminId();
        PaymentInsert payment = new PaymentInsert();
        payment.setParkingRecordId(record.getId());
        payment.setAmountDue(result.amountDue());
        payment.setAmountPaid(amountPaid);
        payment.setPaymentMethod(method);
        payment.setPaymentTime(exitTime);
        payment.setRemark(remark);
        payment.setHandledBy(adminId);
        String paymentNo = insertPayment(payment);

        if (exitMapper.completeRecord(record.getId(), exitTime, adminId) != 1) {
            throw new BusinessException(ErrorCode.EXIT_CONFLICT, "离场并发冲突，请刷新后重试");
        }
        if (exitMapper.releaseSpace(record.getParkingSpaceId()) != 1) {
            throw new BusinessException(ErrorCode.EXIT_CONFLICT, "车位释放并发冲突，请刷新后重试");
        }
        return new ExitResultDto(record.getId(), paymentNo, exitTime, result.durationMinutes(),
                result.amountDue(), amountPaid, "COMPLETED", "FREE");
    }

    /** POST /api/parking-exits/{recordId}/abnormal：人工异常处置，原因必填，不生成支付记录 */
    @Transactional(rollbackFor = Exception.class)
    public ExitResultDto abnormal(Long recordId, AbnormalExitRequest request) {
        ParkingRecordRow record = exitMapper.selectByIdForUpdate(requireRecordId(recordId));
        if (record == null) {
            throw new BusinessException(ErrorCode.ACTIVE_RECORD_NOT_FOUND, "停车记录不存在");
        }
        if (!"PARKING".equals(record.getStatus())) {
            throw new BusinessException(ErrorCode.RECORD_ALREADY_EXITED, "该记录已离场，不能重复操作");
        }
        String reason = request == null ? null : checkedText(request.getReason(), "异常离场原因", REASON_MAX_LENGTH);
        if (reason == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "异常离场原因必填");
        }

        FeeRuleSnapshot rule = feeRuleQuery.getSnapshotById(record.getFeeRuleId());
        OffsetDateTime exitTime = OffsetDateTime.now(clock);
        FeeCalculator.FeeResult result = FeeCalculator.calculate(record.getEntryTime(), exitTime, rule);

        if (exitMapper.markAbnormal(record.getId(), reason, exitTime, requireAdminId()) != 1) {
            throw new BusinessException(ErrorCode.EXIT_CONFLICT, "离场并发冲突，请刷新后重试");
        }
        if (exitMapper.releaseSpace(record.getParkingSpaceId()) != 1) {
            throw new BusinessException(ErrorCode.EXIT_CONFLICT, "车位释放并发冲突，请刷新后重试");
        }
        // 不插 payment_record；amountDue 仅作核对参考，amountPaid 为 null，默认不计收入
        return new ExitResultDto(record.getId(), null, exitTime, result.durationMinutes(),
                result.amountDue(), null, "ABNORMAL", "FREE");
    }

    private static String normalizePaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "支付方式不能为空");
        }
        String normalized = method.strip().toUpperCase(Locale.ROOT);
        if (!normalized.equals("CASH") && !normalized.equals("ELECTRONIC")
                && !normalized.equals("FREE_RELEASE")) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "支付方式仅支持 CASH/ELECTRONIC/FREE_RELEASE");
        }
        return normalized;
    }

    /** 支付校验：普通支付实收=应收；免费放行实收 0 且原因非空 */
    private static BigDecimal validatePayment(String method, String remark, BigDecimal paid, BigDecimal amountDue) {
        if ("FREE_RELEASE".equals(method)) {
            if (paid != null && paid.signum() != 0) {
                throw new BusinessException(ErrorCode.PAYMENT_AMOUNT_MISMATCH, "免费放行实收金额必须为 0");
            }
            if (remark == null) {
                throw new BusinessException(ErrorCode.FREE_RELEASE_REASON_REQUIRED, "免费放行必须填写原因");
            }
            return BigDecimal.ZERO.setScale(2);
        }

        if (paid == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "实收金额不能为空");
        }
        if (paid.signum() < 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "实收金额不能为负");
        }
        if (paid.compareTo(amountDue) != 0) {
            throw new BusinessException(ErrorCode.PAYMENT_AMOUNT_MISMATCH,
                    "实收金额与服务端应收额不一致：应收 " + amountDue.toPlainString());
        }
        return paid.setScale(2, RoundingMode.HALF_UP);
    }

    /** 只有 payment_no 撞号才换号；同一停车记录重复收款属于业务冲突。 */
    private String insertPayment(PaymentInsert payment) {
        for (int attempt = 0; attempt < PAYMENT_NO_ATTEMPTS; attempt++) {
            String paymentNo = "P" + UUID.randomUUID().toString().replace("-", "").substring(0, 31);
            payment.setPaymentNo(paymentNo);
            int rows;
            try {
                rows = exitMapper.insertPayment(payment);
            } catch (DuplicateKeyException ex) {
                throw new BusinessException(ErrorCode.EXIT_CONFLICT, "支付记录冲突，请刷新后核对");
            }
            if (rows == 1) {
                return paymentNo;
            }
            if (rows != 0) {
                throw new BusinessException(ErrorCode.EXIT_CONFLICT, "支付记录写入行数异常");
            }
        }
        throw new BusinessException(ErrorCode.EXIT_CONFLICT, "支付编号生成冲突，请重试");
    }

    private Long requireAdminId() {
        CurrentUserView user = currentUserProvider.currentUser();
        if (!CurrentUserView.ROLE_ADMIN.equals(user.role())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅管理员可办理离场");
        }
        return user.id();
    }

    private static Long requireRecordId(Long recordId) {
        if (recordId == null || recordId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "recordId 必须为正整数");
        }
        return recordId;
    }

    private static String checkedText(String value, String label, int limit) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.codePointCount(0, trimmed.length()) > limit) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, label + "最长 " + limit + " 字符");
        }
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static ActiveRecordDto toActiveDto(ParkingRecordRow record) {
        ActiveRecordDto dto = new ActiveRecordDto();
        dto.setId(record.getId());
        dto.setRecordNo(record.getRecordNo());
        dto.setLotId(record.getParkingLotId());
        dto.setLicensePlate(record.getLicensePlate());
        dto.setSpaceId(record.getParkingSpaceId());
        dto.setAreaCode(record.getAreaCode());
        dto.setSpaceCode(record.getSpaceCode());
        dto.setEntryTime(record.getEntryTime());
        dto.setStatus(record.getStatus());
        return dto;
    }
}
