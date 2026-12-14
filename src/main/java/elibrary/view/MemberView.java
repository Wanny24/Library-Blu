package elibrary.view;

import static elibrary.view.CirculationView.loanBadge;
import static elibrary.view.Html.*;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library;
import java.util.List;
import java.util.Map;

public final class MemberView {
    private MemberView() {}

    public static String dashboardPage(ViewContext context, Library.Snapshot data) {
        List<Library.Loan> active = data.loansFor(context.user().key()).stream()
                .filter(loan -> loan.status() != Library.Status.RETURNED).toList();
        long due = active.stream().filter(loan -> !loan.due().isBefore(Library.today())
                && !loan.due().isAfter(Library.today().plusDays(7))).count();
        long totalFines = data.fines().stream().filter(fine -> !fine.paid() && fine.loan().member().equals(context.user().key()))
                .mapToLong(Library.Fine::amount).sum();
        long suggestions = data.suggestions().stream().filter(item -> item.member().equals(context.user().key())).count();
        StringBuilder recommended = new StringBuilder();
        data.books().stream().filter(book -> !book.archived())
                .sorted(java.util.Comparator.comparingInt(MemberView::recommendationOrder)).limit(4)
                .forEach(book -> recommended.append(bookCard(context, data, book, true, "", "")));
        StringBuilder latest = new StringBuilder();
        active.stream().limit(3).forEach(loan -> {
            Library.Book book = data.book(loan.bookId());
            latest.append("""
                    <a class="loan-preview" href="/loans">%s<span class="preview-copy"><strong>%s</strong><span>%s</span>
                    <small>Jatuh tempo: %s</small></span>%s</a>
                    """.formatted(cover(book), escape(book.title()), escape(book.author()), DATE.format(loan.due()), loanBadge(loan)));
        });
        String content = """
                <section class="hero">
                  <div class="hero-content">
                    <h1>Halo, %s! <span aria-hidden="true">👋</span></h1>
                    <p>Temukan buku, ajukan peminjaman, dan kelola koleksimu di sini.</p>
                    <a href="/profile/verification" class="hero-verification">Status verifikasi %s</a>
                    <div class="hero-search">%s<a class="filter-button" href="/catalog#filter" aria-label="Filter katalog">%s</a>
                      <a class="button secondary member-card-link" href="/profile/card" aria-label="Kartu Anggota">%s <span>Kartu Anggota</span></a>
                    </div>
                  </div>
                  <img class="reader-art" src="/reader.webp" alt="">
                </section>
                <div class="stats member-stats">%s%s%s%s</div>
                <div class="member-columns">
                  %s
                  %s
                </div>
                """.formatted(escape(context.user().name()), VerificationView.statusBadge(context.user().verificationStatus()),
                search("", ""), icon("filter"), icon("qr"),
                stat("book", "Buku Dipinjam", number(active.size()), "blue", "/loans"),
                stat("calendar", "Jatuh Tempo<br>(7 Hari)", number(due), "green", "/loans"),
                stat("coins", "Total Denda", rupiah(totalFines), "gold", "/fines"),
                stat("bulb", "Usulan Buku", number(suggestions), "purple", "/suggestions"),
                panel("Rekomendasi untukmu", "/catalog", recommended.isEmpty()
                        ? empty("book", "Katalog kosong", "Koleksi yang ditambahkan akan muncul di sini.", "")
                        : "<div class=\"book-grid recommendations\">" + recommended + "</div>"),
                panel("Peminjaman Aktif", "/loans", latest.isEmpty()
                        ? empty("clipboard", "Belum ada peminjaman aktif", "Buku yang kamu pinjam akan muncul di sini.",
                                "<a class=\"button secondary small\" href=\"/catalog\">Jelajahi katalog</a>")
                        : "<div class=\"loan-previews\">" + latest + "</div>"));
        return dashboard(context, "/dashboard", "Beranda", content);
    }

    private static int recommendationOrder(Library.Book book) {
        if (book.title().equalsIgnoreCase("Atomic Habits")) {
            return 0;
        }
        return switch (book.artwork()) {
            case 10 -> 1;
            case 11 -> 2;
            case 12 -> 3;
            default -> 4;
        };
    }

    public static String catalog(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        String id = query.getOrDefault("book", "");
        if (!id.isEmpty()) {
            Library.Book book = data.books().stream().filter(item -> item.id().equals(id) && !item.archived()).findFirst().orElse(null);
            String content = book == null
                    ? empty("book", "Buku tidak tersedia", "Buku ini sudah tidak ada dalam katalog.",
                            "<a class=\"button secondary\" href=\"/catalog\">Kembali ke katalog</a>")
                    : """
                      <a class="button secondary small back-link" href="/catalog">Kembali ke katalog</a>
                      <article class="book-detail panel">
                        %s
                        <div class="book-detail-content">
                          <span class="category">%s</span><h1>%s</h1><p>%s</p>
                          <section class="book-description"><h2>Deskripsi Buku</h2><p>%s</p></section>
                          %s
                          <div class="book-actions">%s</div>
                        </div>
                      </article>
                      """.formatted(cover(book), escape(book.genre()), escape(book.title()), escape(book.author()),
                      description(book), stockSummary(data.inventory(book)), borrowButton(context, data, book));
            return dashboard(context, "/catalog", "Detail Buku", content);
        }
        return dashboard(context, "/catalog", "Katalog Buku", catalogSection(context, data, query));
    }

    private static String catalogSection(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        String search = query.getOrDefault("q", "").strip();
        String searchValue = search.toLowerCase(INDONESIAN);
        String chosen = query.getOrDefault("genre", "");
        String genre = data.genres().contains(chosen) || "saved".equals(chosen) ? chosen : "";
        StringBuilder cards = new StringBuilder();
        for (Library.Book book : data.books()) {
            boolean matchesGenre = genre.isEmpty() || (genre.equals("saved")
                    ? data.saved().contains(book.id()) : book.genre().equals(genre));
            if (book.archived() || !matchesGenre
                    || !(book.title() + " " + book.author() + " " + book.genre()).toLowerCase(INDONESIAN).contains(searchValue)) {
                continue;
            }
            cards.append(bookCard(context, data, book, false, search, genre));
        }
        StringBuilder tabs = new StringBuilder(filter(search, "", genre, "Semua Buku"));
        for (String option : data.genres()) {
            tabs.append(filter(search, option, genre, option));
        }
        tabs.append(filter(search, "saved", genre, "Tersimpan"));
        return pageTitle("Katalog Buku", "Cari judul, penulis, atau kategori untuk menemukan buku.", search(search, genre))
                + "<section class=\"panel catalog-inventory\"><h2>Stok Seluruh Katalog</h2>"
                + stockSummary(data.catalogInventory()) + "</section>"
                + "<nav class=\"tabs\" aria-label=\"Kategori buku\" id=\"filter\">" + tabs + "</nav>"
                + (cards.isEmpty() ? empty("search", "Buku tidak ditemukan", "Coba kata kunci atau kategori lain.",
                        "<a class=\"button secondary\" href=\"/catalog\">Tampilkan semua buku</a>")
                        : "<div class=\"book-grid catalog-grid\">" + cards + "</div>");
    }

    private static String search(String value, String genre) {
        return """
                <form class="search" action="/catalog" method="get" role="search">
                  <button type="submit" class="bare" aria-label="Cari">%s</button>
                  <input aria-label="Cari judul, penulis, atau kata kunci" name="q" value="%s" maxlength="120"
                  placeholder="Cari judul, penulis, atau kata kunci...">%s
                </form>
                """.formatted(icon("search"), escape(value), genre.isEmpty() ? "" : hidden("genre", genre));
    }

    private static String bookCard(ViewContext context, Library.Snapshot data, Library.Book book, boolean compact, String search, String genre) {
        String href = "/catalog?book=" + encode(book.id());
        String label = data.saved().contains(book.id()) ? "Hapus dari buku tersimpan" : "Simpan buku";
        String save = """
                <form class="save-book" method="post" action="/saved">%s%s%s%s%s
                  <button class="bare%s" type="submit" title="%s" aria-label="%s: %s" aria-pressed="%s">%s</button>
                </form>
                """.formatted(hidden("csrf", context.csrfToken()), hidden("id", book.id()), hidden("source", compact ? "/dashboard" : "/catalog"), hidden("q", search), hidden("genre", genre),
                data.saved().contains(book.id()) ? " saved" : "", label, label, escape(book.title()),
                data.saved().contains(book.id()), icon("bookmark"));
        String details = compact ? "" : "<p class=\"book-summary\">" + description(book) + "</p>";
        String footer = compact ? "<div class=\"book-actions\">" + stock(data.available(book)) + "</div>"
                : "<div class=\"catalog-card-inventory\">" + stockSummary(data.inventory(book))
                        + "<div class=\"book-actions\">" + borrowButton(context, data, book) + "</div></div>";
        return """
                <article class="book-card">
                  <div class="cover-panel theme-%d"><a href="%s" aria-label="Detail %s">%s</a>%s</div>
                  <div class="book-info">%s<h3><a href="%s">%s</a></h3><p>%s</p>%s%s</div>
                </article>
                """.formatted(book.artwork(), href, escape(book.title()), cover(book), save,
                compact ? "" : "<span class=\"category\">" + escape(book.genre()) + "</span>",
                href, escape(book.title()), escape(book.author()), details, footer);
    }

    private static String description(Library.Book book) {
        return book.description().isBlank() ? "Deskripsi buku ini belum ditambahkan." : escape(book.description());
    }

    private static String stockSummary(Library.Inventory stock) {
        return """
                <dl class="book-stock" aria-label="Jumlah eksemplar">
                  <div><dt>Total</dt><dd>%s</dd></div>
                  <div><dt>Tersedia</dt><dd>%s</dd></div>
                  <div><dt>Dipinjam</dt><dd>%s</dd></div>
                </dl>
                """.formatted(number(stock.total()), number(stock.available()), number(stock.borrowed()));
    }

    private static String cover(Library.Book book) {
        int art = switch (book.title().toLowerCase(INDONESIAN)) {
            case "atomic habits" -> 9;
            case "clean code" -> 10;
            case "algoritma dan struktur data" -> 11;
            case "basis data" -> 12;
            case "dasar pemrograman" -> 13;
            case "sistem basis data" -> 14;
            default -> book.artwork() >= 9 ? 0 : book.artwork();
        };
        String title = art >= 9 && art <= 14 ? "" : "<span>" + escape(book.title()) + "</span>";
        return "<span aria-hidden=\"true\" class=\"cover art-" + art + "\">" + title + "</span>";
    }

    private static String borrowButton(ViewContext context, Library.Snapshot data, Library.Book book) {
        boolean borrowed = data.loansFor(context.user().key()).stream().anyMatch(loan -> loan.bookId().equals(book.id())
                && loan.status() != Library.Status.RETURNED);
        if (borrowed) {
            return "<a href=\"/loans\" class=\"button secondary small\">Lihat pinjaman</a>";
        }
        if (data.available(book) < 1) {
            return "<button class=\"button secondary small\" disabled>Stok habis</button>";
        }
        if (!context.user().canBorrow()) {
            return "<a class=\"button secondary small\" href=\"/profile/verification\">Verifikasi untuk meminjam</a>";
        }
        return action(context.csrfToken(), "/loans/borrow", book.id(), "Pinjam", "primary small", "/catalog", "");
    }

    private static String stock(int count) {
        return count > 0 ? "<span class=\"stock\">Tersedia (" + count + ")</span>"
                : "<span class=\"stock unavailable\">Stok habis</span>";
    }

    private static String filter(String search, String option, String selected, String label) {
        String url = "/catalog?genre=" + encode(option) + (search.isEmpty() ? "" : "&q=" + encode(search));
        return "<a class=\"tab" + (option.equals(selected) ? " active\" aria-current=\"true" : "")
                + "\" href=\"" + escape(url) + "\">" + escape(label) + "</a>";
    }
}
