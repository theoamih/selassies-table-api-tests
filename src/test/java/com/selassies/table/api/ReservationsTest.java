package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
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
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

// Tests for the /api/reservations endpoints. R1 to R16 are the scenario numbers in TESTPLAN.md.
@Feature("Managing reservations")
class ReservationsTest extends ApiTest {

    // The invalid bookings that making (R2) and changing (R11) a booking must both refuse.
    static List<InvalidCase> invalidReservations() {
        return InvalidCase.from("invalid-reservations.json");
    }

    // R1
    @Test
    @DisplayName("A booking is saved and can be found")
    @Story("Making a booking")
    @Severity(SeverityLevel.CRITICAL)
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
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS))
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
    @DisplayName("Booking is refused:")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
    void refusesAnInvalidReservation(InvalidCase invalidCase) {
        int tableId = addTable();

        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(Bodies.reservation(tableId)))
        .when()
            .post("/api/reservations")
        .then()
            .spec(invalid(invalidCase.wrongField()));

        // Nothing was saved.
        assertThat(
            bookingsOn(tableId),
            empty()
        );
    }

    // R3
    @Test
    @DisplayName("A table that does not exist cannot be booked")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("A booking that overlaps another one is refused")
    @Story("Making a booking")
    @Severity(SeverityLevel.CRITICAL)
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
    @DisplayName("A table can be booked from the moment the previous party leaves")
    @Story("Making a booking")
    @Severity(SeverityLevel.CRITICAL)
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
    @DisplayName("Only the bookings for the chosen date are listed")
    @Story("Finding bookings")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("Listing bookings for something that is not a date is refused")
    @Story("Finding bookings")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("One booking is shown with its details")
    @Story("Finding bookings")
    @Severity(SeverityLevel.NORMAL)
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
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")));
    }

    // R9: unknown booking
    @Test
    @DisplayName("A booking that does not exist is not found")
    @Story("Finding bookings")
    @Severity(SeverityLevel.NORMAL)
    void unknownReservationIsNotFound() {
        given()
        .when()
            .get("/api/reservations/999999")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // R9: the id is not a number
    @Test
    @DisplayName("A booking id that is not a number is refused")
    @Story("Finding bookings")
    @Severity(SeverityLevel.NORMAL)
    void reservationIdMustBeANumber() {
        given()
        .when()
            .get("/api/reservations/abc")
        .then()
            .spec(invalid("id"));
    }

    // R10
    @Test
    @DisplayName("A change to a booking is saved")
    @Story("Changing a booking")
    @Severity(SeverityLevel.CRITICAL)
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
    @DisplayName("Changing a booking is refused:")
    @Story("Changing a booking")
    @Severity(SeverityLevel.NORMAL)
    void refusesAnInvalidChangeToAReservation(InvalidCase invalidCase) {
        int tableId = addTable();
        Map<String, Object> booking = Bodies.reservation(tableId);
        int id = book(booking);

        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(booking))
        .when()
            .put("/api/reservations/{id}", id)
        .then()
            .spec(invalid(invalidCase.wrongField()));

        // The booking has not changed.
        given()
        .when()
            .get("/api/reservations/{id}", id)
        .then()
            .statusCode(200)
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")));
    }

    // R12
    @Test
    @DisplayName("A booking that does not exist cannot be changed")
    @Story("Changing a booking")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("A booking cannot be moved to a time that is already taken")
    @Story("Changing a booking")
    @Severity(SeverityLevel.CRITICAL)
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
    @DisplayName("Cancelling a booking frees the table for someone else")
    @Story("Cancelling a booking")
    @Severity(SeverityLevel.CRITICAL)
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
    @DisplayName("A booking that does not exist cannot be cancelled")
    @Story("Cancelling a booking")
    @Severity(SeverityLevel.NORMAL)
    void cannotCancelAnUnknownReservation() {
        given()
        .when()
            .delete("/api/reservations/999999")
        .then()
            .spec(notFound("Reservation 999999 not found"));
    }

    // R15: already cancelled
    @Test
    @DisplayName("A booking cannot be cancelled twice")
    @Story("Cancelling a booking")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("Cancelling with an id that is not a number is refused")
    @Story("Cancelling a booking")
    @Severity(SeverityLevel.NORMAL)
    void idToCancelMustBeANumber() {
        given()
        .when()
            .delete("/api/reservations/abc")
        .then()
            .spec(invalid("id"));
    }

    // R16
    @Test
    @DisplayName("A booking that runs past midnight still holds its table")
    @Story("Making a booking")
    @Severity(SeverityLevel.CRITICAL)
    void cannotBookATableStillTakenAfterMidnight() {
        int tableId = addTable();

        // The first party has the table from 23:00 to 01:00 the next day.
        Map<String, Object> late = Bodies.reservation(tableId);
        late.put("time", "23:00");
        int lateBooking = book(late);

        // Kofi asks for 00:30. The date is different, but the first party is still seated.
        Map<String, Object> kofi = Bodies.reservation(tableId);
        kofi.put("guestName", "Kofi Mensah");
        kofi.put("date", LocalDate.parse(Bodies.futureDate()).plusDays(1).toString());
        kofi.put("time", "00:30");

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
            equalTo(List.of(lateBooking))
        );
    }
}
