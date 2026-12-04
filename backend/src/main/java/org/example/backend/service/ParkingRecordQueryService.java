package org.example.backend.service;

import org.example.backend.common.BusinessException;
import org.example.backend.common.ErrorCode;
import org.example.backend.dto.record.PaymentInfoDto;
import org.example.backend.dto.record.RecordDto;
import org.example.backend.dto.record.RecordFilter;
import org.example.backend.dto.record.RecordRow;
import org.example.backend.mapper.ParkingRecordQueryMapper;
import org.example.backend.service.fee.FeeCalculator;
import org.example.backend.service.fee.FeeRuleQuery;
import org.example.backend.service.fee.FeeRuleSnapshot;
import org.example.backend.support.CurrentUserProvider;
import org.example.backend.support.CurrentUserView;
import org.example.backend.support.PlateNormalizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 停车记录查询（成员 3，M5-01/02）。
 * 管理员与车主使用同一可见 DTO；车主列表/详情必须 JOIN vehicle 的 owner_user_id = 当前会话用户。
 */
@Service
public class ParkingRecordQueryService {

    private static final Set<String> RECORD_STATUSES = Set.of("PARKING", "COMPLETED", "ABNORMAL");

    private final ParkingRecordQueryMapper recordQueryMapper;
    private final FeeRuleQuery feeRuleQuery;
    private final CurrentUserProvider currentUser;
    private final Clock clock;

    @Autowired
    public ParkingRecordQueryService(ParkingRecordQueryMapper mapper, FeeRuleQuery rules, CurrentUserProvider users) {
        this(mapper, rules, users, Clock.systemUTC());
    }

    ParkingRecordQueryService(ParkingRecordQueryMapper mapper, FeeRuleQuery rules, CurrentUserProvider users, Clock clock) {
        this.recordQueryMapper = mapper;
        this.feeRuleQuery = rules;
        this.currentUser = users;
        this.clock = clock;
    }

    /** 管理员列表：过滤项均可省；from/to 同时提供；按 entryTime DESC, id DESC */
    @Transactional(readOnly = true)
    public List<RecordDto> listForAdmin(RecordFilter filter) {
        requireRole(CurrentUserView.ROLE_ADMIN);
        validateFilter(filter);
        return records(recordQueryMapper.selectForAdmin(filter));
    }

    /** 管理员详情：不存在 404/4601 */
    @Transactional(readOnly = true)
    public RecordDto getForAdmin(Long id) {
        requireRole(CurrentUserView.ROLE_ADMIN);
        RecordRow row = recordQueryMapper.selectByIdForAdmin(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.RECORD_NOT_FOUND, "停车记录不存在");
        }
        return toDto(row, OffsetDateTime.now(clock), new HashMap<>());
    }

    /** 车主列表：只返回本人绑定车辆关联的记录 */
    @Transactional(readOnly = true)
    public List<RecordDto> listForOwner(String status) {
        Long ownerUserId = requireRole(CurrentUserView.ROLE_OWNER);
        String normalizedStatus = normalizeStatus(status);
        return records(recordQueryMapper.selectForOwner(ownerUserId, normalizedStatus));
    }

    /** 车主详情：非本人记录 403/4602；不存在 404/4601 */
    @Transactional(readOnly = true)
    public RecordDto getForOwner(Long id) {
        Long ownerUserId = requireRole(CurrentUserView.ROLE_OWNER);
        RecordRow row = recordQueryMapper.selectByIdForOwner(id, ownerUserId);
        if (row == null) {
            if (recordQueryMapper.existsById(id)) {
                throw new BusinessException(ErrorCode.RECORD_NOT_OWNED, "该停车记录不属于当前车主");
            }
            throw new BusinessException(ErrorCode.RECORD_NOT_FOUND, "停车记录不存在");
        }
        return toDto(row, OffsetDateTime.now(clock), new HashMap<>());
    }

    private Long requireRole(String role) {
        CurrentUserView user = currentUser.currentUser();
        if (!role.equals(user.role())) throw new BusinessException(ErrorCode.FORBIDDEN, "角色不匹配");
        return user.id();
    }

    private void validateFilter(RecordFilter filter) {
        if (filter.getLicensePlate() != null) {
            if (filter.getLicensePlate().isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "过滤值不能为空字符串");
            }
            String plate = PlateNormalizer.normalize(filter.getLicensePlate());
            if (!PlateNormalizer.isValid(plate)) throw new BusinessException(ErrorCode.INVALID_LICENSE_PLATE, "车牌格式不正确");
            filter.setLicensePlate(plate);
        }
        filter.setStatus(normalizeStatus(filter.getStatus()));
        OffsetDateTime from = filter.getEntryFrom();
        OffsetDateTime to = filter.getEntryTo();
        if ((from == null) != (to == null)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "from 与 to 必须同时提供");
        }
        if (from != null && !from.isBefore(to)) {
            throw new BusinessException(ErrorCode.INVALID_DATE_RANGE, "日期范围错误：from 必须早于 to");
        }
        if (from != null) {
            // PG 时间列精确到微秒；两端都向上对齐，保持 [from,to) 边界。
            filter.setEntryFrom(ceilMicros(from));
            filter.setEntryTo(ceilMicros(to));
        }
    }

    private static OffsetDateTime ceilMicros(OffsetDateTime time) {
        int remainder = time.getNano() % 1000;
        return remainder == 0 ? time : time.plusNanos(1000 - remainder);
    }

    private String normalizeStatus(String status) {
        if (status == null) {
            return null;
        }
        if (status.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "过滤值不能为空字符串");
        }
        String normalized = status.strip().toUpperCase(Locale.ROOT);
        if (!RECORD_STATUSES.contains(normalized)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "状态过滤值仅支持 PARKING/COMPLETED/ABNORMAL");
        }
        return normalized;
    }

    private List<RecordDto> records(List<RecordRow> rows) {
        OffsetDateTime asOf = OffsetDateTime.now(clock);
        Map<Long, FeeRuleSnapshot> rules = new HashMap<>();
        return rows.stream().map(row -> toDto(row, asOf, rules)).toList();
    }

    private RecordDto toDto(RecordRow row, OffsetDateTime asOf, Map<Long, FeeRuleSnapshot> rules) {
        RecordDto dto = new RecordDto();
        dto.setId(row.getId());
        dto.setRecordNo(row.getRecordNo());
        dto.setLotId(row.getParkingLotId());
        dto.setLotName(row.getLotName());
        dto.setVehicleId(row.getVehicleId());
        dto.setLicensePlate(row.getLicensePlate());
        dto.setSpaceId(row.getParkingSpaceId());
        dto.setAreaCode(row.getAreaCode());
        dto.setSpaceCode(row.getSpaceCode());
        dto.setFeeRuleId(row.getFeeRuleId());
        dto.setEntryTime(row.getEntryTime());
        dto.setExitTime(row.getExitTime());
        dto.setStatus(row.getStatus());
        dto.setAbnormalReason(row.getAbnormalReason());

        OffsetDateTime end = row.getExitTime() != null ? row.getExitTime() : asOf;
        dto.setDurationMinutes(FeeCalculator.ceilMinutes(row.getEntryTime(), end));

        if ("PARKING".equals(row.getStatus())) {
            FeeRuleSnapshot rule = rules.computeIfAbsent(row.getFeeRuleId(), feeRuleQuery::findSnapshotByIdOrNull);
            if (rule != null) dto.setEstimatedAmountDue(FeeCalculator.calculate(row.getEntryTime(), end, rule).amountDue());
            dto.setPaymentStatus("UNPAID");
            dto.setPayment(null);
        } else if ("COMPLETED".equals(row.getStatus()) && row.getPaymentNo() != null) {
            dto.setPayment(new PaymentInfoDto(row.getPaymentNo(), row.getAmountDue(),
                    row.getAmountPaid(), row.getPaymentMethod(), row.getPaymentTime()));
            dto.setPaymentStatus("FREE_RELEASE".equals(row.getPaymentMethod()) ? "WAIVED" : "PAID");
        } else {
            // ABNORMAL：无支付记录，不计收入
            dto.setPaymentStatus("ABNORMAL".equals(row.getStatus()) ? "ABNORMAL" : null);
            dto.setPayment(null);
        }
        return dto;
    }
}
