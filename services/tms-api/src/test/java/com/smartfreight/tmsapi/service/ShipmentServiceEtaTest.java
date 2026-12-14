package com.smartfreight.tmsapi.service;

import com.smartfreight.tmsapi.dto.ShipmentEtaDto;
import com.smartfreight.tmsapi.model.Carrier;
import com.smartfreight.tmsapi.model.Shipment;
import com.smartfreight.tmsapi.repository.CarrierRepository;
import com.smartfreight.tmsapi.repository.RouteRepository;
import com.smartfreight.tmsapi.repository.ShipmentRepository;
import com.smartfreight.tmsapi.repository.TrackingEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The third-party ETA API: the shipment's creation time plus its carrier's average transit time. */
class ShipmentServiceEtaTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 11, 1, 9, 30);

    private ShipmentRepository shipments;
    private ShipmentService service;

    @BeforeEach
    void setUp() {
        CarrierRepository carriers = mock(CarrierRepository.class);
        shipments = mock(ShipmentRepository.class);
        service = new ShipmentService(shipments, carriers, mock(RouteRepository.class),
                mock(TrackingEventRepository.class), mock(PlatformTransactionManager.class));

        Carrier fast = mock(Carrier.class);
        when(fast.getId()).thenReturn("carrier-1");
        when(fast.getAvgTransitDays()).thenReturn(2.5);
        Carrier slow = mock(Carrier.class);
        when(slow.getId()).thenReturn("carrier-2");
        when(slow.getAvgTransitDays()).thenReturn(6.0);
        when(carriers.findAll()).thenReturn(List.of(fast, slow));
    }

    private Shipment shipment(String reference, String carrierId) {
        return new Shipment(reference, "quoted", "Chicago", "Boston", 500, carrierId, 900.0, "Acme", CREATED);
    }

    @Test
    void theEstimateIsTheCreationTimePlusTheCarriersTransitTime() {
        when(shipments.findWithTrackingEventsById("s1")).thenReturn(Optional.of(shipment("SF-2026-0000AAAA", "carrier-1")));

        ShipmentEtaDto eta = service.getEstimatedDelivery("s1");

        assertEquals(CREATED.plusHours(60), eta.estimatedDelivery());
        assertEquals("carrier-1", eta.carrierId());
        assertEquals("SF-2026-0000AAAA", eta.reference());
    }

    @Test
    void eachShipmentUsesItsOwnCarrier() {
        when(shipments.findWithTrackingEventsById("s2")).thenReturn(Optional.of(shipment("SF-2026-0000BBBB", "carrier-2")));

        assertEquals(CREATED.plusHours(144), service.getEstimatedDelivery("s2").estimatedDelivery());
    }

    @Test
    void thirdPartiesCanAskByReferenceNumber() {
        when(shipments.findWithTrackingEventsByReference("SF-2026-0000AAAA"))
                .thenReturn(Optional.of(shipment("SF-2026-0000AAAA", "carrier-1")));

        assertEquals(CREATED.plusHours(60), service.getEstimatedDelivery("SF-2026-0000AAAA").estimatedDelivery());
        verify(shipments, never()).findWithTrackingEventsById("SF-2026-0000AAAA");
    }

    @Test
    void anUnknownShipmentIsNotFound() {
        when(shipments.findWithTrackingEventsById("missing")).thenReturn(Optional.empty());
        when(shipments.findWithTrackingEventsByReference("missing")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.getEstimatedDelivery("missing"));
        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }
}
