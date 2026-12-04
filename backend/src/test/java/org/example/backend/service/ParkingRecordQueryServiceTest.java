package org.example.backend.service;

import org.example.backend.common.BusinessException;
import org.example.backend.dto.record.RecordDto;
import org.example.backend.dto.record.RecordFilter;
import org.example.backend.dto.record.RecordRow;
import org.example.backend.mapper.ParkingRecordQueryMapper;
import org.example.backend.service.fee.FeeRuleQuery;
import org.example.backend.service.fee.FeeRuleSnapshot;
import org.example.backend.support.CurrentUserProvider;
import org.example.backend.support.CurrentUserView;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ParkingRecordQueryServiceTest {
    private static final OffsetDateTime START = OffsetDateTime.parse("2026-12-01T10:00:00+08:00");
    private final ParkingRecordQueryMapper mapper = mock(ParkingRecordQueryMapper.class);
    private final FeeRuleQuery rules = mock(FeeRuleQuery.class);
    private final CurrentUserProvider users = mock(CurrentUserProvider.class);
    private final ParkingRecordQueryService service = new ParkingRecordQueryService(mapper, rules, users,
            Clock.fixed(START.plusMinutes(61).toInstant(), START.getOffset()));

    private void role(String role) {
        when(users.currentUser()).thenReturn(new CurrentUserView(9L, role));
    }

    private RecordRow row(String status) {
        RecordRow r = new RecordRow();
        r.setStatus(status);
        r.setEntryTime(START);
        r.setFeeRuleId(3L);
        if (!status.equals("PARKING")) r.setExitTime(START.plusMinutes(61));
        return r;
    }

    @Test
    void filtersAndParkingEstimateUseBoundRule() {
        role("ADMIN");
        RecordFilter f = new RecordFilter();
        f.setLicensePlate(" 京a12345 ");
        f.setStatus(" parking ");
        f.setEntryFrom(START.plusNanos(1));
        f.setEntryTo(START.plusHours(1));
        when(mapper.selectForAdmin(f)).thenReturn(List.of(row("PARKING"), row("PARKING")));
        when(rules.findSnapshotByIdOrNull(3L)).thenReturn(new FeeRuleSnapshot(3L, "旧版", 30, 60,
                new BigDecimal("5.00"), new BigDecimal("50.00")));
        RecordDto result = service.listForAdmin(f).get(0);
        assertEquals("京A12345", f.getLicensePlate());
        assertEquals("PARKING", f.getStatus());
        assertEquals(START.plusNanos(1000), f.getEntryFrom());
        assertEquals(61L, result.getDurationMinutes());
        assertEquals(new BigDecimal("5.00"), result.getEstimatedAmountDue());
        assertEquals("UNPAID", result.getPaymentStatus());
        assertNull(result.getPayment());
        verify(rules).findSnapshotByIdOrNull(3L);
    }

    @Test
    void incompleteOrReversedRangeIsRejected() {
        role("ADMIN");
        RecordFilter f = new RecordFilter();
        f.setEntryFrom(START);
        assertEquals(4000, assertThrows(BusinessException.class, () -> service.listForAdmin(f)).getCode());
        f.setEntryTo(START);
        assertEquals(4701, assertThrows(BusinessException.class, () -> service.listForAdmin(f)).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void settledRowsUseActualPaymentAndAbnormalRowsHaveNoPayment() {
        role("OWNER");
        RecordRow paid = row("COMPLETED");
        paid.setPaymentNo("P1");
        paid.setAmountDue(BigDecimal.TEN);
        paid.setAmountPaid(BigDecimal.TEN);
        paid.setPaymentMethod("CASH");
        RecordRow waived = row("COMPLETED");
        waived.setPaymentNo("P2");
        waived.setPaymentMethod("FREE_RELEASE");
        waived.setAmountPaid(BigDecimal.ZERO);
        RecordRow abnormal = row("ABNORMAL");
        abnormal.setAbnormalReason("道闸故障");
        when(mapper.selectForOwner(9L, null)).thenReturn(List.of(paid, waived, abnormal));
        List<RecordDto> list = service.listForOwner(null);
        assertEquals("PAID", list.get(0).getPaymentStatus());
        assertEquals("P1", list.get(0).getPayment().paymentNo());
        assertNull(list.get(0).getEstimatedAmountDue());
        assertEquals("WAIVED", list.get(1).getPaymentStatus());
        assertEquals(BigDecimal.ZERO, list.get(1).getPayment().amountPaid());
        assertEquals("ABNORMAL", list.get(2).getPaymentStatus());
        assertNull(list.get(2).getPayment());
        assertEquals("道闸故障", list.get(2).getAbnormalReason());
        verifyNoInteractions(rules);
    }

    @Test
    void deniedDetailsNeverLoadAnotherUsersRecord() {
        role("OWNER");
        when(mapper.existsById(18L)).thenReturn(true);
        assertEquals(4602, assertThrows(BusinessException.class, () -> service.getForOwner(18L)).getCode());
        assertEquals(4601, assertThrows(BusinessException.class, () -> service.getForOwner(19L)).getCode());
        verify(mapper).selectByIdForOwner(18L, 9L);
        verify(mapper, never()).selectByIdForAdmin(anyLong());
        assertEquals(1004, assertThrows(BusinessException.class, () -> service.listForAdmin(new RecordFilter())).getCode());
    }
}
