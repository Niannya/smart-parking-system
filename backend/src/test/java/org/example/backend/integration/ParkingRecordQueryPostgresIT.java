package org.example.backend.integration;

import org.example.backend.dto.record.RecordFilter;
import org.example.backend.dto.record.RecordRow;
import org.example.backend.mapper.ParkingRecordQueryMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 对真实 Mapper 验证归属、筛选和 [from,to)；仅限显式启用的测试库，样例数据随测试事务回滚。 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:postgresql://localhost:5432/smart_parking_test")
@EnabledIfSystemProperty(named = "parking.it", matches = "true")
@Transactional
class ParkingRecordQueryPostgresIT {
    private static final OffsetDateTime ENTRY_TIME = OffsetDateTime.parse("2026-12-01T00:00:00+08:00");

    @Autowired private JdbcTemplate db;
    @Autowired private ParkingRecordQueryMapper mapper;

    private record LotFixture(long lot, long area, long space, long rule) {}

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private long id(String insert, Object... args) {
        return db.queryForObject(insert + " RETURNING id", Long.class, args);
    }

    private long account(String role) {
        return id("INSERT INTO user_account(username, password_hash, display_name, role) VALUES (?, 'fixture', '样例', ?)",
                suffix(), role);
    }

    private LotFixture lotFixture(long admin) {
        long lot = id("INSERT INTO parking_lot(lot_code,lot_name,address) VALUES (?, '测试场', '测试地址')",
                suffix().substring(0, 20).toUpperCase(Locale.ROOT));
        long area = id("INSERT INTO parking_area(parking_lot_id,area_code,area_name) VALUES (?, 'A', 'A区')", lot);
        long space = id("INSERT INTO parking_space(area_id,space_code) VALUES (?, '001')", area);
        long rule = id("INSERT INTO fee_rule(parking_lot_id,rule_name,created_by) VALUES (?, '旧规则', ?)", lot, admin);
        return new LotFixture(lot, area, space, rule);
    }

    private List<Long> adminRecordIds(RecordFilter filter) {
        return mapper.selectForAdmin(filter).stream().map(RecordRow::getId).toList();
    }

    private long entry(long lot, long space, long rule, long admin, Long vehicle, String plate, OffsetDateTime when) {
        return id("""
                INSERT INTO parking_record(record_no, parking_lot_id, parking_space_id, fee_rule_id,
                    entry_admin_id, exit_admin_id, vehicle_id, license_plate, entry_time, exit_time, status, abnormal_reason)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ABNORMAL', '人工放行')
                """, suffix(), lot, space, rule, admin, admin, vehicle, plate, when, when.plusMinutes(10));
    }

    @Test
    void queriesEnforceVehicleOwnershipAndHalfOpenRange() {
        long admin = account("ADMIN"), a = account("OWNER"), b = account("OWNER");
        LotFixture fixture = lotFixture(admin);
        long lot = fixture.lot(), space = fixture.space(), rule = fixture.rule();
        String plateA = "京A" + suffix().substring(0, 5).toUpperCase(Locale.ROOT);
        String plateB = "京B" + suffix().substring(0, 5).toUpperCase(Locale.ROOT);
        OffsetDateTime t = ENTRY_TIME;
        long temp = entry(lot, space, rule, admin, null, plateA, t.minusDays(1));
        long va = id("INSERT INTO vehicle(owner_user_id,license_plate) VALUES (?, ?)", a, plateA);
        long vb = id("INSERT INTO vehicle(owner_user_id,license_plate) VALUES (?, ?)", b, plateB);
        long own = entry(lot, space, rule, admin, va, plateA, t);
        long other = entry(lot, space, rule, admin, vb, plateB, t.plusDays(1));
        db.update("UPDATE vehicle SET status='DISABLED' WHERE id=?", va);

        assertEquals(List.of(own), mapper.selectForOwner(a, "ABNORMAL").stream().map(RecordRow::getId).toList());
        assertEquals(own, mapper.selectByIdForOwner(own, a).getId());
        assertNull(mapper.selectByIdForOwner(other, a));
        assertNull(mapper.selectByIdForOwner(temp, a));
        assertTrue(mapper.existsById(temp));

        RecordFilter f = new RecordFilter();
        f.setLotId(lot);
        f.setSpaceId(space);
        f.setStatus("ABNORMAL");
        assertEquals(List.of(other, own, temp), adminRecordIds(f));
        f.setEntryFrom(t);
        f.setEntryTo(t.plusDays(1));
        assertEquals(List.of(own), adminRecordIds(f));
    }

    @Test
    void adminFilterByLotExcludesSamePlateInAnotherLot() {
        long admin = account("ADMIN");
        LotFixture target = lotFixture(admin);
        LotFixture other = lotFixture(admin);
        String plate = "京A" + suffix().substring(0, 5).toUpperCase(Locale.ROOT);
        long match = entry(target.lot(), target.space(), target.rule(), admin, null, plate, ENTRY_TIME);
        entry(other.lot(), other.space(), other.rule(), admin, null, plate, ENTRY_TIME);

        RecordFilter f = new RecordFilter();
        f.setLicensePlate(plate); // 两条样例都匹配车牌，只有停车场条件能区分它们。
        f.setLotId(target.lot());
        assertEquals(List.of(match), adminRecordIds(f));
    }

    @Test
    void adminFilterBySpaceExcludesOtherSpaceInSameLot() {
        long admin = account("ADMIN");
        LotFixture fixture = lotFixture(admin);
        long otherSpace = id("INSERT INTO parking_space(area_id,space_code) VALUES (?, '002')", fixture.area());
        String plate = "京A12345";
        long match = entry(fixture.lot(), fixture.space(), fixture.rule(), admin, null, plate, ENTRY_TIME);
        entry(fixture.lot(), otherSpace, fixture.rule(), admin, null, plate, ENTRY_TIME);

        RecordFilter f = new RecordFilter();
        f.setLotId(fixture.lot());
        f.setSpaceId(fixture.space());
        assertEquals(List.of(match), adminRecordIds(f));
    }

    @Test
    void adminFilterByStatusExcludesSamePlateWithDifferentStatus() {
        long admin = account("ADMIN");
        LotFixture fixture = lotFixture(admin);
        String plate = "京A" + suffix().substring(0, 5).toUpperCase(Locale.ROOT);
        long match = entry(fixture.lot(), fixture.space(), fixture.rule(), admin, null, plate, ENTRY_TIME);
        id("""
                INSERT INTO parking_record(record_no, parking_lot_id, parking_space_id, fee_rule_id,
                    entry_admin_id, license_plate, entry_time, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PARKING')
                """, suffix(), fixture.lot(), fixture.space(), fixture.rule(), admin, plate, ENTRY_TIME.plusHours(1));

        RecordFilter f = new RecordFilter();
        f.setLotId(fixture.lot());
        f.setStatus("ABNORMAL");
        assertEquals(List.of(match), adminRecordIds(f));
    }

    @Test
    void adminFilterByPlateExcludesOtherPlateInSameLot() {
        long admin = account("ADMIN");
        LotFixture fixture = lotFixture(admin);
        String plate = "京A12345";
        long match = entry(fixture.lot(), fixture.space(), fixture.rule(), admin, null, plate, ENTRY_TIME);
        entry(fixture.lot(), fixture.space(), fixture.rule(), admin, null, "京B12345", ENTRY_TIME);

        RecordFilter f = new RecordFilter();
        f.setLotId(fixture.lot());
        f.setLicensePlate(plate);
        assertEquals(List.of(match), adminRecordIds(f));
    }
}
