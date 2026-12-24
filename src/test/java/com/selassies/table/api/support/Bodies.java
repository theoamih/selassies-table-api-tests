package com.selassies.table.api.support;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

// Valid request bodies. A test starts from one of these and changes only what it is about.
public final class Bodies {

    // The seats of a table made by table(). A bigger party does not fit.
    public static final int SEATS = 4;

    // The time of every booking, unless a test changes it. The API adds the seconds in its answers.
    public static final String TIME = "19:30";
    public static final String TIME_IN_ANSWERS = "19:30:00";

    // Phone numbers that cannot belong to anyone. Their last digits differ, so a test can tell them apart.
    public static final String YAAS_PHONE = "0000000001";
    public static final String KOFIS_PHONE = "0000000002";

    // Where the restaurant is. The API uses the same time zone to decide which dates are in the past.
    private static final ZoneId RESTAURANT_TIME_ZONE = ZoneId.of("Africa/Accra");

    private Bodies() {
    }

    // A date the API accepts on any day the suite runs, because it is worked out from today.
    public static String futureDate() {
        return LocalDate
            .now(RESTAURANT_TIME_ZONE)
            .plusDays(30)
            .toString();
    }

    // The body for adding or changing a table.
    public static Map<String, Object> table() {
        Map<String, Object> body = new HashMap<>();

        body.put("label", "Test table");
        body.put("seats", SEATS);
        body.put("area", "Garden");

        return body;
    }

    // The body for booking with a key. The table is in the URL, so it is not in here.
    public static Map<String, Object> keyedReservation() {
        Map<String, Object> body = new HashMap<>();

        body.put("date", futureDate());
        body.put("time", TIME);
        body.put("partySize", 3);
        body.put("guestName", "Yaa Boateng");
        body.put("phone", YAAS_PHONE);

        return body;
    }

    // The body for booking without a key, or for changing a booking.
    public static Map<String, Object> reservation(int tableId) {
        Map<String, Object> body = keyedReservation();

        body.put("tableId", tableId);

        return body;
    }
}
