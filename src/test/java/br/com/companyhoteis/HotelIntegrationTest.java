package br.com.companyhoteis;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.json.JsonMapper;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HotelIntegrationTest {
    private static final String HOTEL = """
            {"id":7,"nome":"Sol","email":"sol@example.org","telefone":"123"}
            """;
    private static final String ADDRESS = """
            {"id":42,"idHotel":7,"logradouro":"Rua A","numero":12,"complemento":"B",
             "estado":"Bahia","uf":"BA","cep":"01234567"}
            """;
    private static final String FORM = "idHotel=7&logradouro=Rua+A&numero=12&complemento=B&estado=Bahia&uf=BA&cep=01234567";
    private static final Queue<Call> calls = new ConcurrentLinkedQueue<>();
    private static final Queue<Reply> replies = new ConcurrentLinkedQueue<>();
    private static final HttpServer api = startApi();
    private final HttpClient browser = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    private record Call(String route, String body) {}
    private record Reply(int status, String body) {}

    private static HttpServer startApi() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try (exchange) {
                    calls.add(new Call(exchange.getRequestMethod() + " " + exchange.getRequestURI(),
                            new String(exchange.getRequestBody().readAllBytes(), UTF_8)));
                    Reply reply = replies.poll();
                    if (reply == null) {
                        exchange.sendResponseHeaders(500, -1);
                        return;
                    }
                    byte[] bytes = reply.body().getBytes(UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
                    if (bytes.length > 0) {
                        exchange.getResponseBody().write(bytes);
                    }
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) {
        registry.add("services.hotel.host", () -> "http://127.0.0.1:" + api.getAddress().getPort());
    }

    @BeforeEach
    void reset() {
        calls.clear();
        replies.clear();
    }

    @AfterAll
    static void stop() {
        api.stop(0);
    }

    private HttpResponse<String> request(String path, String form, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (form != null) {
            builder.header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form));
        }
        var response = browser.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return response;
    }

    @Test
    void homeAndHotelRegistration() throws Exception {
        replies.add(new Reply(200, "{\"hoteis\":[]}"));
        assertThat(request("/", null, 200).body()).contains("/hotel/listar", "Nenhum hotel cadastrado");
        assertThat(calls.remove().route()).isEqualTo("GET /hotel/listar");
        assertThat(request("/hotel/cadastrar", null, 200).body()).contains("telefone");
        replies.add(new Reply(200, ""));
        assertThat(request("/hotel/cadastrar", "nome=Sol&email=sol%40example.org&telefone=123", 200).body())
                .contains("sucesso");
        assertPost("/hotel", HOTEL.replace("\"id\":7", "\"id\":null"));
    }

    @Test
    void rendersHomeAndFavoritesWithTheSameCatalog() throws Exception {
        for (String path : new String[]{"/", "/favoritos"}) {
            replies.add(new Reply(200, "{\"hoteis\":[" + HOTEL + "]}"));
            assertThat(request(path, null, 200).body())
                    .contains("/hotel/7/detalhes", "mailto:sol@example.org", "tel:123", "Favoritar Sol");
        }
    }

    @Test
    void homeKeepsNavigationWhenApiIsUnavailable() throws Exception {
        replies.add(new Reply(503, "private details"));
        assertThat(request("/", null, 200).body())
                .contains("Tentar novamente", "/hotel/cadastrar").doesNotContain("private details");
    }

    @Test
    void rendersListAndDetailsFromWrappedResponses() throws Exception {
        replies.add(new Reply(200, "{\"hoteis\":[" + HOTEL + "]}"));
        replies.add(new Reply(200, HOTEL));
        replies.add(new Reply(200, "{\"enderecos\":[" + ADDRESS + "]}"));
        assertThat(request("/hotel/listar", null, 200).body()).contains("Sol", "/hotel/7/detalhes");
        assertThat(request("/hotel/7/detalhes", null, 200).body()).contains("Rua A", "/hotel/7/get-endereco/42");
        assertThat(calls).extracting(Call::route).containsExactly(
                "GET /hotel/listar", "GET /hotel/7", "GET /hotel/7/enderecos");
    }

    @Test
    void registersAddressAndAcceptsEmptyCreatedResponse() throws Exception {
        assertThat(request("/hotel/cadastrar/7/endereco", null, 200).body()).contains("value=\"7\"");
        replies.add(new Reply(201, ""));
        assertThat(request("/hotel/cadastrar/endereco", FORM, 200).body()).contains("sucesso");
        assertPost("/hotel/endereco", ADDRESS.replace("\"id\":42", "\"id\":null"));
    }

    @Test
    void editRedirectsToActualHotel() throws Exception {
        replies.add(new Reply(200, ADDRESS));
        replies.add(new Reply(200, ADDRESS));
        replies.add(new Reply(201, ""));
        assertThat(request("/hotel/7/get-endereco/42", null, 200).body()).contains("value=\"7\"", "value=\"42\"");
        var response = request("/hotel/get-endereco", "id=42&" + FORM.replace("12&", "15&"), 302);
        assertThat(response.headers().firstValue("Location").orElseThrow()).endsWith("/hotel/7/detalhes");
        assertThat(calls.remove().route()).isEqualTo("GET /hotel/42/get-endereco");
        assertThat(calls.remove().route()).isEqualTo("GET /hotel/42/get-endereco");
        assertPost("/hotel/editar-endereco", ADDRESS.replace(":12,", ":15,"));
    }

    private void assertPost(String path, String expected) {
        Call call = calls.remove();
        assertThat(call.route()).isEqualTo("POST " + path);
        assertThat(json.readTree(call.body())).isEqualTo(json.readTree(expected));
        assertThat(calls).isEmpty();
    }

    @Test
    void invalidFormsKeepHotelIdAndNeverCallApi() throws Exception {
        assertThat(request("/hotel/cadastrar", "nome=+", 200).body()).contains("Favor preencher o nome");
        assertThat(request("/hotel/cadastrar/endereco", "idHotel=7", 200).body())
                .contains("value=\"7\"", "Favor preencher numero");
        assertThat(request("/hotel/get-endereco", "id=42&idHotel=7", 200).body())
                .contains("value=\"7\"", "Favor preencher logradouro");
        assertThat(calls).isEmpty();
    }

    @Test
    void handlesEmptyAndFailedReadsWithoutExposingUpstreamBody() throws Exception {
        replies.add(new Reply(200, "{\"hoteis\":[]}"));
        request("/hotel/listar", null, 200);
        replies.add(new Reply(200, ""));
        request("/hotel/listar", null, 502);
        replies.add(new Reply(404, "private details"));
        assertThat(request("/hotel/7/detalhes", null, 404).body()).doesNotContain("private details");
        replies.add(new Reply(500, "private details"));
        assertThat(request("/hotel/listar", null, 502).body()).doesNotContain("private details");
    }

    @Test
    void exposesHealthAndHttpMetrics() throws Exception {
        replies.add(new Reply(200, "{\"hoteis\":[]}"));
        request("/hotel/listar", null, 200);
        assertThat(request("/actuator/health/readiness", null, 200).body()).contains("UP");
        assertThat(request("/actuator/prometheus", null, 200).body())
                .contains("http_server_requests", "http_client_requests");
    }
}
