package org.example.backend.integration;

import com.fasterxml.jackson.databind.node.LongNode;
import org.example.backend.common.BusinessException;
import org.example.backend.dto.ParkingEntryRequest;
import org.example.backend.dto.ParkingEntryResult;
import org.example.backend.service.ParkingEntryService;
import org.example.backend.support.CurrentUserProvider;
import org.example.backend.support.CurrentUserView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * 入场与成员 1 {@code ParkingLotGuard}、成员 3 {@code FeeRuleQuery} 的真实装配测试。
 *
 * <p>与 {@link ParkingEntryPostgresIT} 的区别：本类不替换 {@code ParkingEntryDependency}，
 * 直接使用生产 {@code ParkingEntryDependencyAdapter}，验证两个依赖在真实 PostgreSQL 上
 * 能被正确注入并完成同一事务内的锁场、取规则。</p>
 *
 * <p>默认 {@code mvn test} 会跳过本类；需要先确认 {@code smart_parking_test} 存在种子数据，
 * 再执行：{@code .\mvnw.cmd -o test -Dparking.it=true -Dtest=ParkingEntryRealDependencyIT}。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/smart_parking_test",
        "spring.datasource.username=postgres",
        "spring.datasource.password=123456",
        "spring.datasource.driver-class-name=org.postgresql.Driver"
})
@EnabledIfSystemProperty(named = "parking.it", matches = "true")
class ParkingEntryRealDependencyIT {

    @Autowired
    private ParkingEntryService parkingEntryService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private CurrentUserProvider currentUserProvider;

    @BeforeEach
    void setUp() {
        resetDatabase();
        when(currentUserProvider.currentUser())
                .thenReturn(new CurrentUserView(1L, CurrentUserView.ROLE_ADMIN));
    }

    @AfterEach
    void tearDown() {
        resetDatabase();
    }

    @Test
    void bindsActiveFeeRuleAndActiveVehicleThroughRealAdapter() {
        Long activeRuleId = jdbcTemplate.queryForObject(
                "SELECT id FROM fee_rule WHERE parking_lot_id = 1 AND is_active = TRUE "
                        + "ORDER BY effective_from DESC, id DESC LIMIT 1", Long.class);
        Long vehicleId = jdbcTemplate.queryForObject(
                "SELECT id FROM vehicle WHERE license_plate = '京A12345' AND status = 'ACTIVE'", Long.class);

        ParkingEntryResult result = parkingEntryService.enter(request("京A12345", 1L));

        assertEquals(activeRuleId, result.getFeeRuleId());
        assertEquals("PARKING", result.getStatus());
        assertNotNull(result.getRecordNo());
        assertEquals(vehicleId, jdbcTemplate.queryForObject(
                "SELECT vehicle_id FROM parking_record WHERE record_no = ?", Long.class, result.getRecordNo()));
        assertEquals("OCCUPIED", jdbcTemplate.queryForObject(
                "SELECT status FROM parking_space WHERE id = ?", String.class, result.getSpaceId()));
    }

    @Test
    void noActiveRuleFromRealFeeRuleQueryRejectsWith4303() {
        int freeBefore = countFreeSpaces(1L);
        jdbcTemplate.update("UPDATE fee_rule SET is_active = FALSE WHERE parking_lot_id = 1");

        BusinessException exception = assertThrows(BusinessException.class,
                () -> parkingEntryService.enter(request("京A66666", 1L)));

        assertEquals(4303, exception.getCode());
        assertEquals(0, countRecords("京A66666"));
        assertEquals(freeBefore, countFreeSpaces(1L));
    }

    @Test
    void disabledLotRejectedByRealGuardWith2005() {
        int freeBefore = countFreeSpaces(1L);
        jdbcTemplate.update("UPDATE parking_lot SET status = 'DISABLED' WHERE id = 1");

        BusinessException exception = assertThrows(BusinessException.class,
                () -> parkingEntryService.enter(request("京A33333", 1L)));

        assertEquals(2005, exception.getCode());
        assertEquals(0, countRecords("京A33333"));
        assertEquals(freeBefore, countFreeSpaces(1L));
    }

    @Test
    void unboundPlateStoredAsTemporaryCarWithRealRule() {
        Long ruleId = jdbcTemplate.queryForObject(
                "SELECT id FROM fee_rule WHERE parking_lot_id = 1 AND is_active = TRUE "
                        + "ORDER BY effective_from DESC, id DESC LIMIT 1", Long.class);

        ParkingEntryResult result = parkingEntryService.enter(request("川A88888", 1L));

        assertEquals(ruleId, result.getFeeRuleId());
        assertNull(jdbcTemplate.queryForObject(
                "SELECT vehicle_id FROM parking_record WHERE record_no = ?", Long.class, result.getRecordNo()));
    }

    private ParkingEntryRequest request(String plate, Long lotId) {
        ParkingEntryRequest request = new ParkingEntryRequest();
        request.setLotId(lotId == null ? null : LongNode.valueOf(lotId));
        request.setLicensePlate(plate);
        return request;
    }

    private int countFreeSpaces(Long lotId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM parking_space s JOIN parking_area a ON a.id = s.area_id "
                        + "WHERE a.parking_lot_id = ? AND a.status = 'ACTIVE' AND s.status = 'FREE'",
                Integer.class, lotId);
    }

    private int countRecords(String plate) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM parking_record WHERE license_plate = ? AND status = 'PARKING'",
                Integer.class, plate);
    }

    private void resetDatabase() {
        jdbcTemplate.update("DELETE FROM parking_record");
        jdbcTemplate.update("UPDATE parking_space SET status = 'FREE'");
        jdbcTemplate.update("UPDATE parking_area SET status = 'ACTIVE'");
        jdbcTemplate.update("UPDATE parking_lot SET status = 'ACTIVE'");
        jdbcTemplate.update("UPDATE vehicle SET status = 'ACTIVE'");
        jdbcTemplate.update("UPDATE fee_rule SET is_active = TRUE");
    }
}
