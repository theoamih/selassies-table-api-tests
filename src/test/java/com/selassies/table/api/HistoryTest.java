package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.selassies.table.api.support.Errors.invalid;
import static com.selassies.table.api.support.Errors.notFound;
import static com.selassies.table.api.support.Steps.addTable;
import static com.selassies.table.api.support.Steps.book;
import static com.selassies.table.api.support.Steps.cancel;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.notNullValue;

// Tests for GET /api/reservations/{id}/history. H1 and H2 are the scenario numbers in TESTPLAN.md.
@Feature("Booking history")
class HistoryTest extends ApiTest {

    // H1
    @Test
    @DisplayName("Every change to a booking is kept, in order")
    @Story("Following a booking")
    @Severity(SeverityLevel.NORMAL)
    void showsEveryChangeInOrder() {
        int tableId = addTable();
        int id = book(Bodies.reservation(tableId));

        // Change the guest's name, then cancel.
        Map<String, Object> renamed = Bodies.reservation(tableId);
        renamed.put("guestName", "Yaa Mensah");

        given()
            .contentType(ContentType.JSON)
            .body(renamed)
        .when()
            .put("/api/reservations/{id}", id)
        .then()
            .statusCode(200);

        cancel(id);

        given()
        .when()
            .get("/api/reservations/{id}/history", id)
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            // One event for each thing that happened, oldest first.
            .body("event", contains("CREATED", "UPDATED", "CANCELLED"))
            .body("timestamp", everyItem(notNullValue()))
            // Each event shows the booking as it was at that moment.
            .body("reservation.id", everyItem(equalTo(id)))
            .body("reservation.tableId", everyItem(equalTo(tableId)))
            .body("reservation.guestName", contains("Yaa Boateng", "Yaa Mensah", "Yaa Mensah"))
            .body("reservation.status", contains("CONFIRMED", "CONFIRMED", "CANCELLED"))
            // Only the last four digits of the phone number are shown.
            .body("reservation.phone", everyItem(equalTo("******0001")));
    }

    // H2: unknown booking
    @Test
    @DisplayName("A booking that never existed has no history")
    @Story("Following a booking")
    @Severity(SeverityLevel.NORMAL)
    void unknownReservationHasNoHistory() {
        given()
        .when()
            .get("/api/reservations/999999/history")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // H2: the id is not a number
    @Test
    @DisplayName("Asking for history with an id that is not a number is refused")
    @Story("Following a booking")
    @Severity(SeverityLevel.NORMAL)
    void reservationIdMustBeANumber() {
        given()
        .when()
            .get("/api/reservations/abc/history")
        .then()
            .spec(invalid("id"));
    }
}
