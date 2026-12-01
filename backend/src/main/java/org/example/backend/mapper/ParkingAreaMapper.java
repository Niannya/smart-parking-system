package org.example.backend.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.example.backend.entity.ParkingArea;

import java.util.List;

/**
 * 停车区域数据访问。SQL 全部写在 resources/mapper/ParkingAreaMapper.xml。
 *
 * <p>行锁说明：区域新增与状态变更都先用成员 1 的 {@code ParkingLotGuard} 锁住所属停车场行，
 * 再读取/更新区域，与入场、车位、收费规则切换保持同一加锁顺序（停车场 → 区域 → 车位）。
 * 加锁前只按区域 ID 取所属停车场 ID，不读取会被并发改掉的状态字段。</p>
 */
@Mapper
public interface ParkingAreaMapper {

    /** 按停车场查询区域，status 为 null 时不过滤；按 areaCode 升序。 */
    List<ParkingArea> selectByLot(@Param("lotId") Long lotId, @Param("status") String status);

    ParkingArea selectById(@Param("id") Long id);

    /**
     * 只取区域所属的停车场 ID，用于「先拿停车场锁、再读区域状态」。
     * 返回 null 表示区域不存在；不要用 selectById 代替，避免把锁前的旧状态带进业务判断。
     */
    Long selectLotIdById(@Param("id") Long id);

    /** 同一停车场内区域编号是否已存在。 */
    int countByLotAndCode(@Param("lotId") Long lotId, @Param("areaCode") String areaCode);

    int insert(ParkingArea area);

    /** 只更新名称和说明，不动 areaCode。 */
    int updateInfo(ParkingArea area);

    /** 条件更新：只有当前状态等于 expectedStatus 才改成 status，返回 1 表示成功。 */
    int updateStatus(@Param("id") Long id,
                     @Param("status") String status,
                     @Param("expectedStatus") String expectedStatus);

    int deleteById(@Param("id") Long id);

    /** 该区域下的车位数，用于「有车位不能删」判断。 */
    int countSpacesByArea(@Param("areaId") Long areaId);

    /** 该区域下处于「停车中」的记录数，用于「有在场车辆不能停用」判断。 */
    int countParkingRecordsByArea(@Param("areaId") Long areaId);
}
