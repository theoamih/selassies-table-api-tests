package com.selassies.table.api.support;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.ResponseSpecification;
import org.hamcrest.Matcher;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

// What each error response must look like. Every error has the same five fields in the contract:
// timestamp, status, error, message and fields.
public final class Errors {

    private Errors() {
    }

    // 400: the request is wrong, and "fields" names the one field that is wrong and says why.
    public static ResponseSpecification invalid(String wrongField) {
        return error(
            400,
            "Bad Request",
            "Invalid request",
            allOf(
                aMapWithSize(1),
                hasEntry(equalTo(wrongField), not(blankOrNullString()))
            )
        );
    }

    // 404: the thing asked for does not exist.
    public static ResponseSpecification notFound(String message) {
        return error(
            404,
            "Not Found",
            message,
            aMapWithSize(0)
        );
    }

    // 409: the request is fine, but it clashes with a booking.
    public static ResponseSpecification conflict(String message) {
        return error(
            409,
            "Conflict",
            message,
            aMapWithSize(0)
        );
    }

    // 422: the key was already used for a different booking.
    public static ResponseSpecification keyReused() {
        return error(
            422,
            "Unprocessable Content",
            "Idempotency key already used with different booking details",
            aMapWithSize(0)
        );
    }

    private static ResponseSpecification error(
        int status,
        String error,
        String message,
        Matcher<?> fields
    ) {
        return new ResponseSpecBuilder()
            .expectStatusCode(status)
            .expectContentType(ContentType.JSON)
            // The time changes on every run, so only check that there is one.
            .expectBody("timestamp", notNullValue())
            .expectBody("status", equalTo(status))
            .expectBody("error", equalTo(error))
            .expectBody("message", equalTo(message))
            .expectBody("fields", fields)
            .build();
    }
}
