package com.agencecolis.notification.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PushNotifierTest {

    @Test
    void dropsOnlyUnregisteredDevices() throws Exception {
        String body = """
                {"data":[
                  {"status":"ok","id":"1"},
                  {"status":"error","details":{"error":"DeviceNotRegistered"}},
                  {"status":"error","details":{"error":"MessageRateExceeded"}}
                ]}
                """;
        List<String> drop = PushNotifier.tokensToDrop(
                new ObjectMapper().readTree(body),
                List.of("ExponentPushToken[a]", "ExponentPushToken[b]", "ExponentPushToken[c]")
        );
        assertEquals(List.of("ExponentPushToken[b]"), drop);
    }

    @Test
    void arrivalCopyKeepsThePickupCodeOutOfTheText() {
        ShipperPushListener.Copy arrived = ShipperPushListener.copyFor("ARRIVED");
        ShipperPushListener.Copy delivered = ShipperPushListener.copyFor("DELIVERED");
        assertEquals("Le code de retrait est dans le suivi.", arrived.body());
        assertEquals("Votre colis a été remis. Le code de retrait est dans le suivi.", delivered.body());
        assertEquals(null, ShipperPushListener.copyFor("CREATED"));
    }
}
