package elibrary.view;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class Html {
    private Html() {}

    static final Locale INDONESIAN = Locale.forLanguageTag("id-ID");
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", INDONESIAN);

    static String table(String headers, String rows) {
        StringBuilder heading = new StringBuilder();
        for (String header : headers.split("\\|")) {
            heading.append("<th scope=\"col\">").append(header).append("</th>");
        }
        return "<div class=\"table-card\"><table><thead><tr>" + heading + "</tr></thead><tbody>" + rows + "</tbody></table></div>";
    }

    static String option(String value, String label, boolean selected) {
        return "<option value=\"" + escape(value) + "\"" + (selected ? " selected" : "") + ">" + escape(label) + "</option>";
    }

    static String pageTitle(String title, String description, String extra) {
        return "<div class=\"section-heading\"><div><h1>" + title + "</h1><p>" + description
                + "</p></div>" + extra + "</div>";
    }

    static String panel(String title, String href, String body) {
        String link = href.isEmpty() ? "" : "<a class=\"text-link\" href=\"" + href + "\">Lihat Semua " + icon("arrow") + "</a>";
        return "<section class=\"panel\"><div class=\"panel-heading\"><h2>" + title + "</h2>" + link + "</div>" + body + "</section>";
    }

    static String stat(String symbol, String label, String count, String color, String href) {
        String tag = href.isEmpty() ? "div" : "a";
        return "<" + tag + " class=\"stat\"" + (href.isEmpty() ? "" : " href=\"" + href + "\"")
                + "><span class=\"stat-icon " + color + "\">" + icon(symbol)
                + "</span><div><strong>" + count + "</strong><p>" + label + "</p></div></" + tag + ">";
    }

    static String number(long value) {
        return NumberFormat.getIntegerInstance(INDONESIAN).format(value);
    }

    static String rupiah(long value) {
        return "Rp " + number(value);
    }

    static String empty(String symbol, String title, String description, String extra) {
        return "<div class=\"empty\"><span class=\"stat-icon clay\">" + icon(symbol) + "</span><h3>"
                + title + "</h3><p>" + description + "</p>" + extra + "</div>";
    }

    static String badge(String color, String text) {
        return "<span class=\"badge " + color + "\">" + text + "</span>";
    }

    static String notice(ViewContext.Notice notice) {
        return notice == null ? "" : "<div class=\"notice " + (notice.error() ? "error" : "success")
                + "\" role=\"" + (notice.error() ? "alert" : "status") + "\">"
                + icon(notice.error() ? "warning" : "check") + "<span>" + escape(notice.message()) + "</span></div>";
    }

    static String action(String csrfToken, String path, String id, String label, String style,
            String source, String confirmation) {
        return "<form class=\"inline-form\" action=\"" + path + "\" method=\"post\""
                + (confirmation.isEmpty() ? "" : " data-confirm=\"" + escape(confirmation) + "\"") + ">"
                + hidden("csrf", csrfToken) + hidden("id", id)
                + (source.isEmpty() ? "" : hidden("source", source))
                + "<button class=\"button " + style + "\" type=\"submit\">" + label + "</button></form>";
    }

    static String hidden(String name, String value) {
        return "<input type=\"hidden\" name=\"" + name + "\" value=\"" + escape(value) + "\">";
    }

    static String document(String title, String body) {
        return """
                <!doctype html>
                <html lang="id">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <meta name="theme-color" content="#edf3fe">
                  <title>%s · E-Library Kampus</title>
                  <link rel="stylesheet" href="/style.css">
                  <script src="/app.js" defer></script>
                </head>
                <body>%s</body>
                </html>
                """.formatted(escape(title), body);
    }

    static String icon(String name) {
        String shape = switch (name) {
            case "logo" -> "<path fill='currentColor' stroke='none' d='M12 5.2C9.4 3.1 6.7 2.6 3.8 3v13.1c2.9-.4 5.5.2 8.2 2.2 2.7-2 5.3-2.6 8.2-2.2V3c-2.9-.4-5.6.1-8.2 2.2Z'/><path d='M2 5v13c3.8-.8 7 .1 10 2.3 3-2.2 6.2-3.1 10-2.3V5'/><path d='M12 5v12' stroke='var(--logo-spine, #f2f7fc)'/>";
            case "book" -> "<path d='M12 6.5C9.7 4.7 6.5 4.3 3 5.2v13.3c3.5-.9 6.7-.5 9 1.3 2.3-1.8 5.5-2.2 9-1.3V5.2c-3.5-.9-6.7-.5-9 1.3Zm0 0v13.3'/>";
            case "books" -> "<path d='M3 4h5v16H3zM8 4h5v16H8zM14 5l4.5-1.2 4 15-4.5 1.2zM5.5 8h0M10.5 8h0'/>";
            case "grid" -> "<rect x='3' y='3' width='7' height='7' rx='1'/><rect x='14' y='3' width='7' height='7' rx='1'/><rect x='3' y='14' width='7' height='7' rx='1'/><rect x='14' y='14' width='7' height='7' rx='1'/>";
            case "clock" -> "<circle cx='12' cy='12' r='9'/><path d='M12 7v5l3 2'/>";
            case "check" -> "<circle cx='12' cy='12' r='9'/><path d='m8 12 2.5 2.5L16 9'/>";
            case "logout" -> "<path d='M11 4H5v16h6m-1-8h11m-4-4 4 4-4 4'/>";
            case "arrow" -> "<path d='M4 12h15m-6-6 6 6-6 6'/>";
            case "search" -> "<circle cx='10.5' cy='10.5' r='6.5'/><path d='m16 16 4 4'/>";
            case "user" -> "<circle cx='12' cy='8' r='3.5'/><path d='M5 20v-1a5 5 0 0 1 5-5h4a5 5 0 0 1 5 5v1'/>";
            case "shield" -> "<path d='M12 22s7-3.5 7-10V5l-7-3-7 3v7c0 6.5 7 10 7 10Z'/><path d='m9 12 2 2 4-4'/>";
            case "eye" -> "<path d='M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6Z'/><circle cx='12' cy='12' r='2.5'/>";
            case "plus" -> "<path d='M12 5v14M5 12h14'/>";
            case "home" -> "<path d='m3 10 9-7 9 7m-2-1v11h-5v-6h-4v6H5V9'/>";
            case "menu" -> "<path d='M4 6h16M4 12h11M4 18h7'/>";
            case "chevron" -> "<path d='m6 9 6 6 6-6'/>";
            case "bell" -> "<path d='M18 8a6 6 0 0 0-12 0c0 6-3 7-3 9h18c0-2-3-3-3-9m-8 12a2 2 0 0 0 4 0'/>";
            case "calendar" -> "<rect x='3' y='5' width='18' height='16' rx='2'/><path d='M7 3v5m10-5v5M3 10h18'/>";
            case "qr" -> "<rect x='3' y='3' width='6' height='6' rx='1'/><rect x='15' y='3' width='6' height='6' rx='1'/><rect x='3' y='15' width='6' height='6' rx='1'/><path d='M15 15v3h3v3m3-6v3m-6 3h.01M12 12h.01'/>";
            case "history" -> "<path d='M3 12a9 9 0 1 1 2.5 6.3M3 5v7h7m2-5v5l4 2'/>";
            case "lock" -> "<rect x='5' y='10' width='14' height='11' rx='2'/><path d='M8 10V7a4 4 0 0 1 8 0v3m-4 4v3'/>";
            case "mail" -> "<rect x='3' y='5' width='18' height='14' rx='2'/><path d='m4 7 8 6 8-6'/>";
            case "clipboard" -> "<rect x='5' y='5' width='15' height='16' rx='2'/><path d='M9 3h7v4H9zm0 9h6m-6 4h6'/>";
            case "bookmark" -> "<path d='M6 4h12a1 1 0 0 1 1 1v16l-7-5-7 5V5a1 1 0 0 1 1-1Z'/>";
            case "bulb" -> "<path d='M9 18c0-4-4-4-4-9a7 7 0 1 1 14 0c0 5-4 5-4 9zm0 0v2a1 1 0 0 0 1 1h4a1 1 0 0 0 1-1v-2'/>";
            case "coins" -> "<ellipse cx='12' cy='5' rx='8' ry='3'/><path d='M4 5v6c0 4 16 4 16 0V5M4 11v6c0 4 16 4 16 0v-6'/>";
            case "wallet" -> "<path d='M20 7H5a2 2 0 0 1 0-4h12v4m3 0v13H5a2 2 0 0 1-2-2V5m17 6h-4a2 2 0 0 0 0 4h4m-4-2h.01'/>";
            case "tag" -> "<path d='M3 3h8l10 10-8 8L3 11zm4 4h.01'/>";
            case "users" -> "<circle cx='9' cy='8' r='3'/><path d='M3 20v-2a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v2zm13-15a3 3 0 0 1 0 6m2 3a4 4 0 0 1 3 4v2h-3'/>";
            case "chart" -> "<rect x='3' y='3' width='18' height='18' rx='2'/><path d='M7 16v-3m5 3V7m5 9v-6'/>";
            case "filter" -> "<path d='M3 6h18M3 12h18M3 18h18M8 4v4m8 2v4m-6 2v4'/>";
            case "settings" -> "<path d='m9 3 1-1h4l1 3 2 1 3-1 2 4-2 2v2l2 2-2 4-3-1-2 1-1 3h-4l-1-3-2-1-3 1-2-4 2-2v-2L2 9l2-4 3 1 2-1z'/><circle cx='12' cy='12' r='3'/>";
            case "warning" -> "<circle cx='12' cy='12' r='9'/><path d='M12 7v6m0 3h.01'/>";
            default -> throw new IllegalArgumentException(name);
        };
        return "<svg aria-hidden=\"true\" viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.65\" stroke-linecap=\"round\" stroke-linejoin=\"round\">" + shape + "</svg>";
    }

    static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
