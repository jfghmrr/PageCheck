package dev.arina.pagecheck;

import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

@Service
class HtmlAudit {
    record Check(String id, String group, String label, boolean passed, String detail) {}
    record Report(int passed, int total, List<Check> checks) {}

    Report review(String source) {
        Document doc = Jsoup.parse(source);
        List<Check> checks = List.of(
            title(doc), description(doc), heading(doc), canonical(doc), robots(doc),
            language(doc), imageAlternatives(doc), viewport(doc), uniqueIds(doc), mainLandmark(doc)
        );
        int passed = (int) checks.stream().filter(Check::passed).count();
        return new Report(passed, checks.size(), checks);
    }

    private static Check title(Document doc) {
        var titles = doc.head().select("title");
        boolean hasTitle = titles.size() == 1 && !titles.first().text().isBlank();
        return new Check("title", "SEO", "Заголовок страницы", hasTitle, hasTitle
            ? "В head есть один непустой title."
            : "Укажите в head один title, который передаёт тему страницы.");
    }

    private static Check description(Document doc) {
        var descriptions = doc.head().select("meta[name=description]");
        boolean description = descriptions.size() == 1 && !descriptions.first().attr("content").isBlank();
        return new Check("description", "SEO", "Метаописание", description, description
            ? "Задан один meta description с текстом."
            : "Добавьте в head один meta name=\"description\" с кратким описанием в content.");
    }

    private static Check heading(Document doc) {
        var headings = doc.select("h1");
        boolean singleH1 = headings.size() == 1 && !headings.first().text().isBlank();
        return new Check("h1", "Структура", "Главный заголовок", singleH1, singleH1
            ? "Есть один текстовый h1."
            : "Найдено h1 — " + headings.size() + ". Для ясной структуры оставьте один с текстом.");
    }

    private static Check canonical(Document doc) {
        var canonical = doc.head().select("link[rel]").stream()
            .filter(link -> Arrays.asList(link.attr("rel").toLowerCase(Locale.ROOT).split("\\s+")).contains("canonical"))
            .toList();
        boolean hasCanonical = canonical.size() == 1 && isHttpUrl(canonical.getFirst().attr("href"));
        return new Check("canonical", "SEO", "Канонический адрес", hasCanonical, hasCanonical
            ? "В head указана одна абсолютная ссылка canonical."
            : "Если страница доступна по нескольким URL, укажите её основной адрес в link rel=\"canonical\". Проверяется абсолютный HTTP(S) URL.");
    }

    private static Check robots(Document doc) {
        var robots = doc.head().select("meta[name=robots]");
        boolean noindex = robots.stream()
            .map(element -> element.attr("content").toLowerCase(Locale.ROOT))
            .flatMap(value -> Arrays.stream(value.split("[,\\s]+")))
            .anyMatch(value -> value.equals("noindex") || value.equals("none"));
        return new Check("robots", "SEO", "Индексация", !noindex, noindex
            ? "В meta robots есть noindex или none. Проверьте, нужно ли скрывать эту страницу из поиска."
            : "Запрет индексации в meta robots не найден.");
    }

    private static Check language(Document doc) {
        boolean lang = !doc.selectFirst("html").attr("lang").isBlank();
        return new Check("lang", "Доступность", "Язык страницы", lang, lang
            ? "У элемента html заполнен атрибут lang."
            : "Укажите язык на элементе html, например lang=\"ru\". Это помогает программам чтения с экрана.");
    }

    private static Check imageAlternatives(Document doc) {
        int missingAlt = doc.select("img:not([alt])").size();
        return new Check("alt", "Доступность", "Описания изображений", missingAlt == 0,
            missingAlt == 0 ? "Изображений без атрибута alt нет."
            : "Без alt — " + missingAlt + ". Опишите смысловые изображения. Для декоративных задайте alt=\"\".");
    }

    private static Check viewport(Document doc) {
        boolean viewport = doc.head().select("meta[name=viewport]").stream()
            .flatMap(tag -> Arrays.stream(tag.attr("content").split("[,;]")))
            .anyMatch(value -> value.strip().matches("(?i)width\\s*=\\s*device-width"));
        return new Check("viewport", "Структура", "Мобильный экран", viewport, viewport
            ? "Ширина viewport соответствует ширине устройства."
            : "Добавьте meta name=\"viewport\" с content=\"width=device-width, initial-scale=1\".");
    }

    private static Check uniqueIds(Document doc) {
        Set<String> seen = new HashSet<>();
        int duplicates = 0;
        for (Element node : doc.select("[id]")) {
            if (!node.id().isBlank() && !seen.add(node.id())) {
                duplicates++;
            }
        }
        return new Check("ids", "Структура", "Уникальные ID", duplicates == 0, duplicates == 0
            ? "Повторов непустых идентификаторов нет."
            : "Лишних вхождений ID — " + duplicates + ". Задайте каждому элементу отдельный id и обновите ссылки на него.");
    }

    private static Check mainLandmark(Document doc) {
        boolean main = doc.select("main:not([hidden])").size() == 1;
        return new Check("main", "Доступность", "Основное содержимое", main, main
            ? "Найден один main без атрибута hidden."
            : "Обозначьте основное содержимое одним элементом main без атрибута hidden.");
    }

    private static boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value.strip());
            return uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
