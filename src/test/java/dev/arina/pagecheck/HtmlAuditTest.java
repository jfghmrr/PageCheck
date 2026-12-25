package dev.arina.pagecheck;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HtmlAuditTest {
    private final HtmlAudit audit = new HtmlAudit();

    private boolean passes(String html, String id) {
        return audit.review(html).checks().stream().filter(c -> id.equals(c.id())).findFirst().orElseThrow().passed();
    }

    @Test void completeDocumentPassesAllRules() {
        var report = audit.review("""
            <html lang="ru"><head>
              <title>Сад</title>
              <meta name="description" content="Сад весной">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <link rel="alternate CANONICAL" href="https://example.org/">
            </head><body><main><h1>Сад</h1><img alt=""></main></body></html>
            """);
        assertEquals(10, report.total());
        assertEquals(report.total(), report.passed());
        assertEquals(report.total(), report.checks().stream().map(HtmlAudit.Check::id).distinct().count());
    }

    @Test void duplicateOrEmptyTitlesFail() {
        assertFalse(passes("<title> </title>", "title"));
        assertFalse(passes("<title>A</title><title>B</title>", "title"));
        assertFalse(passes("<h1>A</h1><h1>B</h1>", "h1"));
    }

    @Test void decorativeImageCanHaveAnEmptyAlternative() {
        assertTrue(passes("<img alt=''>", "alt"));
        assertFalse(passes("<img src='/sample.jpg'>", "alt"));
    }

    @Test void duplicateIdsAreScopedToOneRequest() {
        assertFalse(passes("<p id='a'></p><div id='a'></div>", "ids"));
        assertTrue(passes("<p id='a'></p>", "ids"));
    }

    @Test void rejectsRelativeAndInvalidCanonical() {
        assertFalse(passes("<link rel='canonical' href='/shop'>", "canonical"));
        assertFalse(passes("<link rel='canonical' href='a b'>", "canonical"));
        assertFalse(passes("<link rel='canonical' href='ftp://example.org'>", "canonical"));
    }

    @Test void robotsUsesCaseInsensitiveTokens() {
        assertFalse(passes("<meta name='robots' content='follow, NOINDEX'>", "robots"));
        assertFalse(passes("<meta name='robots' content='none'>", "robots"));
        assertTrue(passes("<meta name='robots' content='nofollow'>", "robots"));
    }

    @Test void ignoresHeadingsInsideScriptsAndHiddenMainElements() {
        assertFalse(passes("<script>'<h1>Текст</h1>'</script>", "h1"));
        assertTrue(passes("<main></main><main hidden></main>", "main"));
    }
}
