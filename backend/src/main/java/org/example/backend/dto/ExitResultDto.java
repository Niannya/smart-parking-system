package org.example.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 离场结果（01 契约第 5 节 ExitResult）。
 * 异常离场 paymentNo 与 amountPaid 为 null、不生成支付记录、默认不计收入。
 */
public class ExitResultDto {

    private Long recordId;
    private String paymentNo;
    private OffsetDateTime exitTime;
    private long durationMinutes;
    private BigDecimal amountDue;
    private BigDecimal amountPaid;
    private String status;
    private String spaceStatus;

    public ExitResultDto() {
    }

    public ExitResultDto(Long recordId, String paymentNo, OffsetDateTime exitTime,
                         long durationMinutes, BigDecimal amountDue, BigDecimal amountPaid,
                         String status, String spaceStatus) {
        this.recordId = recordId;
        this.paymentNo = paymentNo;
        this.exitTime = exitTime;
        this.durationMinutes = durationMinutes;
        this.amountDue = amountDue;
        this.amountPaid = amountPaid;
        this.status = status;
        this.spaceStatus = spaceStatus;
    }

    public Long getRecordId() {
        return recordId;
    }

    public void setRecordId(Long recordId) {
        this.recordId = recordId;
    }

    public String getPaymentNo() {
        return paymentNo;
    }

    public void setPaymentNo(String paymentNo) {
        this.paymentNo = paymentNo;
    }

    public OffsetDateTime getExitTime() {
        return exitTime;
    }

    public void setExitTime(OffsetDateTime exitTime) {
        this.exitTime = exitTime;
    }

    public long getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(long durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public BigDecimal getAmountDue() {
        return amountDue;
    }

    public void setAmountDue(BigDecimal amountDue) {
        this.amountDue = amountDue;
    }

    public BigDecimal getAmountPaid() {
        return amountPaid;
    }

    public void setAmountPaid(BigDecimal amountPaid) {
        this.amountPaid = amountPaid;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getSpaceStatus() {
        return spaceStatus;
    }

    public void setSpaceStatus(String spaceStatus) {
        this.spaceStatus = spaceStatus;
    }
}
