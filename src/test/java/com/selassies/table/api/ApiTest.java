package com.selassies.table.api;

import org.junit.jupiter.api.BeforeAll;

import io.restassured.RestAssured;

abstract class ApiTest{
    
    @BeforeAll
    static void setApiAddress(){
        
        RestAssured.baseURI = System.getProperty("api.url", "http://localhost:8080");
    }
}