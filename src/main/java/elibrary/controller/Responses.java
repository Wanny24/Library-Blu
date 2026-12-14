package elibrary.controller;

import elibrary.controller.Sessions.Session;
import elibrary.model.Library;
import elibrary.view.Layout;
import elibrary.view.ViewContext.Notice;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class Responses {
    static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

    @FunctionalInterface
    interface Action {
        String run() throws IOException;
    }

    private Responses() {}

    static ResponseEntity<String> html(String page) {
        return html(200, page);
    }

    static ResponseEntity<String> html(int status, String page) {
        return ResponseEntity.status(status).contentType(HTML).body(page);
    }

    static ResponseEntity<String> error(int status, String message, String back) {
        return html(status, Layout.error(message, back));
    }

    static ResponseEntity<String> redirect(String path) {
        return ResponseEntity.status(303).location(URI.create(path)).build();
    }

    static String home(Library.Account user) {
        return user.admin() ? "/admin" : "/dashboard";
    }

    static ResponseEntity<String> invalidSession(Session session) {
        return error(403, "Sesi formulir tidak valid. Buka kembali halaman dan coba lagi.", home(session.user()));
    }

    static ResponseEntity<String> submit(Sessions sessions, Session session, String target, Action action) throws IOException {
        Notice notice;
        try {
            notice = new Notice(action.run(), false);
        } catch (Library.Rule e) {
            notice = new Notice(e.getMessage(), true);
        } catch (NumberFormatException e) {
            notice = new Notice("Masukkan angka yang valid.", true);
        }
        sessions.flash(session, notice);
        return redirect(target);
    }
}
