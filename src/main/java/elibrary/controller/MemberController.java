package elibrary.controller;

import static elibrary.controller.Responses.html;
import static elibrary.controller.Responses.submit;

import elibrary.controller.Sessions.Session;
import elibrary.model.Library;
import elibrary.view.AccountView;
import elibrary.view.CardView;
import elibrary.view.CirculationView;
import elibrary.view.MemberView;
import elibrary.view.VerificationView;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
final class MemberController {
    private final Library library;
    private final Sessions sessions;

    MemberController(Library library, Sessions sessions) {
        this.library = library;
        this.sessions = sessions;
    }

    @GetMapping("/dashboard")
    ResponseEntity<String> dashboard(@RequestAttribute("session") Session session) {
        return html(MemberView.dashboardPage(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/catalog")
    ResponseEntity<String> catalog(@RequestAttribute("session") Session session, @RequestParam Map<String, String> query) {
        return html(MemberView.catalog(sessions.view(session), snapshot(session), query));
    }

    @GetMapping("/loans")
    ResponseEntity<String> loans(@RequestAttribute("session") Session session) {
        return html(CirculationView.memberLoans(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/history")
    ResponseEntity<String> history(@RequestAttribute("session") Session session) {
        return html(CirculationView.history(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/fines")
    ResponseEntity<String> fines(@RequestAttribute("session") Session session) {
        return html(CirculationView.fines(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/suggestions")
    ResponseEntity<String> suggestions(@RequestAttribute("session") Session session) {
        return html(CirculationView.suggestions(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/profile")
    ResponseEntity<String> profile(@RequestAttribute("session") Session session) {
        return html(AccountView.settings(sessions.view(session), snapshot(session)));
    }

    @GetMapping("/profile/card")
    ResponseEntity<String> card(@RequestAttribute("session") Session session) {
        return html(CardView.memberCard(sessions.view(session), library.memberCardCode(session.user().key())));
    }

    @GetMapping("/profile/verification")
    ResponseEntity<String> verification(@RequestAttribute("session") Session session) {
        return html(VerificationView.member(sessions.view(session)));
    }

    @PostMapping("/loans/borrow")
    ResponseEntity<String> borrow(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        String next = "/dashboard".equals(form.get("source")) ? "/dashboard#koleksi" : "/catalog";
        return submit(sessions, session, next, () -> {
            library.borrow(session.user().key(), form.getOrDefault("id", ""));
            return "Buku berhasil dipinjam. Lihat batas pengembalian di Peminjaman Saya.";
        });
    }

    @PostMapping("/loans/return")
    ResponseEntity<String> requestReturn(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/loans", () -> {
            library.requestReturn(session.user().key(), form.getOrDefault("id", ""));
            return "Pengajuan dikirim. Serahkan buku kepada petugas untuk dikonfirmasi.";
        });
    }

    @PostMapping("/saved")
    ResponseEntity<String> saveBook(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        String next = "/dashboard".equals(form.get("source")) ? "/dashboard"
                : "/catalog?q=" + URLEncoder.encode(form.getOrDefault("q", ""), StandardCharsets.UTF_8)
                        + "&genre=" + URLEncoder.encode(form.getOrDefault("genre", ""), StandardCharsets.UTF_8);
        return submit(sessions, session, next, () -> {
            library.toggleSaved(session.user().key(), form.getOrDefault("id", ""));
            return "Daftar buku tersimpan diperbarui.";
        });
    }

    @PostMapping("/suggestions/send")
    ResponseEntity<String> suggest(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/suggestions", () -> {
            library.suggest(session.user().key(), form.getOrDefault("title", ""),
                    form.getOrDefault("author", ""), form.getOrDefault("reason", ""));
            return "Usulan buku dikirim.";
        });
    }

    @PostMapping("/profile/save")
    ResponseEntity<String> saveProfile(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/profile", () -> {
            library.saveProfile(session.user().key(), form.getOrDefault("name", ""), form.getOrDefault("email", ""));
            return "Profil diperbarui.";
        });
    }

    @PostMapping("/profile/password")
    ResponseEntity<String> changePassword(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/profile", () -> {
            library.changePassword(session.user().key(), form.getOrDefault("current", ""), FormFields.confirmedPassword(form));
            return "Kata sandi diperbarui.";
        });
    }

    @PostMapping("/profile/verification/submit")
    ResponseEntity<String> submitVerification(@RequestAttribute("session") Session session, @RequestAttribute("form") Map<String, String> form)
            throws IOException {
        return submit(sessions, session, "/profile/verification", () -> {
            library.submitVerification(session.user().key(), form.getOrDefault("nik", ""),
                    form.getOrDefault("address", ""), form.getOrDefault("contactName", ""), form.getOrDefault("contactPhone", ""));
            return "Data dikirim. Petugas akan memeriksa pengajuan Anda.";
        });
    }

    private Library.Snapshot snapshot(Session session) {
        return library.snapshot(session.user().key());
    }
}
