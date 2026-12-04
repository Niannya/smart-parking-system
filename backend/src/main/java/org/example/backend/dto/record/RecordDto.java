package org.example.backend.dto.record;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 停车记录响应（01 契约第 6 节 Record）。
 * 管理员和车主使用同一可见 DTO，不返回内部 admin IDs。
 * durationMinutes 用同一向上取整规则；
 * PARKING 以查询时刻计算并提供 estimatedAmountDue、paymentStatus=UNPAID、payment=null；
 * COMPLETED 的 estimatedAmountDue=null，正常收款 paymentStatus=PAID，FREE_RELEASE 为 WAIVED；
 * ABNORMAL 为 ABNORMAL、payment=null。
 */
public class RecordDto {

    private Long id;
    private String recordNo;
    private Long lotId;
    private String lotName;
    private Long vehicleId;
    private String licensePlate;
    private Long spaceId;
    private String areaCode;
    private String spaceCode;
    private Long feeRuleId;
    private OffsetDateTime entryTime;
    private OffsetDateTime exitTime;
    private Long durationMinutes;
    private BigDecimal estimatedAmountDue;
    private String status;
    private String paymentStatus;
    private String abnormalReason;
    private PaymentInfoDto payment;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRecordNo() { return recordNo; }
    public void setRecordNo(String recordNo) { this.recordNo = recordNo; }

    public Long getLotId() { return lotId; }
    public void setLotId(Long lotId) { this.lotId = lotId; }

    public String getLotName() { return lotName; }
    public void setLotName(String lotName) { this.lotName = lotName; }

    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }

    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }

    public Long getSpaceId() { return spaceId; }
    public void setSpaceId(Long spaceId) { this.spaceId = spaceId; }

    public String getAreaCode() { return areaCode; }
    public void setAreaCode(String areaCode) { this.areaCode = areaCode; }

    public String getSpaceCode() { return spaceCode; }
    public void setSpaceCode(String spaceCode) { this.spaceCode = spaceCode; }

    public Long getFeeRuleId() { return feeRuleId; }
    public void setFeeRuleId(Long feeRuleId) { this.feeRuleId = feeRuleId; }

    public OffsetDateTime getEntryTime() { return entryTime; }
    public void setEntryTime(OffsetDateTime entryTime) { this.entryTime = entryTime; }

    public OffsetDateTime getExitTime() { return exitTime; }
    public void setExitTime(OffsetDateTime exitTime) { this.exitTime = exitTime; }

    public Long getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Long durationMinutes) { this.durationMinutes = durationMinutes; }

    public BigDecimal getEstimatedAmountDue() { return estimatedAmountDue; }
    public void setEstimatedAmountDue(BigDecimal estimatedAmountDue) { this.estimatedAmountDue = estimatedAmountDue; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

    public String getAbnormalReason() { return abnormalReason; }
    public void setAbnormalReason(String abnormalReason) { this.abnormalReason = abnormalReason; }

    public PaymentInfoDto getPayment() { return payment; }
    public void setPayment(PaymentInfoDto payment) { this.payment = payment; }
}
