package dev.arina.pagecheck;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditHttpTest {
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> send(String type, HttpRequest.BodyPublisher body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/audit"))
            .header("Content-Type", type).POST(body).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String source) throws Exception {
        return send("text/plain;charset=UTF-8", HttpRequest.BodyPublishers.ofString(source));
    }

    @Test void returnsJsonWithoutEchoingTheInput() throws Exception {
        var response = post("<h1>PrivateText</h1><script>alert('PrivateText')</script>");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").contains("application/json"));
        assertTrue(response.body().contains("\"total\":10"));
        assertFalse(response.body().contains("PrivateText"));
    }

    @Test void rejectsBlankInput() throws Exception {
        assertEquals(400, post("").statusCode());
        assertEquals(400, post("   \n").statusCode());
    }

    @Test void limitIsInBytesAndIncludesChunkedTransfers() throws Exception {
        assertEquals(200, post("a".repeat(AuditController.MAX_BYTES)).statusCode());
        byte[] large = "я".repeat(AuditController.MAX_BYTES / 2 + 1).getBytes(StandardCharsets.UTF_8);
        var body = HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(large));
        assertEquals(413, send("text/html", body).statusCode());
    }

    @Test void invalidEncodingAndWrongMediaType() throws Exception {
        var invalid = HttpRequest.BodyPublishers.ofByteArray(new byte[]{(byte) 0xff});
        assertEquals(400, send("text/plain", invalid).statusCode());
        assertEquals(415, send("application/json", HttpRequest.BodyPublishers.ofString("{}")).statusCode());
    }
}
