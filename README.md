# CompanyHoteis

CompanyHoteis is a server-rendered, Portuguese-language hotel management application.
Users can register hotels, browse the hotel list, open a hotel's details, and add or edit its addresses.
[ServiceHoteis](https://github.com/Emerson93cardoso/ServiceHoteis/tree/a9ebfcf) owns the data.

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

## Run with Docker Compose

Docker Compose builds the application from source using a Java 21 JDK stage.
The runtime uses a non-root Java 21 JRE. Only the web application runs in this stack.

```sh
docker compose up --build -d
docker compose logs -f company-hoteis
# Press Ctrl+C to stop following the logs
docker compose down
```

The default host binding is 127.0.0.1:8080. Change it with APP_PORT.
Compose reaches ServiceHoteis on http://host.docker.internal:9090 by default.
Ensure the service listens on an interface reachable from Docker. For a remote
deployment, supply SERVICE_HOTEIS_URL with a URL reachable from inside the container.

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
    API --> DB[(Service database)]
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
for results. GitHub Actions runs a clean build and a Compose smoke test on pull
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
