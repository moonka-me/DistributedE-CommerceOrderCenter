package com.alibaba.inventory.mapper;

import com.alibaba.inventory.entity.Inventory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {
    
    /**
     * 扣减库存
     */
    @Update("UPDATE t_inventory SET available_stock = available_stock - #{quantity}, " +
            "locked_stock = locked_stock + #{quantity}, update_time = NOW() " +
            "WHERE product_id = #{productId} AND available_stock >= #{quantity}")
    int deductStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
    
    /**
     * 确认扣减库存（从锁定库存转为已扣减）
     */
    @Update("UPDATE t_inventory SET locked_stock = locked_stock - #{quantity}, " +
            "update_time = NOW() WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int confirmDeductStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
    
    /**
     * 回滚库存
     */
    @Update("UPDATE t_inventory SET available_stock = available_stock + #{quantity}, " +
            "locked_stock = locked_stock - #{quantity}, update_time = NOW() " +
            "WHERE product_id = #{productId} AND locked_stock >= #{quantity}")
    int rollbackStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
}
