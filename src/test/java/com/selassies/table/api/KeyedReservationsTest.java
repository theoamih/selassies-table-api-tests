package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.qameta.allure.Description;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.DisplayName;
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
// K1 to K10 are the scenario numbers in TESTPLAN.md.
@Feature("Booking safely")
class KeyedReservationsTest extends ApiTest {

    static List<InvalidCase> invalidKeyedReservations() {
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
    @DisplayName("A booking with a new key is saved and can be found")
    @Story("Making a booking")
    @Severity(SeverityLevel.CRITICAL)
    void booksWithANewKey() {
        int tableId = addTable();
        Map<String, Object> booking = Bodies.keyedReservation();

        Response created = bookWithKey(newKey(), tableId, booking)
            .statusCode(201)
            .contentType(ContentType.JSON)
            .body("tableId", equalTo(tableId))
            .body("date", equalTo(booking.get("date")))
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS))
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
    @DisplayName("Retrying a booking does not create a second one")
    @Story("Retrying a request")
    @Severity(SeverityLevel.BLOCKER)
    @Description("""
        Sometimes a booking works, but the answer never reaches the diner's app, so the app sends it again.
        If the API made a second booking, one party would have two.
        This test sends the same booking twice and checks that only one exists.
        """)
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
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS))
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
    @DisplayName("A key that was already used cannot make a different booking")
    @Story("Retrying a request")
    @Severity(SeverityLevel.CRITICAL)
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
            .body("time", equalTo(Bodies.TIME_IN_ANSWERS));
    }

    // K4: THE TAKEN-TABLE GUARANTEE. Two parties must never get the same table at the same time.
    @Test
    @DisplayName("A table that is already taken is refused")
    @Story("Tables already taken")
    @Severity(SeverityLevel.BLOCKER)
    @Description("""
        The last untested release let two parties book the same table for the same time.
        The host had to turn one of them away at the door.
        This test books a table for Yaa, then asks for the same table and time for Kofi.
        Kofi must be refused, and Yaa must still have her table.
        """)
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
        kofi.put("phone", Bodies.KOFIS_PHONE);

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
    @DisplayName("A booking without a key is refused")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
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
    @DisplayName("A booking with an empty key is refused")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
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
    @MethodSource("invalidKeyedReservations")
    @DisplayName("Booking with a key is refused:")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
    void refusesAnInvalidReservation(InvalidCase invalidCase) {
        int tableId = addTable();

        bookWithKey(newKey(), tableId, invalidCase.applyTo(Bodies.keyedReservation()))
            .spec(invalid(invalidCase.wrongField()));

        // Nothing was saved.
        assertThat(
            bookingsOn(tableId),
            empty()
        );
    }

    // K7
    @Test
    @DisplayName("A table that does not exist cannot be booked with a key")
    @Story("Making a booking")
    @Severity(SeverityLevel.NORMAL)
    void cannotBookAnUnknownTable() {
        bookWithKey(newKey(), 999999, Bodies.keyedReservation())
            .spec(notFound("Table 999999 not found"));
    }

    // K8
    @Test
    @DisplayName("Retrying a cancelled booking does not book the table again")
    @Story("Retrying a request")
    @Severity(SeverityLevel.CRITICAL)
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

    // K9: the key remembers the original request, not the booking as it is now.
    @Test
    @DisplayName("Retrying a booking that was changed gives the changed booking back")
    @Story("Retrying a request")
    @Severity(SeverityLevel.CRITICAL)
    void retryAfterAChangeReturnsTheChangedBooking() {
        // Given Yaa has booked, and then changed the name on the booking
        int tableId = addTable();
        String key = newKey();
        Map<String, Object> original = Bodies.keyedReservation();

        int id = bookWithKey(key, tableId, original)
            .statusCode(201)
            .extract()
            .path("id");

        Map<String, Object> renamed = Bodies.reservation(tableId);
        renamed.put("guestName", "Yaa Mensah");

        given()
            .contentType(ContentType.JSON)
            .body(renamed)
        .when()
            .put("/api/reservations/{id}", id)
        .then()
            .statusCode(200);

        // When the app sends the original request again, with the old name
        // Then it is still a retry, so she gets her booking back with the new name
        bookWithKey(key, tableId, original)
            .statusCode(200)
            .body("id", equalTo(id))
            .body("guestName", equalTo("Yaa Mensah"))
            .body("status", equalTo("CONFIRMED"));

        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(id))
        );
    }

    // K10: a key is only used up by a booking that worked.
    @Test
    @DisplayName("A refused booking can be tried again with the same key")
    @Story("Retrying a request")
    @Severity(SeverityLevel.CRITICAL)
    void refusedBookingCanUseItsKeyAgain() {
        // Given Yaa has the table, so Kofi is refused
        int tableId = addTable();

        int yaasBooking = bookWithKey(newKey(), tableId, Bodies.keyedReservation())
            .statusCode(201)
            .extract()
            .path("id");

        String kofisKey = newKey();
        Map<String, Object> kofi = Bodies.keyedReservation();
        kofi.put("guestName", "Kofi Mensah");
        kofi.put("phone", Bodies.KOFIS_PHONE);

        bookWithKey(kofisKey, tableId, kofi)
            .spec(conflict("Table " + tableId + " is already reserved during the requested seating"));

        // When Yaa cancels, and Kofi sends the same request with the same key
        cancel(yaasBooking);

        // Then he gets the table
        int kofisBooking = bookWithKey(kofisKey, tableId, kofi)
            .statusCode(201)
            .body("guestName", equalTo("Kofi Mensah"))
            .extract()
            .path("id");

        assertThat(
            bookingsOn(tableId),
            equalTo(List.of(kofisBooking))
        );
    }
}
