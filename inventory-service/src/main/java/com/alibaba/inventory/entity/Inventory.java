package com.alibaba.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存实体
 */
@Data
@TableName("t_inventory")
public class Inventory {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    
    private Long productId;
    private Integer totalStock;
    private Integer availableStock;
    private Integer lockedStock;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
