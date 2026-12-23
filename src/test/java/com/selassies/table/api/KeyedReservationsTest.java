package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;

import static com.selassies.table.api.support.Errors.conflict;
import static com.selassies.table.api.support.Errors.invalid;
import static com.selassies.table.api.support.Errors.keyReused;
import static com.selassies.table.api.support.Errors.notFound;
import static com.selassies.table.api.support.Steps.addTable;
import static com.selassies.table.api.support.Steps.bookingsOn;
import static com.selassies.table.api.support.Steps.cancel;
import static com.selassies.table.api.support.Steps.newKey;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;

// Tests for booking with an Idempotency-Key: POST /api/tables/{tableId}/reservations.
// K1 to K8 are the scenario numbers in TESTPLAN.md.
class KeyedReservationsTest extends ApiTest {

    static List<InvalidCase> invalidReservations() {
        return InvalidCase.from("invalid-keyed-reservations.json");
    }

    // Sends one booking request with a key. Every test here is about how the API answers it.
    private static ValidatableResponse bookWithKey(
        String key,
        int tableId,
        Map<String, Object> body
    ) {
        return given()
            .header("Idempotency-Key", key)
            .contentType(ContentType.JSON)
            .body(body)
        .when()
            .post("/api/tables/{tableId}/reservations", tableId)
        .then();
    }

    // K1
    @Test
    void booksWithANewKey() {
        int tableId = addTable();
        Map<String, Object> booking = Bodies.keyedReservation();

        Response created = bookWithKey(newKey(), tableId, booking)
            .statusCode(201)
            .contentType(ContentType.JSON)
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            .body("time", equalTo("19:30:00"))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")))
            .body("status", equalTo("CONFIRMED"))
            .extract()
            .response();

        int id = created.path("id");
        String location = created.header("Location");

        // A booking lives under /api/reservations, not under its table.
        assertThat(
            location,
            endsWith("/api/reservations/" + id)
        );

        // Location must be a real address: following it gives the booking we just made.
        given()
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("id", equalTo(id));
    }

    // K2: THE RETRY GUARANTEE. The same request sent twice must never make a second booking.
    @Test
    void retryWithSameKeyCreatesNoDuplicate() {
        // Given a diner whose booking worked, but whose app never received the answer
        int tableId = addTable();
        String key = newKey();
        Map<String, Object> booking = Bodies.keyedReservation();

        Response first = bookWithKey(key, tableId, booking)
            .statusCode(201)
            .extract()
            .response();

        int firstId = first.path("id");

        // When the app sends exactly the same request again
        // Then it gets the original booking back, and 200 says that nothing new was made
        bookWithKey(key, tableId, booking)
            .statusCode(200)
            .contentType(ContentType.JSON)
            .header("Location", equalTo(first.header("Location")))
            .body("id", equalTo(firstId))
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            .body("time", equalTo("19:30:00"))
            .body("partySize", equalTo(booking.get("partySize")))
            .body("guestName", equalTo(booking.get("guestName")))
            .body("phone", equalTo(booking.get("phone")))
            .body("status", equalTo("CONFIRMED"));

        // And the restaurant really has only one booking for this table
        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(firstId))
        );
    }

    // K3
    @Test
    void sameKeyCannotBeUsedForADifferentBooking() {
        int tableId = addTable();
        String key = newKey();

        int originalId = bookWithKey(key, tableId, Bodies.keyedReservation())
            .statusCode(201)
            .extract()
            .path("id");

        // 21:30 is free, so only the reused key can be the reason for refusing.
        Map<String, Object> different = Bodies.keyedReservation();
        different.put("time", "21:30");

        bookWithKey(key, tableId, different)
            .spec(keyReused());

        // Nothing was added, and the original booking has not changed.
        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(originalId))
        );

        given()
        .when()
            .get("/api/reservations/{id}", originalId)
        .then()
            .statusCode(200)
            .body("time", equalTo("19:30:00"));
    }

    // K4: THE TAKEN-TABLE GUARANTEE. Two parties must never get the same table at the same time.
    @Test
    void takenTableIsRefused() {
        // Given Yaa has the table
        int tableId = addTable();

        int yaasBooking = bookWithKey(newKey(), tableId, Bodies.keyedReservation())
            .statusCode(201)
            .extract()
            .path("id");

        // When Kofi asks for the same table at the same time, with a key of his own
        Map<String, Object> kofi = Bodies.keyedReservation();
        kofi.put("guestName", "Kofi Mensah");
        kofi.put("phone", "0201234567");

        // Then he is refused
        bookWithKey(newKey(), tableId, kofi)
            .spec(conflict("Table " + tableId + " is already reserved during the requested seating"));

        // And the restaurant still has only Yaa's booking for this table
        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(yaasBooking))
        );
    }

    // K5: no key at all
    @Test
    void keyIsRequired() {
        int tableId = addTable();

        given()
            .contentType(ContentType.JSON)
            .body(Bodies.keyedReservation())
        .when()
            .post("/api/tables/{tableId}/reservations", tableId)
        .then()
            .spec(invalid("Idempotency-Key"));

        assertThat(
            bookingsOn(tableId),
            empty()
        );
    }

    // K5: an empty key
    @Test
    void keyCannotBeBlank() {
        int tableId = addTable();

        bookWithKey(" ", tableId, Bodies.keyedReservation())
            .spec(invalid("Idempotency-Key"));

        assertThat(
            bookingsOn(tableId),
            empty()
        );
    }

    // K6: runs once for each case in invalid-keyed-reservations.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidReservations")
    void refusesAnInvalidReservation(InvalidCase invalidCase) {
        int tableId = addTable();

        bookWithKey(newKey(), tableId, invalidCase.applyTo(Bodies.keyedReservation()))
            .spec(invalid(invalidCase.wrongField()));
    }

    // K7
    @Test
    void cannotBookAnUnknownTable() {
        bookWithKey(newKey(), 999999, Bodies.keyedReservation())
            .spec(notFound("Table 999999 not found"));
    }

    // K8
    @Test
    void retryAfterCancellingBooksNothingNew() {
        int tableId = addTable();
        String key = newKey();

        int id = bookWithKey(key, tableId, Bodies.keyedReservation())
            .statusCode(201)
            .extract()
            .path("id");

        cancel(id);

        // The late retry learns that the booking was made, and then cancelled.
        bookWithKey(key, tableId, Bodies.keyedReservation())
            .statusCode(200)
            .body("id", equalTo(id))
            .body("status", equalTo("CANCELLED"));

        assertThat(
            bookingsOn(tableId),
            empty()
        );
    }
}
