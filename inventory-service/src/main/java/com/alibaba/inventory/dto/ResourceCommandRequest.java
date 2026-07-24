package com.alibaba.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class ResourceCommandRequest {
    @NotNull
    private Long tenantId;

    @NotBlank
    private String orderNo;

    @NotBlank
    private String requestId;

    @Valid
    @NotEmpty
    private List<InventoryReserveRequest.Item> items;
}
