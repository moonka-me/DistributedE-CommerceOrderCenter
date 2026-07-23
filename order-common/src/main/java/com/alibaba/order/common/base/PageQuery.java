package com.alibaba.order.common.base;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Data
public class PageQuery {
    @Min(value = 1, message = "pageNo must be greater than 0")
    private long pageNo = 1;

    @Min(value = 1, message = "pageSize must be greater than 0")
    @Max(value = 200, message = "pageSize must not exceed 200")
    private long pageSize = 20;
}
