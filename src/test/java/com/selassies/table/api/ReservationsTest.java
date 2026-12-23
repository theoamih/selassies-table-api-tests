package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.selassies.table.api.support.Errors.conflict;
import static com.selassies.table.api.support.Errors.invalid;
import static com.selassies.table.api.support.Errors.notFound;
import static com.selassies.table.api.support.Steps.addTable;
import static com.selassies.table.api.support.Steps.book;
import static com.selassies.table.api.support.Steps.bookingsOn;
import static com.selassies.table.api.support.Steps.cancel;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

// Tests for the /api/reservations endpoints. R1 to R15 are the scenario numbers in TESTPLAN.md.
class ReservationsTest extends ApiTest {

    // The invalid bookings that making (R2) and changing (R11) a booking must both refuse.
    static List<InvalidCase> invalidReservations() {
        return InvalidCase.from("invalid-reservations.json");
    }

    // R1
    @Test
    void makesAReservation() {
        int tableId = addTable();
        Map<String, Object> booking = Bodies.reservation(tableId);

        String location = given()
            .contentType(ContentType.JSON)
            .body(booking)
        .when()
            .post("/api/reservations")
        .then()
            .statusCode(201)
            .contentType(ContentType.JSON)
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            // The API adds the seconds to the time.
            .body("time", equalTo("19:30:00"))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")))
            .extract()
            .header("Location");

        // Location must be a real address: following it gives the booking we just made.
        int id = given()
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("tableId", equalTo(tableId))
            .extract()
            .path("id");

        assertThat(
            location,
            endsWith("/api/reservations/" + id)
        );
    }

    // R2: runs once for each case in invalid-reservations.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidReservations")
    void refusesAnInvalidReservation(InvalidCase invalidCase) {
        int tableId = addTable();

        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(Bodies.reservation(tableId)))
        .when()
            .post("/api/reservations")
        .then()
            .spec(invalid(invalidCase.wrongField()));
    }

    // R3
    @Test
    void cannotBookAnUnknownTable() {
        given()
            .contentType(ContentType.JSON)
            .body(Bodies.reservation(999999))
        .when()
            .post("/api/reservations")
        .then()
            .spec(notFound("Table 999999 not found"));
    }

    // R4
    @Test
    void cannotBookATableThatIsTaken() {
        int tableId = addTable();
        int firstBooking = book(Bodies.reservation(tableId));

        // Kofi arrives while the first party is still seated (19:30 to 21:30).
        Map<String, Object> kofi = Bodies.reservation(tableId);
        kofi.put("guestName", "Kofi Mensah");
        kofi.put("time", "20:30");

        given()
            .contentType(ContentType.JSON)
            .body(kofi)
        .when()
            .post("/api/reservations")
        .then()
            .spec(conflict("Table " + tableId + " is already reserved during the requested seating"));

        // Only the first booking was saved.
        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(firstBooking))
        );
    }

    // R5
    @Test
    void canBookATableAsSoonAsThePreviousPartyLeaves() {
        int tableId = addTable();
        // The first party has the table from 19:30 to 21:30.
        book(Bodies.reservation(tableId));

        Map<String, Object> next = Bodies.reservation(tableId);
        next.put("time", "21:30");

        given()
            .contentType(ContentType.JSON)
            .body(next)
        .when()
            .post("/api/reservations")
        .then()
            .statusCode(201)
            .body("time", equalTo("21:30:00"));
    }

    // R6
    @Test
    void listsOnlyTheReservationsForADate() {
        int tableId = addTable();
        int onTheDate = book(Bodies.reservation(tableId));

        Map<String, Object> nextDay = Bodies.reservation(tableId);
        nextDay.put("date", LocalDate.parse(Bodies.futureDate()).plusDays(1).toString());
        int onTheNextDay = book(nextDay);

        given()
            .queryParam("date", Bodies.futureDate())
        .when()
            .get("/api/reservations")
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("date", everyItem(equalTo(Bodies.futureDate())))
            .body("id", hasItem(onTheDate))
            .body("id", not(hasItem(onTheNextDay)));
    }

    // R7
    @Test
    void listDateMustBeADate() {
        given()
            .queryParam("date", "not-a-date")
        .when()
            .get("/api/reservations")
        .then()
            .spec(invalid("date"));
    }

    // R8
    @Test
    void getsOneReservation() {
        int tableId = addTable();
        Map<String, Object> booking = Bodies.reservation(tableId);
        int id = book(booking);

        given()
        .when()
            .get("/api/reservations/{id}", id)
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("id", equalTo(id))
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            .body("time", equalTo("19:30:00"))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")));
    }

    // R9: unknown booking
    @Test
    void unknownReservationIsNotFound() {
        given()
        .when()
            .get("/api/reservations/999999")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // R9: the id is not a number
    @Test
    void reservationIdMustBeANumber() {
        given()
        .when()
            .get("/api/reservations/abc")
        .then()
            .spec(invalid("id"));
    }

    // R10
    @Test
    void changesAReservation() {
        int tableId = addTable();
        int id = book(Bodies.reservation(tableId));

        Map<String, Object> changed = Bodies.reservation(tableId);
        changed.put("time", "20:00");
        changed.put("partySize", 4);
        changed.put("guestName", "Yaa Mensah");

        given()
            .contentType(ContentType.JSON)
            .body(changed)
        .when()
            .put("/api/reservations/{id}", id)
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("id", equalTo(id))
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(changed.get("date")))
            .body("time", equalTo("20:00:00"))
            .body("partySize", equalTo(4))
            .body("guestName", equalTo("Yaa Mensah"))
            .body("phone", equalTo(changed.get("phone")));

        // Ask again, to be sure the change was saved and not only sent back.
        given()
        .when()
            .get("/api/reservations/{id}", id)
        .then()
            .statusCode(200)
            .body("time", equalTo("20:00:00"))
            .body("partySize", equalTo(4))
            .body("guestName", equalTo("Yaa Mensah"));
    }

    // R11: runs once for each case in invalid-reservations.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidReservations")
    void refusesAnInvalidChangeToAReservation(InvalidCase invalidCase) {
        int tableId = addTable();
        int id = book(Bodies.reservation(tableId));

        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(Bodies.reservation(tableId)))
        .when()
            .put("/api/reservations/{id}", id)
        .then()
            .spec(invalid(invalidCase.wrongField()));
    }

    // R12
    @Test
    void cannotChangeAnUnknownReservation() {
        int tableId = addTable();

        given()
            .contentType(ContentType.JSON)
            .body(Bodies.reservation(tableId))
        .when()
            .put("/api/reservations/999999")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // R13
    @Test
    void cannotMoveAReservationOntoATakenSlot() {
        int tableId = addTable();
        // The first party has the table from 19:30 to 21:30.
        book(Bodies.reservation(tableId));

        Map<String, Object> later = Bodies.reservation(tableId);
        later.put("time", "21:30");
        int laterBooking = book(later);

        // Try to move the later booking into the first party's time.
        Map<String, Object> moved = Bodies.reservation(tableId);
        moved.put("time", "20:30");

        given()
            .contentType(ContentType.JSON)
            .body(moved)
        .when()
            .put("/api/reservations/{id}", laterBooking)
        .then()
            .spec(conflict("Table " + tableId + " is already reserved during the requested seating"));

        // The later booking has not moved.
        given()
        .when()
            .get("/api/reservations/{id}", laterBooking)
        .then()
            .statusCode(200)
            .body("time", equalTo("21:30:00"));
    }

    // R14
    @Test
    void cancellingFreesTheTable() {
        int tableId = addTable();
        int cancelled = book(Bodies.reservation(tableId));

        given()
        .when()
            .delete("/api/reservations/{id}", cancelled)
        .then()
            .statusCode(204);

        // The booking can no longer be found.
        given()
        .when()
            .get("/api/reservations/{id}", cancelled)
        .then()
            .spec(notFound("Reservation " + cancelled + " not found"));

        // Someone else can book the same table at the same time.
        int newBooking = book(Bodies.reservation(tableId));

        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(newBooking))
        );
    }

    // R15: unknown booking
    @Test
    void cannotCancelAnUnknownReservation() {
        given()
        .when()
            .delete("/api/reservations/999999")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // R15: already cancelled
    @Test
    void cannotCancelTheSameReservationTwice() {
        int id = book(Bodies.reservation(addTable()));
        cancel(id);

        given()
        .when()
            .delete("/api/reservations/{id}", id)
        .then()
            .spec(notFound("Reservation " + id + " not found"));
    }

    // R15: the id is not a number
    @Test
    void idToCancelMustBeANumber() {
        given()
        .when()
            .delete("/api/reservations/abc")
        .then()
            .spec(invalid("id"));
    }
}
