package dev.arina.pagecheck;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuditController {
    static final int MAX_BYTES = 128 * 1024;
    private final HtmlAudit audit;

    AuditController(HtmlAudit audit) {
        this.audit = audit;
    }

    record Problem(String error) {}

    @PostMapping(value = "/api/audit", consumes = {"text/plain", "text/html"}, produces = "application/json")
    ResponseEntity<?> inspect(HttpServletRequest request) throws IOException {
        // Bound the read itself, including chunked requests without Content-Length.
        byte[] bytes = request.getInputStream().readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) {
            return ResponseEntity.status(413).body(new Problem("Размер HTML превышает 128 КиБ."));
        }
        try {
            String html = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (html.isBlank()) {
                return ResponseEntity.badRequest().body(new Problem("Вставьте HTML-код страницы."));
            }
            return ResponseEntity.ok(audit.review(html));
        } catch (CharacterCodingException ex) {
            return ResponseEntity.badRequest().body(new Problem("Используйте кодировку UTF-8."));
        }
    }
}
