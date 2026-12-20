# CompanyHoteis

CompanyHoteis is a server-rendered, Portuguese-language hotel management application.
Users can register hotels, browse the hotel list, open a hotel's details, and add or edit its addresses.
[ServiceHoteis](https://github.com/Emerson93cardoso/ServiceHoteis/tree/d4d62da8db0298060f1fb1d1a66f022549fd90a8) owns the data.

## Using the directory

The home page and `/hotel/listar` share a searchable directory. Search by
name, email or telephone with or without accents and phone formatting. Sort
by name or registration order and switch between cards and a compact list.
Use the heart button to save a hotel to `/favoritos`. Favorites store only
hotel IDs in browser local storage for the current origin. They do not sync
between browsers, hosts or ports. Changing the underlying database can
associate saved IDs with different hotels.

Open a hotel to call, email or manage its addresses. The copy button uses
the browser clipboard when available. Search, sorting, layout switching,
favorites and copying require JavaScript. The forms use server-side MVC.
DM Sans and Fraunces are served locally with their licenses in
`src/main/resources/static/fonts`. The coastal illustration is original
AI-generated artwork.

## Start the entire stack

From this repository, with Docker Compose v2.20+ and BuildKit, run the following command.

```sh
docker compose up --build --wait
```

Open [CompanyHoteis](http://127.0.0.1:8080/) and register a hotel. The first build
needs network access for the pinned ServiceHoteis Git revision, images and Gradle
dependencies. No separate API checkout, JDK, database or .env file is required.
Compose waits for MySQL, the API and then the UI to become healthy.

| Component | Host access | Container connection |
| --- | --- | --- |
| CompanyHoteis | [UI](http://127.0.0.1:8080/) | company-hoteis:8080 |
| ServiceHoteis | [Readiness](http://127.0.0.1:9090/actuator/health/readiness) | service-hoteis:9090 |
| MySQL 8.4 | Private network only | mysql:3306 |

If port 8080 is occupied, use `APP_PORT=18080 docker compose up --build --wait`
and open [port 18080](http://127.0.0.1:18080/). API_PORT independently changes the
published API port. Neither override changes container-to-container traffic.

To use local API changes, point SERVICE_HOTEIS_CONTEXT to the directory with the
ServiceHoteis Dockerfile. For sibling checkouts, run this from CompanyHoteis.

```sh
SERVICE_HOTEIS_CONTEXT=../ServiceHoteis docker compose up --build --wait
```

Use the same overrides on subsequent starts. Check status with `docker compose ps`
and stop with `docker compose down`. The mysql-data and db-config volumes retain
the database and its generated application password. Keep them together. Only
MySQL and the API mount db-config. The API reads it through Spring config trees.
This local stack is independent of the standalone ServiceHoteis database.

### End-to-end check

On a disposable running stack, run `python3 scripts/e2e.py` from this directory
with Python 3.9+. It discovers the published ports, checks both readiness and
metrics endpoints, creates two hotels via the web forms, adds and edits an
address and verifies the redirect, hotel isolation, API payload and stored MySQL
row. The test leaves its records in the database and can run repeatedly.

### Web UI only

For an existing API, run `docker compose -f compose.web.yaml up --build --wait`.
The default API URL is http://host.docker.internal:9090. Override it with
SERVICE_HOTEIS_URL if needed. Use `docker compose -f compose.web.yaml down`
to stop this mode before switching to the integrated stack.

## Run locally

Install a JDK 21 and set JAVA_HOME to its installation directory. The checked-in Gradle 9.9.4
wrapper downloads and verifies Gradle on first use. On Windows use `gradlew.bat`.

```sh
./gradlew clean build
SERVICE_HOTEIS_URL=http://localhost:9090 ./gradlew bootRun
```

Open [the home page](http://localhost:8080/). Start ServiceHoteis with its own database
before using any data-backed page. Set SERVICE_HOTEIS_URL to the service base URL
without the /hotel suffix. The default is http://localhost:9090. Spring's
SERVICES_HOTEL_HOST also overrides the host. The executable artifact is
`build/libs/company-hoteis.jar`.

## Architecture

```mermaid
flowchart LR
    Browser -->|GET and form POST| MVC[HotelController]
    MVC -->|model| Views[Thymeleaf]
    Views -->|HTML| Browser
    MVC -->|hotel and address reads and creation| Client[ServiceHoteisClient]
    MVC -->|edit| Ownership[EnderecoService]
    Ownership -->|verify owner and update| Client
    Client -->|RestClient JSON| API[ServiceHoteis]
    API --> DB[(MySQL 8.4)]
    Monitor[Prometheus] -->|scrape| Actuator[Actuator and Micrometer]
```

Spring Boot 4.2.1 configures MVC, validation and the instrumented RestClient builder.
The client uses a 3-second connect timeout and an 8-second read timeout.
The web app keeps no local database. The edit flow checks the address against the
hotel on both display and submission. This consistency check does not authenticate users.

```mermaid
sequenceDiagram
    participant B as Browser
    participant C as CompanyHoteis
    participant S as ServiceHoteis
    B->>C: POST /hotel/get-endereco (id, idHotel, fields)
    C->>C: Validate form
    alt Invalid fields
        C-->>B: Form with validation errors
    else Valid fields
        C->>S: GET /hotel/{addressId}/get-endereco
        S-->>C: Address with id and idHotel
        alt Both IDs match
            C->>S: POST /hotel/editar-endereco
            S-->>C: 201 Created
            C-->>B: 302 /hotel/{hotelId}/detalhes
        else Mismatch
            C-->>B: 404 without update
        end
    end
```

## ServiceHoteis contract

| Method | Upstream path | Response |
| --- | --- | --- |
| GET | /hotel/listar | Object with a hoteis array |
| GET | /hotel/{hotelId} | Hotel |
| GET | /hotel/{hotelId}/enderecos | Object with an enderecos array |
| GET | /hotel/{addressId}/get-endereco | Address |
| POST | /hotel | 200, empty body |
| POST | /hotel/endereco | 201, empty body |
| POST | /hotel/editar-endereco | 201, empty body |

Hotel JSON fields are id, nome, email and telefone. Address fields are id, idHotel,
logradouro, numero, complemento, estado, uf and cep. IDs and numero are numeric.
The client sends a null id on creation and preserves leading zeroes in cep.
Upstream 400 and 404 responses retain their status. Connection failures return 503.
Empty required responses and other upstream failures return 502.

## Tests and operations

`./gradlew test` runs JUnit tests for ownership checks and full HTTP tests with
embedded Tomcat and an isolated ServiceHoteis stub. No external database, Docker
or running API is needed for these tests. Open `build/reports/tests/test/index.html`
for results. GitHub Actions runs a clean build and the full Compose end-to-end check on pull
requests and pushes to master or main.

```sh
curl -fsS http://localhost:8080/actuator/health/liveness
curl -fsS http://localhost:8080/actuator/health/readiness
curl -fsS http://localhost:8080/actuator/prometheus
```

The probes report application state independently of ServiceHoteis availability.
Monitor http_client_requests_seconds_count and http_server_requests_seconds_count
for upstream and incoming request outcomes. Service failures log the exception type
and mapped status without the upstream body. Restrict access to the management
paths at the network or reverse proxy boundary before public deployment.
