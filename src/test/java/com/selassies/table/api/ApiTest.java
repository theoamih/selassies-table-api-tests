package com.selassies.table.api;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeAll;

// What every test class needs before its first test: the address of the API, and the report.
abstract class ApiTest {

    @BeforeAll
    static void setApiAddress() {
        RestAssured.baseURI = System.getProperty("api.url", "http://localhost:8080");

        // Save every request and response, so the Allure report can show them.
        // "replace" and not "add": this runs once per test class, and must not save them twice.
        RestAssured.replaceFiltersWith(new AllureRestAssured());
    }
}
