package org.example.backend.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.example.backend.dto.ParkingRecordRow;
import org.example.backend.dto.PaymentInsert;

import java.time.OffsetDateTime;

/**
 * 离场专用 Mapper（成员 3，M4-01/02/03；独立 XML：ParkingExitMapper.xml）。
 *
 * <p>按记录 ID 读并行锁，不改成员 2 的 ParkingEntryMapper 与 ParkingRecord 实体。
 * 支付插入、记录状态更新、车位释放都在同一事务中完成；条件更新的行数由 Service 校验。</p>
 */
@Mapper
public interface ParkingExitMapper {

    /** 按规范化车牌查在场记录（JOIN 区域/车位码） */
    ParkingRecordRow selectActiveByPlate(@Param("licensePlate") String licensePlate);

    /** 按记录编号查在场记录 */
    ParkingRecordRow selectActiveByRecordNo(@Param("recordNo") String recordNo);

    ParkingRecordRow selectById(@Param("id") Long id);

    /** 行锁读在场记录：SELECT ... FOR UPDATE */
    ParkingRecordRow selectByIdForUpdate(@Param("id") Long id);

    int insertPayment(PaymentInsert payment);

    /** 条件完成记录：WHERE id AND status='PARKING'，返回受影响行数（须为 1） */
    int completeRecord(@Param("id") Long id,
                       @Param("exitTime") OffsetDateTime exitTime,
                       @Param("exitAdminId") Long exitAdminId);

    /** 条件释放车位：WHERE id AND status='OCCUPIED'，返回受影响行数（须为 1） */
    int releaseSpace(@Param("spaceId") Long spaceId);

    /** 条件标记异常离场：WHERE id AND status='PARKING'，返回受影响行数（须为 1） */
    int markAbnormal(@Param("id") Long id,
                     @Param("reason") String reason,
                     @Param("exitTime") OffsetDateTime exitTime,
                     @Param("exitAdminId") Long exitAdminId);

    boolean paymentNoExists(@Param("paymentNo") String paymentNo);

    /** 测试断言用：某记录的支付笔数 */
    int countPaymentsByRecord(@Param("recordId") Long recordId);
}
