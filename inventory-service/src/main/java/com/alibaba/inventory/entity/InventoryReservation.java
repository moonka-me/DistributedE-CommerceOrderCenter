package com.alibaba.inventory.entity;

import com.alibaba.order.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_inventory_reservation")
public class InventoryReservation extends BaseEntity {
    @TableId(value = "reservation_id", type = IdType.ASSIGN_ID)
    private Long reservationId;

    private String orderNo;
    private Long productId;
    private Integer quantity;
    private String requestId;
    private String requestHash;
    private LocalDateTime expireTime;
    private State state;

    @Version
    private Integer version;

    public enum State {
        RESERVED,
        CONFIRMED,
        RELEASED,
        RESTOCKED,
        EXPIRED
    }
}
