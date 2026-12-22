package com.selassies.table.api;

import org.junit.jupiter.api.Test;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static io.restassured.RestAssured.given;

// Tests for the /api/tables endpoints.
class TablesTest extends  ApiTest {

    @Test
    void listsTheTables() {
        given()
            // Nothing to prepare: this request has no body and no special headers.
        .when()
            // Send the request, like clicking Send in Postman.
            .get("api/tables")
        .then()
            // Check the answer. If the status is not 200, the test fails.
            .statusCode(200)
            .body("size()", greaterThanOrEqualTo(4))
            .body("[0].id", equalTo(1))
            .body("[0].label", equalTo("T1"))
            .body("[0].seats", equalTo(2))
            .body("[0].area", equalTo("Window"));
            
    }
    
    @Test
    void getOneTable(){
        
        given()
        .when()
            .get("api/tables/1")
        .then()
            .statusCode(200)
            .body("id", equalTo(1))
            .body("seats",equalTo(2))
            .body("label",equalTo("T1"))
            .body("area",equalTo("Window"));
    }
}