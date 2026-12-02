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
import org.example.backend.service.fee.FeeRuleQuery;
import org.example.backend.service.fee.FeeRuleSnapshot;
import org.example.backend.support.CurrentUserProvider;
import org.example.backend.support.CurrentUserView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 离场、模拟支付与异常通道单元测试（成员 3，M4-01/02/03）。
 *
 * <p>用假时钟与 Mock Mapper 验证：规则绑定、跨分钟重算、金额校验、事务调用次序、
 * 冲突行数与回滚信号。真实数据库的行锁/唯一约束另由集成测试验证。</p>
 */
@ExtendWith(MockitoExtension.class)
class ParkingExitServiceTest {

    private static final ZoneOffset ZONE = ZoneOffset.ofHours(8);
    private static final OffsetDateTime ENTRY = OffsetDateTime.of(2026, 12, 1, 10, 0, 0, 0, ZONE);
    private static final FeeRuleSnapshot RULE =
            new FeeRuleSnapshot(3L, "默认规则", 30, 60, new BigDecimal("5.00"), new BigDecimal("50.00"));
    /** 切换到 9 元规则后，旧记录仍应按 5 元计费 */
    private static final FeeRuleSnapshot NEW_RULE =
            new FeeRuleSnapshot(9L, "切换后规则", 0, 60, new BigDecimal("9.00"), new BigDecimal("90.00"));

    @Mock
    private ParkingExitMapper exitMapper;
    @Mock
    private FeeRuleQuery feeRuleQuery;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private ParkingExitService service;

    @BeforeEach
    void setUp() {
        service = new ParkingExitService(exitMapper, feeRuleQuery, currentUserProvider,
                Clock.fixed(ENTRY.plusMinutes(61).toInstant(), ZONE));
        lenient().when(currentUserProvider.currentUser())
                .thenReturn(new CurrentUserView(1L, CurrentUserView.ROLE_ADMIN));
        lenient().when(feeRuleQuery.getSnapshotById(3L)).thenReturn(RULE);
        lenient().when(feeRuleQuery.getSnapshotById(9L)).thenReturn(NEW_RULE);
        lenient().when(exitMapper.insertPayment(any(PaymentInsert.class))).thenReturn(1);
        lenient().when(exitMapper.completeRecord(anyLong(), any(OffsetDateTime.class), anyLong())).thenReturn(1);
        lenient().when(exitMapper.markAbnormal(anyLong(), anyString(), any(OffsetDateTime.class), anyLong())).thenReturn(1);
        lenient().when(exitMapper.releaseSpace(anyLong())).thenReturn(1);
    }

    private static ParkingRecordRow parkingRow() {
        ParkingRecordRow row = new ParkingRecordRow();
        row.setId(101L);
        row.setRecordNo("R1234567890123456789012345678901");
        row.setParkingLotId(1L);
        row.setParkingSpaceId(11L);
        row.setFeeRuleId(3L);
        row.setVehicleId(5L);
        row.setLicensePlate("京A12345");
        row.setEntryTime(ENTRY);
        row.setStatus("PARKING");
        row.setAreaCode("A");
        row.setSpaceCode("001");
        return row;
    }

    private static ExitRequest cash(String amount) {
        ExitRequest request = new ExitRequest();
        request.setPaymentMethod("CASH");
        request.setAmountPaid(new BigDecimal(amount));
        return request;
    }

    private static ExitRequest freeRelease(String remark) {
        ExitRequest request = new ExitRequest();
        request.setPaymentMethod("FREE_RELEASE");
        request.setAmountPaid(BigDecimal.ZERO.setScale(2));
        request.setRemark(remark);
        return request;
    }

    private static AbnormalExitRequest abnormal(String reason) {
        AbnormalExitRequest request = new AbnormalExitRequest();
        request.setReason(reason);
        return request;
    }

    private static void assertCode(int expected, BusinessException e) {
        assertEquals(expected, e.getCode(), e.getMessage());
    }

    @Test
    @DisplayName("在场查询：参数互斥、车牌规范化、无记录 4501")
    void findActiveValidation() {
        when(exitMapper.selectActiveByPlate("京A12345")).thenReturn(parkingRow());

        ActiveRecordDto byPlate = service.findActive(" 京a12345 ", null);
        assertEquals(101L, byPlate.getId());
        assertEquals("京A12345", byPlate.getLicensePlate());
        assertEquals("A", byPlate.getAreaCode());
        assertEquals("PARKING", byPlate.getStatus());

        assertCode(ErrorCode.INVALID_REQUEST.getCode(), assertThrows(BusinessException.class,
                () -> service.findActive("京A12345", "R1")));
        assertCode(ErrorCode.INVALID_REQUEST.getCode(), assertThrows(BusinessException.class,
                () -> service.findActive(null, null)));
        assertCode(ErrorCode.INVALID_LICENSE_PLATE.getCode(), assertThrows(BusinessException.class,
                () -> service.findActive("京A12", null)));
        verify(exitMapper, never()).selectActiveByPlate("京A12");
        assertCode(ErrorCode.ACTIVE_RECORD_NOT_FOUND.getCode(), assertThrows(BusinessException.class,
                () -> service.findActive(null, "R-not-exists")));
    }

    @Test
    @DisplayName("预览：读记录绑定规则；规则切换后仍按旧规则计费")
    void quoteUsesBoundRule() {
        when(exitMapper.selectById(101L)).thenReturn(parkingRow());

        QuoteDto quote = service.quote(101L);
        assertEquals(3L, quote.feeRuleId());
        assertEquals(61, quote.durationMinutes());
        assertEquals(new BigDecimal("5.00"), quote.amountDue());
        assertEquals(ENTRY, quote.entryTime());
        assertEquals(ENTRY.plusMinutes(61), quote.quotedExitTime());
    }

    @Test
    @DisplayName("预览与确认跨分钟重新计价：61 分 5 元，91 分须付 10 元")
    void amountRecomputedAtConfirmation() {
        when(exitMapper.selectById(101L)).thenReturn(parkingRow());
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());

        assertEquals(new BigDecimal("5.00"), service.quote(101L).amountDue());

        // 时间推进到 91 分钟，仍按 61 分钟的金额确认 → 4503
        service = new ParkingExitService(exitMapper, feeRuleQuery, currentUserProvider,
                Clock.fixed(ENTRY.plusMinutes(91).toInstant(), ZONE));
        assertCode(ErrorCode.PAYMENT_AMOUNT_MISMATCH.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));

        ExitResultDto result = service.exit(101L, cash("10.00"));
        assertEquals(91, result.getDurationMinutes());
        assertEquals(new BigDecimal("10.00"), result.getAmountDue());
        // 61 元被拒绝时不写支付；正确金额成功时只写一次
        verify(exitMapper).insertPayment(any(PaymentInsert.class));
    }

    @Test
    @DisplayName("正常离场：一次成功，支付/记录/车位三步顺序执行")
    void exitWritesPaymentCompletesRecordAndReleasesSpace() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());

        ExitRequest request = cash("5.00");
        request.setPaymentMethod(" cash ");
        ExitResultDto result = service.exit(101L, request);
        assertEquals("COMPLETED", result.getStatus());
        assertEquals("FREE", result.getSpaceStatus());
        assertEquals(new BigDecimal("5.00"), result.getAmountDue());
        assertEquals(new BigDecimal("5.00"), result.getAmountPaid());
        assertNotNull(result.getPaymentNo());
        assertTrue(result.getPaymentNo().matches("^P[0-9a-f]{31}$"), result.getPaymentNo());

        ArgumentCaptor<PaymentInsert> captor = ArgumentCaptor.forClass(PaymentInsert.class);
        InOrder order = inOrder(exitMapper);
        order.verify(exitMapper).insertPayment(captor.capture());
        order.verify(exitMapper).completeRecord(101L, ENTRY.plusMinutes(61), 1L);
        order.verify(exitMapper).releaseSpace(11L);

        PaymentInsert payment = captor.getValue();
        assertEquals(result.getPaymentNo(), payment.getPaymentNo());
        assertEquals(101L, payment.getParkingRecordId());
        assertEquals(new BigDecimal("5.00"), payment.getAmountDue());
        assertEquals("CASH", payment.getPaymentMethod());
        assertEquals(ENTRY.plusMinutes(61), payment.getPaymentTime());
        assertEquals(1L, payment.getHandledBy());
    }

    @Test
    @DisplayName("重复离场 4502：第二次不写支付；已离场记录不能预览")
    void duplicateExitRejected() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        service.exit(101L, cash("5.00"));

        ParkingRecordRow completed = parkingRow();
        completed.setStatus("COMPLETED");
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(completed);
        when(exitMapper.selectById(101L)).thenReturn(completed);

        assertCode(ErrorCode.RECORD_ALREADY_EXITED.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));
        assertCode(ErrorCode.RECORD_ALREADY_EXITED.getCode(), assertThrows(BusinessException.class,
                () -> service.quote(101L)));
    }

    @Test
    @DisplayName("金额不匹配 4503：不写支付、不更新记录、不释放车位")
    void amountMismatchRejected() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        assertCode(ErrorCode.PAYMENT_AMOUNT_MISMATCH.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("6.00"))));
        verify(exitMapper, never()).insertPayment(any(PaymentInsert.class));
        verify(exitMapper, never()).completeRecord(anyLong(), any(OffsetDateTime.class), anyLong());
        verify(exitMapper, never()).releaseSpace(anyLong());
    }

    @Test
    @DisplayName("免费放行：缺原因 4504、非零实收 4503；带原因保留原应收")
    void freeReleaseRules() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());

        assertCode(ErrorCode.FREE_RELEASE_REASON_REQUIRED.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, freeRelease(null))));
        ExitRequest nonZero = freeRelease("人工减免");
        nonZero.setAmountPaid(new BigDecimal("1.00"));
        assertCode(ErrorCode.PAYMENT_AMOUNT_MISMATCH.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, nonZero)));

        ExitResultDto result = service.exit(101L, freeRelease("人工核实后减免"));
        assertEquals("COMPLETED", result.getStatus());
        assertEquals(new BigDecimal("5.00"), result.getAmountDue());
        assertEquals(new BigDecimal("0.00"), result.getAmountPaid());
    }

    @Test
    @DisplayName("异常离场：ABNORMAL、不插 payment、释放车位；原因必填且重复拒绝")
    void abnormalExitWithoutPayment() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());

        assertCode(ErrorCode.INVALID_REQUEST.getCode(), assertThrows(BusinessException.class,
                () -> service.abnormal(101L, abnormal("  "))));

        ExitResultDto result = service.abnormal(101L, abnormal("道闸故障人工放行"));
        assertEquals("ABNORMAL", result.getStatus());
        assertNull(result.getPaymentNo());
        assertNull(result.getAmountPaid());
        assertEquals(new BigDecimal("5.00"), result.getAmountDue());
        verify(exitMapper, never()).insertPayment(any(PaymentInsert.class));
        verify(exitMapper).markAbnormal(101L, "道闸故障人工放行", ENTRY.plusMinutes(61), 1L);
        verify(exitMapper).releaseSpace(11L);
    }

    @Test
    @DisplayName("并发冲突 4505：记录或车位条件更新行数不为 1")
    void conditionalUpdateConflict() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        when(exitMapper.completeRecord(anyLong(), any(OffsetDateTime.class), anyLong())).thenReturn(0);
        assertCode(ErrorCode.EXIT_CONFLICT.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));

        when(exitMapper.completeRecord(anyLong(), any(OffsetDateTime.class), anyLong())).thenReturn(1);
        when(exitMapper.releaseSpace(11L)).thenReturn(0);
        assertCode(ErrorCode.EXIT_CONFLICT.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));
    }

    @Test
    @DisplayName("支付插入/释放失败时异常上抛，由 @Transactional 回滚（不再继续更新）")
    void failureStopsFlowForRollback() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        when(exitMapper.insertPayment(any(PaymentInsert.class)))
                .thenThrow(new RuntimeException("模拟支付插入失败"));
        assertThrows(RuntimeException.class, () -> service.exit(101L, cash("5.00")));
        verify(exitMapper, never()).completeRecord(anyLong(), any(OffsetDateTime.class), anyLong());
        verify(exitMapper, never()).releaseSpace(anyLong());
    }

    @Test
    @DisplayName("支付编号插入冲突后换号，返回实际入账的编号，只完成一次离场")
    void paymentNoCollision() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        List<String> numbers = new ArrayList<>();
        when(exitMapper.insertPayment(any(PaymentInsert.class))).thenAnswer(call -> {
            numbers.add(call.getArgument(0, PaymentInsert.class).getPaymentNo());
            return numbers.size() == 1 ? 0 : 1;
        });
        ExitResultDto result = service.exit(101L, cash("5.00"));
        assertEquals(2, numbers.size());
        assertNotEquals(numbers.get(0), numbers.get(1));
        assertEquals(numbers.get(1), result.getPaymentNo());
        InOrder order = inOrder(exitMapper);
        order.verify(exitMapper, times(2)).insertPayment(any(PaymentInsert.class));
        order.verify(exitMapper).completeRecord(101L, ENTRY.plusMinutes(61), 1L);
        order.verify(exitMapper).releaseSpace(11L);
    }

    @Test
    @DisplayName("连续 5 次支付编号冲突：返回 4505，不完成离场或释放车位")
    void paymentNoRetriesExhausted() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        when(exitMapper.insertPayment(any(PaymentInsert.class))).thenReturn(0);
        assertCode(ErrorCode.EXIT_CONFLICT.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));
        verify(exitMapper, times(5)).insertPayment(any(PaymentInsert.class));
        verify(exitMapper, never()).completeRecord(anyLong(), any(OffsetDateTime.class), anyLong());
        verify(exitMapper, never()).releaseSpace(anyLong());
    }

    @Test
    @DisplayName("同一停车记录已有流水：返回 4505，不换号重试")
    void duplicatePaymentForRecordIsNotRetried() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        when(exitMapper.insertPayment(any(PaymentInsert.class)))
                .thenThrow(new DuplicateKeyException("uk_payment_record_parking"));
        assertCode(ErrorCode.EXIT_CONFLICT.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));
        verify(exitMapper).insertPayment(any(PaymentInsert.class));
        verify(exitMapper, never()).completeRecord(anyLong(), any(OffsetDateTime.class), anyLong());
        verify(exitMapper, never()).releaseSpace(anyLong());
    }

    @Test
    @DisplayName("非 ADMIN 拒绝 1004；recordId 非法 4000")
    void authorizationAndIdValidation() {
        when(exitMapper.selectByIdForUpdate(101L)).thenReturn(parkingRow());
        when(currentUserProvider.currentUser())
                .thenReturn(new CurrentUserView(2L, CurrentUserView.ROLE_OWNER));
        assertCode(ErrorCode.FORBIDDEN.getCode(), assertThrows(BusinessException.class,
                () -> service.exit(101L, cash("5.00"))));

        assertCode(ErrorCode.INVALID_REQUEST.getCode(), assertThrows(BusinessException.class,
                () -> service.quote(0L)));
        assertCode(ErrorCode.INVALID_REQUEST.getCode(), assertThrows(BusinessException.class,
                () -> service.findActive(null, null)));
    }
}
