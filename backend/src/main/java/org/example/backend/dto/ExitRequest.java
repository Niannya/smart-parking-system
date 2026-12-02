package org.example.backend.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;

/**
 * 离场确认请求（01 契约第 5 节）。
 *
 * <p>CASH/ELECTRONIC：amountPaid 必须等于服务端应收额（金额 0 也允许）；
 * FREE_RELEASE：强制 amountPaid=0 且 remark 非空（减免操作，保留原 amountDue 便于核对）。
 * 这里是模拟确认收款，不接真实支付渠道。校验在 Service 手工完成（无 Bean Validation）。</p>
 */
public class ExitRequest {

    private String paymentMethod;
    private BigDecimal amountPaid;
    private String remark;

    public String getPaymentMethod() {
        return paymentMethod;
    }

    @JsonDeserialize(using = ExitJsonInput.Text.class)
    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public BigDecimal getAmountPaid() {
        return amountPaid;
    }

    @JsonDeserialize(using = ExitJsonInput.Amount.class)
    public void setAmountPaid(BigDecimal amountPaid) {
        this.amountPaid = amountPaid;
    }

    public String getRemark() {
        return remark;
    }

    @JsonDeserialize(using = ExitJsonInput.Text.class)
    public void setRemark(String remark) {
        this.remark = remark;
    }
}
