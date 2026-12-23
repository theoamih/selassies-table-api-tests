package com.selassies.table.api;

import com.selassies.table.api.support.Bodies;
import com.selassies.table.api.support.InvalidCase;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;

import static com.selassies.table.api.support.Errors.conflict;
import static com.selassies.table.api.support.Errors.invalid;
import static com.selassies.table.api.support.Errors.notFound;
import static com.selassies.table.api.support.Steps.addTable;
import static com.selassies.table.api.support.Steps.book;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;

// Tests for the /api/tables endpoints. T1 to T13 are the scenario numbers in TESTPLAN.md.
class TablesTest extends ApiTest {

    // The invalid tables that adding (T6) and changing (T8) must both refuse.
    static List<InvalidCase> invalidTables() {
        return InvalidCase.from("invalid-tables.json");
    }

    // T1
    @Test
    void listsTheTables() {
        given()
            // Nothing to prepare: this request has no body and no special headers.
        .when()
            // Send the request, like clicking Send in Postman.
            .get("/api/tables")
        .then()
            // Check the answer. If the status is not 200, the test fails.
            .statusCode(200)
            .contentType(ContentType.JSON)
            // Other tests add tables, so there are four or more.
            .body("size()", greaterThanOrEqualTo(4))
            .body("[0].id", equalTo(1))
            .body("[0].label", equalTo("T1"))
            .body("[0].seats", equalTo(2))
            .body("[0].area", equalTo("Window"));
    }

    // T2
    @Test
    void getOneTable() {
        given()
        .when()
            .get("/api/tables/1")
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("id", equalTo(1))
            .body("label", equalTo("T1"))
            .body("seats", equalTo(2))
            .body("area", equalTo("Window"));
    }

    // T3
    @Test
    void unknownTableIsNotFound() {
        given()
        .when()
            .get("/api/tables/999999")
        .then()
            .spec(notFound("Table 999999 not found"));
    }

    // T4
    @Test
    void tableIdMustBeANumber() {
        given()
        .when()
            .get("/api/tables/abc")
        .then()
            .spec(invalid("id"));
    }

    // T5
    @Test
    void addsATable() {
        Map<String, Object> table = Bodies.table();

        String location = given()
            .contentType(ContentType.JSON)
            .body(table)
        .when()
            .post("/api/tables")
        .then()
            .statusCode(201)
            .contentType(ContentType.JSON)
            .body("label", equalTo(table.get("label")))
            .body("seats", equalTo(table.get("seats")))
            .body("area", equalTo(table.get("area")))
            .extract()
            .header("Location");

        // Location must be a real address: following it gives the table we just added.
        int id = given()
        .when()
            .get(location)
        .then()
            .statusCode(200)
            .body("label", equalTo(table.get("label")))
            .body("seats", equalTo(table.get("seats")))
            .body("area", equalTo(table.get("area")))
            .extract()
            .path("id");

        assertThat(
            location,
            endsWith("/api/tables/" + id)
        );
    }

    // T6: runs once for each case in invalid-tables.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTables")
    void refusesToAddAnInvalidTable(InvalidCase invalidCase) {
        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(Bodies.table()))
        .when()
            .post("/api/tables")
        .then()
            .spec(invalid(invalidCase.wrongField()));
    }

    // T7
    @Test
    void changesATable() {
        int tableId = addTable();

        Map<String, Object> changed = Bodies.table();
        changed.put("label", "By the bar");
        changed.put("seats", 6);

        given()
            .contentType(ContentType.JSON)
            .body(changed)
        .when()
            .put("/api/tables/{id}", tableId)
        .then()
            .statusCode(200)
            .contentType(ContentType.JSON)
            .body("id", equalTo(tableId))
            .body("label", equalTo("By the bar"))
            .body("seats", equalTo(6))
            .body("area", equalTo(changed.get("area")));

        // Ask again, to be sure the change was saved and not only sent back.
        given()
        .when()
            .get("/api/tables/{id}", tableId)
        .then()
            .statusCode(200)
            .body("label", equalTo("By the bar"))
            .body("seats", equalTo(6));
    }

    // T8: runs once for each case in invalid-tables.json.
    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidTables")
    void refusesAnInvalidChangeToATable(InvalidCase invalidCase) {
        int tableId = addTable();

        given()
            .contentType(ContentType.JSON)
            .body(invalidCase.applyTo(Bodies.table()))
        .when()
            .put("/api/tables/{id}", tableId)
        .then()
            .spec(invalid(invalidCase.wrongField()));
    }

    // T9
    @Test
    void cannotChangeAnUnknownTable() {
        given()
            .contentType(ContentType.JSON)
            .body(Bodies.table())
        .when()
            .put("/api/tables/999999")
        .then()
            .spec(notFound("Table 999999 not found"));
    }

    // T10
    @Test
    void cannotMakeATableTooSmallForItsBooking() {
        int tableId = addTable();
        // A party of 3 is booked on this table.
        book(Bodies.reservation(tableId));

        Map<String, Object> tooSmall = Bodies.table();
        tooSmall.put("seats", 2);

        given()
            .contentType(ContentType.JSON)
            .body(tooSmall)
        .when()
            .put("/api/tables/{id}", tableId)
        .then()
            .spec(conflict("Table " + tableId + " is too small for an upcoming confirmed reservation"));

        // The table still has all its seats.
        given()
        .when()
            .get("/api/tables/{id}", tableId)
        .then()
            .statusCode(200)
            .body("seats", equalTo(Bodies.SEATS));
    }

    // T11
    @Test
    void removesATable() {
        int tableId = addTable();

        given()
        .when()
            .delete("/api/tables/{id}", tableId)
        .then()
            .statusCode(204);

        // It is really gone.
        given()
        .when()
            .get("/api/tables/{id}", tableId)
        .then()
            .spec(notFound("Table " + tableId + " not found"));
    }

    // T12
    @Test
    void cannotRemoveAnUnknownTable() {
        given()
        .when()
            .delete("/api/tables/999999")
        .then()
            .spec(notFound("Table 999999 not found"));
    }

    // T13
    @Test
    void cannotRemoveATableWithABooking() {
        int tableId = addTable();
        book(Bodies.reservation(tableId));

        given()
        .when()
            .delete("/api/tables/{id}", tableId)
        .then()
            .spec(conflict("Table " + tableId + " has upcoming confirmed reservations"));

        // The table is still there.
        given()
        .when()
            .get("/api/tables/{id}", tableId)
        .then()
            .statusCode(200);
    }
}
