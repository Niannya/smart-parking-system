package org.example.backend.service;

import org.example.backend.common.ParkingLotGuard;
import org.example.backend.service.fee.FeeRuleQuery;
import org.example.backend.service.fee.FeeRuleSnapshot;
import org.springframework.stereotype.Component;

/**
 * 入场依赖适配器。
 *
 * <p>锁场委托成员 1 的 {@link ParkingLotGuard#lockActiveLot(Long)}；
 * 取规则委托成员 3 的 {@link FeeRuleQuery#findActiveForLot(Long)}。
 * 两者都已在 {@code dev} 合并，入场服务不再复制锁场/规则 SQL。</p>
 *
 * <p>FeeRuleQuery 在停车场没有生效规则时自行抛 4303，适配器不做额外包装；
 * 调用方处于同一事务，规则快照与入场记录共用 feeRuleId。</p>
 */
@Component
public class ParkingEntryDependencyAdapter implements ParkingEntryDependency {

    private final ParkingLotGuard parkingLotGuard;
    private final FeeRuleQuery feeRuleQuery;

    public ParkingEntryDependencyAdapter(ParkingLotGuard parkingLotGuard, FeeRuleQuery feeRuleQuery) {
        this.parkingLotGuard = parkingLotGuard;
        this.feeRuleQuery = feeRuleQuery;
    }

    @Override
    public void lockActiveLot(Long lotId) {
        parkingLotGuard.lockActiveLot(lotId);
    }

    @Override
    public Long findActiveFeeRuleId(Long lotId) {
        FeeRuleSnapshot snapshot = feeRuleQuery.findActiveForLot(lotId);
        return snapshot == null ? null : snapshot.feeRuleId();
    }
}
