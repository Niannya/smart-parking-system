package org.example.backend.dto.record;

import java.time.OffsetDateTime;

/**
 * 停车记录查询行（成员 3 内部行：JOIN 所属场、空间，LEFT JOIN payment_record）。
 */
public class RecordRow {

    private Long id;
    private String recordNo;
    private Long parkingLotId;
    private String lotName;
    private Long vehicleId;
    private String licensePlate;
    private Long parkingSpaceId;
    private String areaCode;
    private String spaceCode;
    private Long feeRuleId;
    private OffsetDateTime entryTime;
    private OffsetDateTime exitTime;
    private String status;
    private String abnormalReason;
    // LEFT JOIN payment_record（可为空）
    private String paymentNo;
    private java.math.BigDecimal amountDue;
    private java.math.BigDecimal amountPaid;
    private String paymentMethod;
    private OffsetDateTime paymentTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRecordNo() { return recordNo; }
    public void setRecordNo(String recordNo) { this.recordNo = recordNo; }

    public Long getParkingLotId() { return parkingLotId; }
    public void setParkingLotId(Long parkingLotId) { this.parkingLotId = parkingLotId; }

    public String getLotName() { return lotName; }
    public void setLotName(String lotName) { this.lotName = lotName; }

    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }

    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }

    public Long getParkingSpaceId() { return parkingSpaceId; }
    public void setParkingSpaceId(Long parkingSpaceId) { this.parkingSpaceId = parkingSpaceId; }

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

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getAbnormalReason() { return abnormalReason; }
    public void setAbnormalReason(String abnormalReason) { this.abnormalReason = abnormalReason; }

    public String getPaymentNo() { return paymentNo; }
    public void setPaymentNo(String paymentNo) { this.paymentNo = paymentNo; }

    public java.math.BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(java.math.BigDecimal amountDue) { this.amountDue = amountDue; }

    public java.math.BigDecimal getAmountPaid() { return amountPaid; }
    public void setAmountPaid(java.math.BigDecimal amountPaid) { this.amountPaid = amountPaid; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public OffsetDateTime getPaymentTime() { return paymentTime; }
    public void setPaymentTime(OffsetDateTime paymentTime) { this.paymentTime = paymentTime; }
}
