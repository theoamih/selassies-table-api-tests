package com.selassies.table.api.support;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// One invalid request, read from a JSON file in src/test/resources/cases.
//
// name:       what is wrong, shown in the test results
// change:     what to change in a valid request to make it invalid (null means: leave the field out)
// wrongField: the field the API must name in its answer
public record InvalidCase(
    String name,
    Map<String, Object> change,
    String wrongField
) {

    // Reads every case in a file. The test then runs once for each of them.
    public static List<InvalidCase> from(String fileName) {
        String path = "/cases/" + fileName;

        try (InputStream file = InvalidCase.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IllegalArgumentException("There is no test data file " + path);
            }

            return List.of(
                new ObjectMapper().readValue(file, InvalidCase[].class)
            );
        } catch (IOException problem) {
            throw new IllegalStateException("Could not read " + path, problem);
        }
    }

    // Makes the invalid request: a copy of the valid one with this case's change applied.
    public Map<String, Object> applyTo(Map<String, Object> validRequest) {
        Map<String, Object> request = new HashMap<>(validRequest);

        change.forEach((field, value) -> {
            if (value == null) {
                request.remove(field);
            } else {
                request.put(field, value);
            }
        });

        return request;
    }

    // JUnit shows this as the name of each run.
    @Override
    public String toString() {
        return name;
    }
}
