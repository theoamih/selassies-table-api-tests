# Test plan: Selassie's Table API

## What this suite protects

The last untested release let two parties book the same table for the same
time, and the host had to turn one of them away at the door. Nothing checks
the API automatically, so nobody knew it was broken until the guests arrived.

This suite runs on every push. Above all, it must prove two guarantees:

1. **A table that is already taken is refused.** A second diner who asks for
   the same table at the same time gets 409, and no second booking is saved.
2. **A repeated request creates nothing new.** When the booking app retries
   with the same key, it gets the original booking back, and there is still
   only one booking.

It also checks the rest of what the API promises. For example, a booking in
the past is refused, and so is a key reused with different details.

## Endpoints in scope

All 13 endpoints of the API are in scope.

| Method | Path | What it does | Success | Errors to check |
| --- | --- | --- | --- | --- |
| GET | `/api/tables` | List the tables | 200 | none |
| GET | `/api/tables/{id}` | Get one table | 200 | 400, 404 |
| POST | `/api/tables` | Add a table | 201 | 400 |
| PUT | `/api/tables/{id}` | Change a table | 200 | 400, 404, 409 |
| DELETE | `/api/tables/{id}` | Remove a table | 204 | 400, 404, 409 |
| GET | `/api/reservations` | List reservations, optionally for one date | 200 | 400 |
| GET | `/api/reservations/{id}` | Get one reservation | 200 | 400, 404 |
| POST | `/api/reservations` | Make a reservation without a key | 201 | 400, 404, 409 |
| PUT | `/api/reservations/{id}` | Change a reservation | 200 | 400, 404, 409 |
| DELETE | `/api/reservations/{id}` | Cancel a reservation | 204 | 400, 404 |
| GET | `/api/reservations/{id}/history` | Show every change to a reservation | 200 | 400, 404 |
| POST | `/api/tables/{tableId}/reservations` | Reserve a table, safe to retry with an `Idempotency-Key` | 201 new, 200 retry | 400, 404, 409, 422 |
| GET | `/api/availability` | List the tables free at a date and time | 200 | 400 |


## Tools

| Tool | What it is used for |
| --- | --- |
| Postman | Exploring the API by hand and sanity-checking each endpoint before writing its test |
| REST Assured | Sending the requests and checking the responses in the automated suite |
| JUnit 6 (Jupiter) | Finding and running the tests |
| Maven | Building the project and running the suite with one command |
| Allure | Turning the results into a report the owner can read |
| Docker | Running the suite the same way on any computer |
| GitHub Actions | Running the suite on every push and publishing the results |

## How the tests run

1. Start the API from its own project: `mvn spring-boot:run`
2. Run the suite from this project: `mvn test`

The suite calls `http://localhost:8080`. To test an API running somewhere
else, give its address: `mvn test "-Dapi.url=http://other-address:8080"`

**The tests do not depend on each other.** They all share one running API, so
a test that books a table first adds a new table of its own. No two tests
compete for the same table, and they can run in any order.

**Bookings use a date in the future.** The API refuses dates in the past, so
each test works out its date from today instead of using a fixed one.


## Scenarios

### Tables

| # | Request | Situation | Expected |
| --- | --- | --- | --- |
| T1 | GET `/api/tables` | tables exist | 200, and the list includes table T1 with its details |
| T2 | GET `/api/tables/{id}` | the table exists | 200, with its id, label, seats and area |
| T3 | GET `/api/tables/{id}` | unknown table | 404, message names the table |
| T4 | GET `/api/tables/{id}` | the id is not a number | 400, `fields.id` |
| T5 | POST `/api/tables` | valid table | 201, `Location` points to the new table, and the body matches what was sent |
| T6 | POST `/api/tables` | invalid input: blank label, no seats, blank area | 400, each wrong field named in `fields` |
| T7 | PUT `/api/tables/{id}` | valid change | 200, and a GET shows the change |
| T8 | PUT `/api/tables/{id}` | invalid input | 400, the wrong field named in `fields` |
| T9 | PUT `/api/tables/{id}` | unknown table | 404 |
| T10 | PUT `/api/tables/{id}` | made too small for a booked party | 409, and the table is unchanged |
| T11 | DELETE `/api/tables/{id}` | a table with no bookings | 204, and a GET then gives 404 |
| T12 | DELETE `/api/tables/{id}` | unknown table, or the id is not a number | 404, or 400 |
| T13 | DELETE `/api/tables/{id}` | a table with a booking | 409, and the table still exists |


### Reservations

| # | Request | Situation | Expected |
| --- | --- | --- | --- |
| R1 | POST `/api/reservations` | valid booking | 201, `Location` points to it, and the body matches what was sent |
| R2 | POST `/api/reservations` | invalid input: missing date, party of 0, blank name, date in the past, party too big for the table | 400, the wrong field named in `fields` |
| R3 | POST `/api/reservations` | unknown table | 404 |
| R4 | POST `/api/reservations` | the table is taken at that time | 409, and only one booking is saved |
| R5 | POST `/api/reservations` | starts exactly when the earlier booking ends | 201 |
| R6 | GET `/api/reservations` | filtered by date | 200, only bookings for that date |
| R7 | GET `/api/reservations` | the date is not a date | 400, `fields.date` |
| R8 | GET `/api/reservations/{id}` | the booking exists | 200, with all its details |
| R9 | GET `/api/reservations/{id}` | unknown booking, or the id is not a number | 404, or 400 |
| R10 | PUT `/api/reservations/{id}` | valid change | 200, and a GET shows the change |
| R11 | PUT `/api/reservations/{id}` | invalid input | 400, the wrong field named in `fields` |
| R12 | PUT `/api/reservations/{id}` | unknown booking | 404 |
| R13 | PUT `/api/reservations/{id}` | moved onto a taken slot | 409, and the booking is unchanged |
| R14 | DELETE `/api/reservations/{id}` | the booking exists | 204, a GET then gives 404, and the slot can be booked again |
| R15 | DELETE `/api/reservations/{id}` | unknown booking, already cancelled, or the id is not a number | 404, 404, or 400 |
| R16 | POST `/api/reservations` | 00:30, when a 23:00 booking from the day before is still seated | 409, and only one booking is saved |


### Reservations with a key

| # | Request | Situation | Expected |
| --- | --- | --- | --- |
| K1 | POST `/api/tables/{tableId}/reservations` | new key | 201, `Location` points to the booking, status is CONFIRMED |
| K2 | same | **same key, same details** | 200, same id and `Location`, and only one booking is saved |
| K3 | same | same key, different details | 422, and the original booking is unchanged |
| K4 | same | **different key, table already taken** | 409, and only one booking is saved |
| K5 | same | key missing or blank | 400, `fields.Idempotency-Key` |
| K6 | same | invalid input | 400, the wrong field named in `fields` |
| K7 | same | unknown table | 404 |
| K8 | same | same key after the booking was cancelled | 200, status is CANCELLED, and nothing new is booked |
| K9 | same | same key and original details, after the booking was changed | 200, same id, with the details as they are now, and only one booking is saved |
| K10 | same | same key again after a 409, once the table is free | 201, because a refused booking does not use up its key |

### History and availability

| # | Request | Situation | Expected |
| --- | --- | --- | --- |
| H1 | GET `/api/reservations/{id}/history` | booked, changed, then cancelled | 200, the three events in order |
| H2 | same | unknown booking, or the id is not a number | 404, or 400 |
| A1 | GET `/api/availability` | a table is free, then booked | 200, listed before the booking and not after |
| A2 | same | date or time missing, not valid, or in the past | 400, the wrong field named in `fields` |

## The two tests that matter most

| Guarantee | Scenario | Test |
| --- | --- | --- |
| A retried request creates no duplicate | K2 | `KeyedReservationsTest.retryWithSameKeyCreatesNoDuplicate` |
| A table already taken is refused | K4 | `KeyedReservationsTest.takenTableIsRefused` |

Both tests check the status **and** then list the bookings, because an API
could give the right answer and still save a second booking.
