package com.selassies.table.api.support;

import io.restassured.http.ContentType;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;

// The steps that many tests need before or after the request they are really about.
public final class Steps {

    private Steps() {
    }

    // Adds a table that belongs to one test only, so no other test can book it. Returns its id.
    public static int addTable() {
        return given()
            .contentType(ContentType.JSON)
            .body(Bodies.table())
        .when()
            .post("/api/tables")
        .then()
            .statusCode(201)
            .extract()
            .path("id");
    }

    // Makes a booking that must succeed, and returns its id.
    public static int book(Map<String, Object> body) {
        return given()
            .contentType(ContentType.JSON)
            .body(body)
        .when()
            .post("/api/reservations")
        .then()
            .statusCode(201)
            .extract()
            .path("id");
    }

    // Cancels a booking that exists.
    public static void cancel(int reservationId) {
        given()
        .when()
            .delete("/api/reservations/{id}", reservationId)
        .then()
            .statusCode(204);
    }

    // The ids of the bookings the API has really saved for one table.
    // It looks at every date, so a booking saved for the wrong day is found too.
    public static List<Integer> bookingsOn(int tableId) {
        // From the list of all bookings, keep the ones on this table, and take their ids.
        String idsOnThisTable = "findAll { it.tableId == " + tableId + " }.id";

        return given()
        .when()
            .get("/api/reservations")
        .then()
            .statusCode(200)
            .extract()
            .path(idsOnThisTable);
    }

    // A new Idempotency-Key, like the one the booking app makes for each booking.
    public static String newKey() {
        return UUID.randomUUID().toString();
    }
}
