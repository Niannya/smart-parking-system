package org.example.backend.dto;

/** 异常离场请求：人工处置通道，原因必填（Service 手工校验）。 */
public class AbnormalExitRequest {

    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
