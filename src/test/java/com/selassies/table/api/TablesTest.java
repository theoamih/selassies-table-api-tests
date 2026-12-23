package com.selassies.table.api;

import org.junit.jupiter.api.Test;

import io.restassured.http.ContentType;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.notNullValue;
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
    
    // T3: asking for a table that does not exist.
    
    @Test
    void unknownTableIsNotFound(){
        
        given()
            .when()
            .get("/api/tables/999999")
        .then()
            .statusCode(404)
            .contentType(ContentType.JSON)
            
            // The time changes on every run, so only check that there is one.
            .body("timestamp",notNullValue())
            .body("status",equalTo(404))
            .body("error",equalTo("Not Found"))
            .body("message",equalTo("Table 999999 not found"))
            
            // No single field was wrong, so this must be empty.
            .body("fields.size()", equalTo(0));
    }
    
    }