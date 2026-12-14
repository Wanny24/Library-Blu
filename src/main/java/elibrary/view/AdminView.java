package elibrary.view;

import static elibrary.view.CirculationView.loanBadge;
import static elibrary.view.Html.*;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AdminView {
    private AdminView() {}

    public static String dashboardPage(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        List<Library.Book> books = data.books().stream().filter(book -> !book.archived()).toList();
        long active = data.loans().stream().filter(loan -> loan.status() != Library.Status.RETURNED).count();
        long late = data.loans().stream().filter(loan -> loan.overdueOn(Library.today())).count();
        long members = data.accounts().stream().filter(account -> !account.admin() && account.enabled()).count();
        int year = reportYear(query);
        List<Library.Loan> yearly = data.loans().stream().filter(loan -> loan.start().getYear() == year).toList();
        YearMonth end = year == Library.today().getYear() ? YearMonth.from(Library.today()) : YearMonth.of(year, 12);
        StringBuilder labels = new StringBuilder();
        StringBuilder loans = new StringBuilder();
        StringBuilder returns = new StringBuilder();
        for (int index = Math.min(5, end.getMonthValue() - 1); index >= 0; index--) {
            YearMonth month = end.minusMonths(index);
            if (!labels.isEmpty()) {
                labels.append(",");
                loans.append(",");
                returns.append(",");
            }
            labels.append(month.format(DateTimeFormatter.ofPattern("MMM", INDONESIAN)));
            loans.append(data.loans().stream().filter(loan -> YearMonth.from(loan.start()).equals(month)).count());
            returns.append(data.returnDates().values().stream().filter(date -> YearMonth.from(date).equals(month)).count());
        }
        String chart = """
                <div class="chart-legend"><span>Peminjaman</span><span>Pengembalian</span></div>
                <canvas class="chart" data-labels="%s" data-loans="%s" data-returns="%s" role="img"
                aria-label="Peminjaman per bulan %s. Pengembalian per bulan %s. Bulan %s."></canvas>
                """.formatted(labels, loans, returns, loans, returns, labels);
        String controls = """
                <div class="dashboard-actions">
                  <a class="button primary" href="/admin/cards">%s Pindai Kartu</a>
                  %s
                </div>
                """.formatted(icon("qr"), yearControl("/admin", year));
        String summary = """
                <div class="stats admin-stats">%s%s%s%s</div>
                <div class="admin-columns">%s%s</div>
                """.formatted(
                stat("book", "Total Buku", number(books.stream().mapToInt(Library.Book::stock).sum()), "blue", "/admin/books"),
                stat("users", "Total Anggota", number(members), "green", "/admin/members"),
                stat("bookmark", "Peminjaman Aktif", number(active), "purple", "/admin/loans"),
                stat("clock", "Terlambat", number(late), "red", "/admin/fines"),
                panel("Statistik Transaksi", "", chart),
                panel("Transaksi Terbaru", "/admin/loans", transactionSummary(data, yearly.stream().limit(5).toList(), false)));
        return dashboard(context, "/admin", "Dashboard", pageTitle("Dashboard Admin",
                "Selamat datang kembali, " + escape(context.user().name()) + ". Kelola perpustakaan kampus dengan mudah dan terintegrasi.",
                controls) + summary);
    }

    public static String books(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        String editingId = query.getOrDefault("edit", "");
        Library.Book editing = data.books().stream().filter(book -> book.id().equals(editingId) && !book.archived())
                .findFirst().orElse(null);
        String editor = editing != null || query.containsKey("baru") ? bookEditor(context, editing, data.genres()) : "";
        StringBuilder rows = new StringBuilder();
        for (Library.Book book : data.books()) {
            if (book.archived()) {
                continue;
            }
            Library.Inventory inventory = data.inventory(book);
            rows.append("""
                    <tr><th scope="row">%s<span class="table-subtitle">%s</span></th>
                    <td>%s</td><td>%s</td><td>%s</td><td>%s</td><td class="table-actions">
                    <a class="button secondary small" href="/admin/books?edit=%s#form-buku">Edit</a>
                    %s</td></tr>
                    """.formatted(escape(book.title()), escape(book.author()), escape(book.genre()),
                    number(inventory.total()), number(inventory.available()), number(inventory.borrowed()),
                    escape(book.id()), action(context.csrfToken(),
                            "/admin/books/archive", book.id(), "Arsipkan", "quiet danger small", "",
                            "Arsipkan buku ini dari katalog?")));
        }
        String table = rows.isEmpty() ? empty("books", "Katalog masih kosong", "Tambahkan buku untuk mengisi katalog.", "")
                : """
                  <div class="table-card"><table><thead><tr><th scope="col">Buku</th><th scope="col">Kategori</th>
                  <th scope="col">Total eksemplar</th><th scope="col">Tersedia</th><th scope="col">Dipinjam</th><th scope="col">Aksi</th></tr></thead>
                  <tbody>%s</tbody></table></div>
                  """.formatted(rows);
        String content = pageTitle("Data Buku", "Tambah, perbarui, dan arsipkan buku dari koleksi perpustakaan.",
                "<a class=\"button primary\" href=\"/admin/books?baru=1#form-buku\">" + icon("plus") + " Tambah buku</a>")
                + editor + table;
        return dashboard(context, "/admin/books", "Data Buku", content);
    }

    private static String bookEditor(ViewContext context, Library.Book book, List<String> genres) {
        String options = "<option value=\"\">Pilih kategori</option>";
        for (String genre : genres) {
            options += "<option" + (book != null && genre.equals(book.genre()) ? " selected" : "")
                    + ">" + escape(genre) + "</option>";
        }
        return """
                <form class="book-editor" id="form-buku" action="/admin/books/save" method="post">
                  <h2>%s</h2>%s%s
                  <div class="field-grid">
                    <label>Judul buku<input name="title" required maxlength="120" value="%s"></label>
                    <label>Penulis<input name="author" required maxlength="100" value="%s"></label>
                    <label>Kategori<select name="genre" required>%s</select></label>
                    <label>Stok total<input name="stock" required type="number" min="0" max="999" value="%s"></label>
                  </div>
                  <label>Deskripsi buku<textarea name="description" rows="4" maxlength="1200" required
                    placeholder="Tulis ringkasan buku untuk membantu mahasiswa memilih bacaan.">%s</textarea></label>
                  <div class="editor-actions">
                    <button class="button primary">Simpan buku</button>
                    <a class="button secondary" href="/admin/books">Batal</a>
                  </div>
                </form>
                """.formatted(book == null ? "Tambah Buku" : "Edit Buku", hidden("csrf", context.csrfToken()),
                hidden("id", book == null ? "" : book.id()), escape(book == null ? "" : book.title()),
                escape(book == null ? "" : book.author()), options, book == null ? "1" : book.stock(),
                escape(book == null ? "" : book.description()));
    }

    public static String categories(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        String editing = query.getOrDefault("edit", "");
        StringBuilder rows = new StringBuilder();
        for (String genre : data.genres()) {
            long count = data.books().stream().filter(book -> !book.archived() && book.genre().equals(genre)).count();
            rows.append("""
                    <tr><th scope="row">%s</th><td>%s</td><td class="table-actions">
                    <a class="button secondary small" href="/admin/categories?edit=%s#form-kategori">Edit</a>%s</td></tr>
                    """.formatted(escape(genre), number(count), encode(genre),
                    action(context.csrfToken(), "/admin/categories/remove", genre, "Hapus", "quiet danger small", "", "Hapus kategori ini?")));
        }
        String editor = """
                <form class="book-editor" id="form-kategori" method="post" action="/admin/categories/save">
                <h2>%s</h2>%s%s<div class="field-grid"><label>Nama kategori
                <input name="name" maxlength="45" required value="%s"></label></div>
                <div class="editor-actions"><button class="button primary">Simpan kategori</button>%s</div></form>
                """.formatted(editing.isEmpty() ? "Tambah Kategori" : "Edit Kategori",
                hidden("csrf", context.csrfToken()), hidden("id", editing), escape(editing),
                editing.isEmpty() ? "" : "<a class=\"button secondary\" href=\"/admin/categories\">Batal</a>");
        return dashboard(context, "/admin/categories", "Kategori Buku",
                pageTitle("Kategori Buku", "Atur kategori yang digunakan untuk mengelompokkan koleksi.", "")
                + editor + table("Kategori|Judul aktif|Aksi", rows.toString()));
    }

    public static String reports(ViewContext context, Library.Snapshot data, Map<String, String> query) {
        int year = reportYear(query);
        List<Library.Loan> loans = data.loans().stream().filter(loan -> loan.start().getYear() == year).toList();
        List<Library.Loan> returned = data.loans().stream()
                .filter(loan -> data.returnDates().getOrDefault(loan.id(), LocalDate.MIN).getYear() == year).toList();
        long fineTotal = data.fines().stream().filter(fine -> fine.loan().start().getYear() == year)
                .mapToLong(Library.Fine::amount).sum();
        long suggestions = data.suggestions().stream().filter(item -> item.date().getYear() == year).count();
        String stats = "<div class=\"stats\">" + stat("book", "Judul di Katalog",
                number(data.books().stream().filter(book -> !book.archived()).count()), "blue", "/admin/books")
                + stat("users", "Akun Anggota", number(data.accounts().stream().filter(account -> !account.admin()).count()), "green", "/admin/members")
                + stat("clipboard", "Peminjaman", number(loans.size()), "blue", "/admin/loans")
                + stat("history", "Pengembalian", number(returned.size()), "green", "/admin/returns")
                + stat("coins", "Denda dari Peminjaman", rupiah(fineTotal), "gold", "/admin/fines")
                + stat("bulb", "Usulan Buku", number(suggestions), "purple", "/admin/suggestions") + "</div>";
        String controls = "<div class=\"report-controls\">" + yearControl("/admin/reports", year)
                + "<button class=\"button secondary\" id=\"print-report\" type=\"button\">Cetak laporan</button></div>";
        return dashboard(context, "/admin/reports", "Laporan",
                pageTitle("Laporan", "Rekap koleksi dan anggota saat ini serta aktivitas perpustakaan pada tahun " + year + ".", controls)
                + stats + panel("Peminjaman " + year, "/admin/loans", transactionSummary(data, loans, false))
                + panel("Pengembalian " + year, "/admin/returns", transactionSummary(data, returned, true)));
    }

    private static String transactionSummary(Library.Snapshot data, List<Library.Loan> loans, boolean showReturnDate) {
        if (loans.isEmpty()) {
            return empty("clipboard", "Belum ada transaksi", "Transaksi pada periode ini akan muncul di sini.", "");
        }
        StringBuilder rows = new StringBuilder();
        for (Library.Loan loan : loans) {
            rows.append("<tr><td>PJ-" + escape(loan.id().substring(0, Math.min(8, loan.id().length())).toUpperCase(Locale.ROOT))
                    + "</td><td>" + escape(data.memberNumber(loan.member()))
                    + "</td><td>" + escape(data.book(loan.bookId()).title()) + "</td><td>" + DATE.format(showReturnDate
                            ? data.returnDates().getOrDefault(loan.id(), loan.start()) : loan.start())
                    + "</td><td>" + loanBadge(loan) + "</td></tr>");
        }
        return table("ID|Anggota (NIM)|Buku|Tanggal|Status", rows.toString());
    }

    private static int reportYear(Map<String, String> query) {
        int current = Library.today().getYear();
        String value = query.getOrDefault("year", "");
        if (value.matches("[0-9]{4}")) {
            int year = Integer.parseInt(value);
            if (year >= 2000 && year <= current) {
                return year;
            }
        }
        return current;
    }

    private static String yearControl(String path, int year) {
        StringBuilder options = new StringBuilder();
        for (int item = Library.today().getYear(); item >= 2000; item--) {
            options.append(option(Integer.toString(item), "Jan " + item + " – Des " + item, item == year));
        }
        return """
                <form class="period-control" action="%s" method="get">%s<select aria-label="Periode tahun" name="year">%s</select>
                <noscript><button class="button secondary small">Pilih</button></noscript></form>
                """.formatted(path, icon("calendar"), options);
    }
}
