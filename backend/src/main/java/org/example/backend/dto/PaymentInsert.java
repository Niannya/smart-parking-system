package org.example.backend.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** 支付记录插入参数（内部使用，不对客户端暴露）。 */
public class PaymentInsert {

    private String paymentNo;
    private Long parkingRecordId;
    private BigDecimal amountDue;
    private BigDecimal amountPaid;
    private String paymentMethod;
    private OffsetDateTime paymentTime;
    private String remark;
    private Long handledBy;

    public String getPaymentNo() {
        return paymentNo;
    }

    public void setPaymentNo(String paymentNo) {
        this.paymentNo = paymentNo;
    }

    public Long getParkingRecordId() {
        return parkingRecordId;
    }

    public void setParkingRecordId(Long parkingRecordId) {
        this.parkingRecordId = parkingRecordId;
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

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public OffsetDateTime getPaymentTime() {
        return paymentTime;
    }

    public void setPaymentTime(OffsetDateTime paymentTime) {
        this.paymentTime = paymentTime;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public Long getHandledBy() {
        return handledBy;
    }

    public void setHandledBy(Long handledBy) {
        this.handledBy = handledBy;
    }
}
