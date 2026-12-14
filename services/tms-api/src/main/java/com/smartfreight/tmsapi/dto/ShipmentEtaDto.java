package com.smartfreight.tmsapi.dto;

import java.time.LocalDateTime;

// The third-party ETA API's answer: which shipment, its carrier and when it should arrive
public record ShipmentEtaDto(
        String shipmentId,
        String reference,
        String status,
        String carrierId,
        LocalDateTime estimatedDelivery
) {}
