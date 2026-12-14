package elibrary.controller;

import static elibrary.controller.Responses.*;

import elibrary.controller.Sessions.Session;
import elibrary.model.Library;
import elibrary.view.AccountView;
import elibrary.view.AdminView;
import elibrary.view.CardView;
import elibrary.view.CirculationView;
import elibrary.view.VerificationView;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
final class AdminController {
    private final Library library;
    private final Sessions sessions;

    AdminController(Library library, Sessions sessions) {
        this.library = library;
        this.sessions = sessions;
    }

    @GetMapping
    ResponseEntity<String> dashboard(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AdminView.dashboardPage(sessions.view(session), snapshot(session), query));
    }

    @GetMapping("/books")
    ResponseEntity<String> books(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AdminView.books(sessions.view(session), snapshot(session), query));
    }

    @GetMapping("/categories")
    ResponseEntity<String> categories(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AdminView.categories(sessions.view(session), snapshot(session), query));
    }

    @GetMapping("/members")
    ResponseEntity<String> members(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AccountView.accounts(sessions.view(session), snapshot(session), query, "/admin/members"));
    }

    @GetMapping("/staff")
    ResponseEntity<String> staff(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AccountView.accounts(sessions.view(session), snapshot(session), query, "/admin/staff"));
    }

    @GetMapping("/loans")
    ResponseEntity<String> loans(@RequestAttribute("session") Session session) {
        return html(CirculationView.adminLoans(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/returns")
    ResponseEntity<String> returns(@RequestAttribute("session") Session session) {
        return html(CirculationView.returns(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/fines")
    ResponseEntity<String> fines(@RequestAttribute("session") Session session) {
        return html(CirculationView.fines(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/suggestions")
    ResponseEntity<String> suggestions(@RequestAttribute("session") Session session) {
        return html(CirculationView.suggestions(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/reports")
    ResponseEntity<String> reports(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(AdminView.reports(sessions.view(session), snapshot(session), query));
    }

    @GetMapping("/settings")
    ResponseEntity<String> settings(@RequestAttribute("session") Session session) {
        return html(AccountView.settings(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/cards")
    ResponseEntity<String> cards(@RequestAttribute("session") Session session) {
        return html(CardView.validation(sessions.view(session), false, null));
    }

    @PostMapping("/cards")
    ResponseEntity<String> scanCard(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form) {
        Library.Account member = library.memberByCardCode(form.getOrDefault("code", ""));
        return html(CardView.validation(sessions.view(session), true, member));
    }

    @GetMapping("/verification")
    ResponseEntity<String> verification(@RequestAttribute("session") Session session) {
        return html(VerificationView.queue(sessions.view(session), snapshot(session).accounts()));
    }

    @GetMapping("/verification/review")
    ResponseEntity<String> reviewPage(@RequestAttribute("session") Session session, @RequestParam(name = "member", defaultValue = "") String member)
            throws IOException {
        Library.Account account = library.account(member);
        if (account == null || account.admin()) {
            return error(404, "Halaman tidak ditemukan.", "/admin");
        }
        Library.Verification details = library.verification(member);
        if (details == null) {
            return error(404, "Halaman tidak ditemukan.", "/admin");
        }
        return html(VerificationView.review(sessions.view(session), account, details));
    }

    @PostMapping("/books/save")
    ResponseEntity<String> saveBook(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/books", () -> {
            library.saveBook(form.getOrDefault("id", ""), form.getOrDefault("title", ""), form.getOrDefault("author", ""),
                    form.getOrDefault("genre", ""), Integer.parseInt(form.getOrDefault("stock", "")), form.get("description"));
            return "Buku berhasil disimpan.";
        });
    }

    @PostMapping("/books/archive")
    ResponseEntity<String> archiveBook(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/books", () -> {
            library.archiveBook(form.getOrDefault("id", ""));
            return "Buku berhasil diarsipkan.";
        });
    }

    @PostMapping("/loans/borrow")
    ResponseEntity<String> borrow(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/loans", () -> {
            library.borrow(form.getOrDefault("member", ""), form.getOrDefault("id", ""));
            return "Peminjaman dicatat.";
        });
    }

    @PostMapping("/loans/confirm")
    ResponseEntity<String> confirmRequest(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return confirmReturn(session, form, false, "/admin/loans");
    }

    @PostMapping("/returns/confirm")
    ResponseEntity<String> confirmInPerson(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return confirmReturn(session, form, true, "/admin/returns");
    }

    @PostMapping("/categories/save")
    ResponseEntity<String> saveCategory(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return saveCategory(session, form, false);
    }

    @PostMapping("/categories/remove")
    ResponseEntity<String> removeCategory(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return saveCategory(session, form, true);
    }

    @PostMapping("/members/save")
    ResponseEntity<String> saveMember(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return saveAccount(session, form, false, "/admin/members");
    }

    @PostMapping("/staff/save")
    ResponseEntity<String> saveStaff(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return saveAccount(session, form, true, "/admin/staff");
    }

    @PostMapping("/verification/review")
    ResponseEntity<String> review(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/verification", () -> {
            boolean approved = switch (form.getOrDefault("decision", "")) {
                case "approve" -> true;
                case "reject" -> false;
                default -> throw new Library.Rule("Pilih keputusan verifikasi.");
            };
            library.reviewVerification(session.user().key(), form.getOrDefault("id", ""), form.getOrDefault("requestId", ""), approved);
            return approved ? "Verifikasi disetujui. Anggota dapat meminjam buku."
                    : "Verifikasi ditolak. Anggota dapat mengajukan ulang.";
        });
    }

    @PostMapping("/fines/pay")
    ResponseEntity<String> payFine(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/fines", () -> {
            library.payFine(session.user().key(), form.getOrDefault("id", ""));
            return "Pembayaran denda dikonfirmasi.";
        });
    }

    @PostMapping("/suggestions/review")
    ResponseEntity<String> reviewSuggestion(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/suggestions", () -> {
            library.review(session.user().key(), form.getOrDefault("id", ""), form.getOrDefault("decision", ""));
            return "Status usulan diperbarui.";
        });
    }

    @PostMapping("/settings/save")
    ResponseEntity<String> saveProfile(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/settings", () -> {
            library.saveProfile(session.user().key(), form.getOrDefault("name", ""), form.getOrDefault("email", ""));
            return "Profil diperbarui.";
        });
    }

    @PostMapping("/settings/password")
    ResponseEntity<String> changePassword(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/settings", () -> {
            library.changePassword(session.user().key(), form.getOrDefault("current", ""), FormFields.confirmedPassword(form));
            return "Kata sandi diperbarui.";
        });
    }

    @PostMapping("/settings/rules")
    ResponseEntity<String> saveRules(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/admin/settings", () -> {
            library.saveRules(Integer.parseInt(form.getOrDefault("days", "")), Integer.parseInt(form.getOrDefault("rate", "")));
            return "Aturan peminjaman dan denda disimpan.";
        });
    }

    private ResponseEntity<String> confirmReturn(Session session, Map<String, String> form, boolean inPerson, String next)
            throws IOException {
        return submit(sessions, session, next, () -> {
            library.confirmReturn(session.user().key(), form.getOrDefault("id", ""), inPerson);
            return "Pengembalian dikonfirmasi. Stok tersedia sudah diperbarui.";
        });
    }

    private ResponseEntity<String> saveCategory(Session session, Map<String, String> form, boolean remove) throws IOException {
        return submit(sessions, session, "/admin/categories", () -> {
            library.saveGenre(form.getOrDefault("id", ""), form.getOrDefault("name", ""), remove);
            return "Data kategori diperbarui.";
        });
    }

    private ResponseEntity<String> saveAccount(Session session, Map<String, String> form, boolean staff, String next)
            throws IOException {
        return submit(sessions, session, next, () -> {
            boolean enabled = staff && form.containsKey("account_status")
                    ? staffStatus(form.get("account_status")) : form.containsKey("enabled");
            library.saveAccount(session.user().key(), form.getOrDefault("id", ""), staff, form.getOrDefault("number", ""),
                    form.getOrDefault("name", ""), form.getOrDefault("email", ""), form.getOrDefault("password", ""), enabled);
            return "Data akun disimpan.";
        });
    }

    private static boolean staffStatus(String value) {
        return switch (value) {
            case "active" -> true;
            case "inactive" -> false;
            default -> throw new Library.Rule("Pilih status akun petugas.");
        };
    }

    private Library.Snapshot snapshot(Session session) {
        return library.snapshot(session.user().key());
    }
}
