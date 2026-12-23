package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;

import static com.selassies.table.api.support.Errors.invalid;
import static com.selassies.table.api.support.Steps.addTable;
import static com.selassies.table.api.support.Steps.book;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

// Tests for GET /api/availability. A1 and A2 are the scenario numbers in TESTPLAN.md.
class AvailabilityTest extends ApiTest {

    static List<InvalidCase> invalidSearches() {
        return InvalidCase.from("invalid-availability.json");
    }

    // A valid search, for the same date and time as the bookings in Bodies.
    private static Map<String, Object> search() {
        return Map.of(
            "date", Bodies.futureDate(),
            "time", "19:30"
        );
    }

    // A1
    @Test
    void aBookedTableIsNoLongerAvailable() {
        int tableId = addTable();

        // Before the booking, the table is listed with its details.
        given()
            .queryParams(search())
        .when()
            .get("/api/availability")
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("find { it.id == " + tableId + " }.label", equalTo("Test table"))
            .body("find { it.id == " + tableId + " }.seats", equalTo(Bodies.SEATS))
            .body("find { it.id == " + tableId + " }.area", equalTo("Garden"));

        book(Bodies.reservation(tableId));

        // After the booking, it is gone from the list.
        given()
            .queryParams(search())
        .when()
            .get("/api/availability")
        .then()
            .statusCode(200)
            .body("id", not(hasItem(tableId)));
    }

    // A2: runs once for each case in invalid-availability.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSearches")
    void refusesAnInvalidSearch(InvalidCase invalidCase) {
        given()
            .queryParams(invalidCase.applyTo(search()))
        .when()
            .get("/api/availability")
        .then()
            .spec(invalid(invalidCase.wrongField()));
    }
}
