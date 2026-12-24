# Selassie's Table: API tests

## What I noticed

The last release let two parties book the same table for the same time. Nothing was checking the API automatically, so nobody knew until the guests arrived.

## My solution

I wrote a REST Assured test suite that runs on every push and every night. If a booking rule breaks, the run goes red and the report shows which rule it was.

- Newest report: https://theoamih.github.io/selassies-table-api-tests/
- Test plan: [TESTPLAN.md](TESTPLAN.md)
- The API being tested: https://github.com/theoamih/intro-to-spring-boot

## How to run it

You need JDK 21 and Maven.

1. Start the API from its own project: `mvn spring-boot:run`
2. Run the tests from this project: `mvn clean test`
3. Build the report: `mvn allure:report`
4. Open `target/site/allure-maven-plugin/index.html`

The tests expect the API at `http://localhost:8080`. If it runs somewhere else, I give its address:

```bash
mvn clean test "-Dapi.url=http://other-address:8080"
```

The tests can also run in Docker, without Java or Maven. The API must already be running. These are the commands GitHub Actions uses, on Linux:

```bash
docker build --tag api-tests .
docker run --rm --network host api-tests test -Dapi.url=http://localhost:8080
```

The workflow needs no passwords or keys. The only setup on GitHub is under Settings, then Pages, where the source must be GitHub Actions.

Only run the tests against a test copy of the API, never the one the restaurant uses, because they add, change and cancel real bookings and tables.

| Path | What it is |
|---|---|
| `src/test/java` | The tests, one class for each part of the API. |
| `src/test/resources/cases` | The invalid requests, kept as JSON. |
| `postman` | Requests for trying the API by hand. I ran them all against the real API. |
| `sample-report` | An example of the Allure report. |
| `Dockerfile` | Runs the tests the same way on any computer. |
| `.github/workflows` | Runs the tests on every push and publishes the report. |

## Why I tested it this way

I gave the most attention to two guarantees: a retry must not create a second booking, and a table that is already taken must be refused. For both, I check the status and then count the bookings, because the API could return the right status and still save a duplicate.

I check the errors as carefully as the successes. If Kofi asks for a table that Yaa already has, he should get 409 and a message that tells him why, not just any error.

Each booking test adds its own table, so no two tests compete for the same one and they can run in any order. I work out the booking date from today, because the API rejects dates in the past.

I keep the invalid requests in JSON files because they all go to the same endpoint and only the body changes. To test another wrong value, I add it to the file instead of writing a new test.

## How the waitlist fits in

I check only the fields each test needs, so adding a new field for the waitlist would not break the tests. If the waitlist changes a rule, such as who gets a table after a cancellation, I would expect a test to fail so that someone looks at that change.

## Test note

There are 86 tests covering all 13 endpoints, and they all pass. `mvn clean test` prints the total at the end, and the newest report shows it too. I also broke the retry test on purpose on a separate branch, to confirm that the pipeline goes red when a test fails.

The API is in a different repository, so changing it does not start the tests straight away. That is why I also run them every night. After an important change to the API, I can start them by hand from the Actions tab.

I do not test:

- Two requests arriving at the same moment. My tests send one request after the other.
- What happens after a restart. The API keeps its data in memory, so it is lost.
- Speed, or many diners booking at once.

## My improvement

I publish the newest report on GitHub Pages after every push to main. Selassie can open one link to see whether bookings are safe, without a GitHub account or a download.
