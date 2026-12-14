package elibrary.controller;

import static elibrary.controller.Responses.*;

import elibrary.controller.Sessions.Session;
import elibrary.model.Library;
import elibrary.view.AccountView;
import elibrary.view.ViewContext.Notice;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
final class AuthController {
    private final Library library;
    private final Sessions sessions;

    AuthController(Library library, Sessions sessions) {
        this.library = library;
        this.sessions = sessions;
    }

    @GetMapping({"/", "/login"})
    ResponseEntity<String> loginPage(HttpServletRequest request) {
        Session session = sessions.find(request);
        return session == null ? html(AccountView.login("", "student", "", library.demoEnabled())) : redirect(home(session.user()));
    }

    @PostMapping("/login")
    ResponseEntity<String> login(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!sameOriginForm(request)) {
            return error(403, "Formulir masuk harus dibuka dari E-Library Kampus.", "/login");
        }
        Map<String, String> form = FormFields.read(request);
        String identity = form.getOrDefault("email", "");
        String role = form.getOrDefault("role", "");
        Library.Account user = library.authenticate(identity, form.getOrDefault("password", ""), role);
        if (user == null) {
            return html(401, AccountView.login("ID, peran, atau kata sandi kurang tepat.", role, identity, library.demoEnabled()));
        }
        sessions.start(request, response, user, sessions.find(request), form.containsKey("remember"));
        return redirect(home(user));
    }

    @GetMapping("/register")
    ResponseEntity<String> registerPage(HttpServletRequest request) {
        Session session = sessions.find(request);
        return session == null ? html(AccountView.register("", "", "", "")) : redirect(home(session.user()));
    }

    @PostMapping("/register")
    ResponseEntity<String> register(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Session session = sessions.find(request);
        if (session != null) {
            return redirect(home(session.user()));
        }
        if (!sameOriginForm(request)) {
            return error(403, "Formulir pendaftaran harus dibuka dari E-Library Kampus.", "/register");
        }

        Map<String, String> fields = FormFields.read(request);
        String number = fields.getOrDefault("number", "");
        String name = fields.getOrDefault("name", "");
        String email = fields.getOrDefault("email", "");
        String password = fields.getOrDefault("password", "");
        if (!password.equals(fields.getOrDefault("confirmation", ""))) {
            return html(400, AccountView.register("Konfirmasi kata sandi belum cocok.", number, name, email));
        }

        Library.Account user;
        try {
            user = library.registerStudent(number, name, email, password);
        } catch (Library.Rule e) {
            return html(400, AccountView.register(e.getMessage(), number, name, email));
        }
        Session created = sessions.start(request, response, user, null, false);
        sessions.flash(created, new Notice("Pendaftaran berhasil. QR Anda tersedia di menu Kartu Anggota.", false));
        return redirect(home(user));
    }

    @PostMapping("/logout")
    ResponseEntity<String> logout(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Session session = sessions.find(request);
        if (session == null) {
            return redirect("/login");
        }
        if (!session.token().equals(FormFields.read(request).get("csrf"))) {
            return invalidSession(session);
        }
        sessions.logout(request, response, session);
        return redirect("/login");
    }

    private static boolean sameOriginForm(HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        if (site != null && !site.equals("same-origin") && !site.equals("none")) {
            return false;
        }
        String origin = request.getHeader("Origin");
        if (origin == null) {
            return true;
        }
        URI url = URI.create(request.getRequestURL().toString());
        return origin.equalsIgnoreCase(url.getScheme() + "://" + url.getRawAuthority());
    }
}
