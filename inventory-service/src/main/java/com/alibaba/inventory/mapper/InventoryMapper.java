package com.alibaba.inventory.mapper;

import com.alibaba.inventory.entity.Inventory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {
    @Update("UPDATE t_inventory SET available_stock = available_stock - #{quantity}, " +
        "locked_stock = locked_stock + #{quantity}, update_time = NOW() " +
        "WHERE product_id = #{productId} AND available_stock >= #{quantity}")
    int reserveStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    @Update("UPDATE t_inventory SET locked_stock = locked_stock - #{quantity}, " +
        "update_time = NOW() WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int confirmStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    @Update("UPDATE t_inventory SET available_stock = available_stock + #{quantity}, " +
        "locked_stock = locked_stock - #{quantity}, update_time = NOW() " +
        "WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int releaseReservedStock(@Param("productId") Long productId,
                             @Param("quantity") Integer quantity);

    @Update("UPDATE t_inventory SET available_stock = available_stock + #{quantity}, " +
        "update_time = NOW() WHERE product_id = #{productId}")
    int restockConfirmed(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    // Legacy product-scoped operations remain until order callers migrate to reservations.
    @Update("UPDATE t_inventory SET available_stock = available_stock - #{quantity}, " +
        "locked_stock = locked_stock + #{quantity}, update_time = NOW() " +
        "WHERE product_id = #{productId} AND available_stock >= #{quantity}")
    int deductStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    @Update("UPDATE t_inventory SET locked_stock = locked_stock - #{quantity}, " +
        "update_time = NOW() WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int confirmDeductStock(@Param("productId") Long productId,
                           @Param("quantity") Integer quantity);

    @Update("UPDATE t_inventory SET available_stock = available_stock + #{quantity}, " +
        "locked_stock = locked_stock - #{quantity}, update_time = NOW() " +
        "WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int rollbackStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
}
