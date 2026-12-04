package org.example.backend.dto.record;

import java.time.OffsetDateTime;

/**
 * 管理员记录查询过滤项（01 契约第 6 节）。
 * 过滤项均可省；from/to 应同时提供；空字符串过滤值报 400。
 * 字段名 entryFrom/entryTo 对应接口的 from/to（避开 OGNL 对 from 的解析歧义）。
 */
public class RecordFilter {

    private Long lotId;
    private String licensePlate;
    private String status;
    private Long spaceId;
    private OffsetDateTime entryFrom;
    private OffsetDateTime entryTo;

    public Long getLotId() { return lotId; }
    public void setLotId(Long lotId) { this.lotId = lotId; }

    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getSpaceId() { return spaceId; }
    public void setSpaceId(Long spaceId) { this.spaceId = spaceId; }

    public OffsetDateTime getEntryFrom() { return entryFrom; }
    public void setEntryFrom(OffsetDateTime entryFrom) { this.entryFrom = entryFrom; }

    public OffsetDateTime getEntryTo() { return entryTo; }
    public void setEntryTo(OffsetDateTime entryTo) { this.entryTo = entryTo; }
}
