package elibrary.view;

import static elibrary.view.Html.*;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library;
import java.util.List;

public final class CirculationView {
    private CirculationView() {}

    public static String memberLoans(ViewContext context, Library.Snapshot data) {
        List<Library.Loan> active = data.loansFor(context.user().key()).stream()
                .filter(loan -> loan.status() != Library.Status.RETURNED).toList();
        String next = context.user().canBorrow()
                ? "<a class=\"button primary\" href=\"/catalog\">" + icon("plus") + " Pinjam buku</a>"
                : "<a class=\"button secondary\" href=\"/profile/verification\">" + icon("shield") + " Verifikasi untuk meminjam</a>";
        String content = pageTitle("Peminjaman Saya", "Pantau buku yang sedang dipinjam dan ajukan pengembalian.", next)
                + loansTable(context, data, active, false);
        return dashboard(context, "/loans", "Peminjaman Saya", content);
    }

    public static String history(ViewContext context, Library.Snapshot data) {
        List<Library.Loan> history = data.loansFor(context.user().key()).stream()
                .filter(loan -> loan.status() == Library.Status.RETURNED).toList();
        return dashboard(context, "/history", "Riwayat",
                pageTitle("Riwayat", "Lihat daftar buku yang sudah kamu kembalikan.", "")
                + (history.isEmpty() ? empty("history", "Belum ada riwayat", "Peminjaman yang telah selesai akan tampil di sini.", "")
                : loansTable(context, data, history, false)));
    }

    public static String adminLoans(ViewContext context, Library.Snapshot data) {
        List<Library.Loan> ordered = data.loans().stream()
                .sorted(java.util.Comparator.comparing(loan -> loan.status() != Library.Status.REQUESTED)).toList();
        StringBuilder members = new StringBuilder();
        data.accounts().stream().filter(Library.Account::canBorrow)
                .forEach(account -> members.append(option(account.key(), account.number() + " · " + account.name(), false)));
        StringBuilder books = new StringBuilder();
        data.books().stream().filter(book -> !book.archived() && data.available(book) > 0)
                .forEach(book -> books.append(option(book.id(), book.title(), false)));
        String editor = members.isEmpty() ? """
                <section class="panel">
                  <div class="panel-heading"><h2>Catat peminjaman</h2>
                    <a class="text-link" href="/admin/verification">Periksa pengajuan verifikasi</a></div>
                  <p>Belum ada anggota aktif yang sudah diverifikasi.</p>
                </section>
                """ : """
                <details class="book-editor expandable" id="tambah-peminjaman">
                <summary>Catat peminjaman</summary>
                <form action="/admin/loans/borrow" method="post">%s
                <div class="field-grid"><label>Anggota terverifikasi<select name="member" required><option value="">Pilih anggota</option>%s</select></label>
                <label>Buku<select name="id" required><option value="">Pilih buku</option>%s</select></label></div>
                <div class="editor-actions"><button class="button primary">Simpan peminjaman</button></div></form></details>
                """.formatted(hidden("csrf", context.csrfToken()), members, books);
        return dashboard(context, "/admin/loans", "Peminjaman",
                pageTitle("Peminjaman", "Catat peminjaman baru dan pantau status setiap transaksi.", "")
                        + editor + loansTable(context, data, ordered, true));
    }

    public static String returns(ViewContext context, Library.Snapshot data) {
        List<Library.Loan> open = data.loans().stream().filter(loan -> loan.status() != Library.Status.RETURNED)
                .sorted(java.util.Comparator.comparing(loan -> loan.status() != Library.Status.REQUESTED)).toList();
        List<Library.Loan> returned = data.loans().stream().filter(loan -> loan.status() == Library.Status.RETURNED).toList();
        return dashboard(context, "/admin/returns", "Pengembalian",
                pageTitle("Pengembalian", "Konfirmasi buku yang diterima dan lihat riwayat pengembalian.", "")
                + panel("Buku yang masih dipinjam", "", open.isEmpty()
                        ? empty("history", "Tidak ada buku yang perlu dikembalikan", "Transaksi aktif akan tampil di sini.", "")
                        : loansTable(context, data, open, true, true))
                + panel("Riwayat Pengembalian", "", returned.isEmpty()
                        ? empty("history", "Belum ada pengembalian", "Pengembalian yang dikonfirmasi akan tampil di sini.", "")
                        : loansTable(context, data, returned, true)));
    }

    public static String fines(ViewContext context, Library.Snapshot data) {
        boolean admin = context.user().admin();
        List<Library.Fine> fines = data.fines().stream().filter(fine -> admin || fine.loan().member().equals(context.user().key())).toList();
        long outstanding = fines.stream().filter(fine -> !fine.paid()).mapToLong(Library.Fine::amount).sum();
        long paid = fines.stream().filter(Library.Fine::paid).mapToLong(Library.Fine::amount).sum();
        StringBuilder rows = new StringBuilder();
        for (Library.Fine fine : fines) {
            Library.Loan loan = fine.loan();
            String status = fine.paid() ? badge("green", "Lunas")
                    : (loan.status() == Library.Status.RETURNED ? badge("gold", "Belum dibayar") : badge("red", "Buku belum kembali"));
            String pay = !fine.paid() && loan.status() == Library.Status.RETURNED
                    ? action(context.csrfToken(), "/admin/fines/pay", loan.id(), "Konfirmasi pembayaran", "primary small", "", "Pembayaran sudah diterima?")
                    : "—";
            rows.append("""
                    <tr><th scope="row">%s</th>%s<td>%s</td><td>%s hari</td><td>%s</td><td>%s</td>%s</tr>
                    """.formatted(escape(data.book(loan.bookId()).title()),
                    admin ? "<td>" + escape(data.memberNumber(loan.member())) + "</td>" : "",
                    DATE.format(loan.due()), fine.days(), rupiah(fine.amount()), status, admin ? "<td>" + pay + "</td>" : ""));
        }
        String title = admin ? "Denda" : "Denda Saya";
        String route = admin ? "/admin/fines" : "/fines";
        return dashboard(context, route, title,
                pageTitle(title, admin ? "Pantau denda dan catat pembayaran yang telah diterima."
                        : "Lihat rincian denda keterlambatan dan riwayat pembayaran.", "")
                + "<div class=\"stats two-stats\">" + stat("coins", "Denda belum lunas", rupiah(outstanding), "gold", "")
                + stat("check", "Denda lunas", rupiah(paid), "green", "") + "</div>"
                + (fines.isEmpty() ? empty("coins", "Belum ada denda", "Rincian denda keterlambatan akan muncul di sini.", "")
                : table("Buku|" + (admin ? "Anggota (NIM)|" : "") + "Jatuh tempo|Keterlambatan|Nominal|Status"
                        + (admin ? "|Aksi" : ""), rows.toString())));
    }

    public static String suggestions(ViewContext context, Library.Snapshot data) {
        boolean admin = context.user().admin();
        String editor = admin ? "" : """
                <form class="book-editor" action="/suggestions/send" method="post">
                  <h2>Ajukan usulan buku</h2>%s
                  <div class="field-grid">
                    <label>Judul buku<input name="title" maxlength="120" required></label>
                    <label>Penulis<input name="author" maxlength="100" required></label>
                  </div>
                  <label>Alasan usulan (opsional)<textarea name="reason" rows="3" maxlength="500"></textarea></label>
                  <div class="editor-actions"><button class="button primary">%s Kirim usulan</button></div>
                </form>
                """.formatted(hidden("csrf", context.csrfToken()), icon("arrow"));
        List<Library.Suggestion> suggestions = data.suggestions().stream()
                .filter(item -> admin || item.member().equals(context.user().key())).toList();
        StringBuilder rows = new StringBuilder();
        for (Library.Suggestion item : suggestions) {
            boolean pending = item.status().equals("Menunggu");
            String buttons = """
                    <form class="inline-form review-actions" action="/admin/suggestions/review" method="post">%s%s
                    <button class="button primary small" name="decision" value="Disetujui">Setujui</button>
                    <button class="button secondary danger small" name="decision" value="Ditolak">Tolak</button></form>
                    """.formatted(hidden("csrf", context.csrfToken()), hidden("id", item.id()));
            rows.append("""
                    <tr><th scope="row">%s<span class="table-subtitle">%s</span></th>%s<td>%s</td>
                    <td>%s</td><td>%s</td>%s</tr>
                    """.formatted(escape(item.title()), escape(item.author()),
                    admin ? "<td>" + escape(data.memberNumber(item.member())) + "</td>" : "",
                    escape(item.reason().isEmpty() ? "—" : item.reason()), DATE.format(item.date()),
                    badge(pending ? "gold" : item.status().equals("Disetujui") ? "green" : "red", item.status()),
                    admin ? "<td>" + (pending ? buttons : "—") + "</td>" : ""));
        }
        String list = suggestions.isEmpty()
                ? empty("bulb", "Belum ada usulan buku", admin ? "Usulan mahasiswa akan muncul di sini." : "Usulan yang kamu kirim akan muncul di sini.", "")
                : table("Buku|" + (admin ? "Anggota (NIM)|" : "") + "Alasan|Tanggal|Status" + (admin ? "|Aksi" : ""), rows.toString());
        return dashboard(context, admin ? "/admin/suggestions" : "/suggestions", "Usulan Buku",
                pageTitle("Usulan Buku", admin ? "Tinjau usulan buku baru dari mahasiswa."
                        : "Usulkan judul yang ingin kamu lihat di koleksi perpustakaan.", "") + editor
                + (admin ? list : panel("Riwayat Usulan", "", list)));
    }

    private static String loansTable(ViewContext context, Library.Snapshot data, List<Library.Loan> loans, boolean admin) {
        return loansTable(context, data, loans, admin, false);
    }

    private static String loansTable(ViewContext context, Library.Snapshot data, List<Library.Loan> loans, boolean admin, boolean returns) {
        if (loans.isEmpty()) {
            return empty("book", "Belum ada peminjaman",
                    admin ? "Transaksi akan muncul saat anggota meminjam buku." : "Buku yang Anda pinjam akan muncul di sini.",
                    admin ? "" : "<a class=\"button secondary\" href=\"/catalog\">Jelajahi katalog</a>");
        }
        StringBuilder rows = new StringBuilder();
        for (Library.Loan loan : loans) {
            Library.Book book = data.book(loan.bookId());
            String status = loanBadge(loan);
            String button = "—";
            if (returns && loan.status() != Library.Status.RETURNED) {
                button = action(context.csrfToken(), "/admin/returns/confirm", loan.id(), "Konfirmasi", "primary small", "", "Buku sudah diterima?");
            } else if (admin && loan.status() == Library.Status.REQUESTED) {
                button = action(context.csrfToken(), "/admin/loans/confirm", loan.id(), "Konfirmasi", "primary small", "", "");
            } else if (!admin && loan.status() == Library.Status.ACTIVE) {
                button = action(context.csrfToken(), "/loans/return", loan.id(), "Ajukan pengembalian", "secondary small", "", "");
            }
            rows.append("""
                    <tr><th scope="row">%s<span class="table-subtitle">%s</span></th>%s
                    <td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>
                    """.formatted(escape(book.title()), escape(book.author()),
                    admin ? "<td>" + escape(data.memberNumber(loan.member())) + "</td>" : "", DATE.format(loan.start()),
                    DATE.format(loan.due()) + (data.returnDates().containsKey(loan.id())
                            ? "<span class=\"table-subtitle\">Kembali " + DATE.format(data.returnDates().get(loan.id())) + "</span>" : ""),
                    status, button));
        }
        return """
                <div class="table-card"><table>
                  <thead><tr><th scope="col">Buku</th>%s<th scope="col">Dipinjam</th>
                  <th scope="col">Batas kembali</th><th scope="col">Status</th><th scope="col">Aksi</th></tr></thead>
                  <tbody>%s</tbody>
                </table></div>
                """.formatted(admin ? "<th scope=\"col\">Anggota</th>" : "", rows);
    }

    static String loanBadge(Library.Loan loan) {
        return switch (loan.status()) {
            case ACTIVE -> loan.overdueOn(Library.today()) ? badge("red", "Terlambat") : badge("blue", "Dipinjam");
            case REQUESTED -> badge("gold", "Menunggu konfirmasi");
            case RETURNED -> badge("green", "Dikembalikan");
        };
    }
}
