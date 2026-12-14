package elibrary.controller;

import elibrary.model.Library;
import elibrary.view.ViewContext;
import elibrary.view.ViewContext.Notice;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
final class Sessions {
    private static final Duration SESSION_LIMIT = Duration.ofHours(8);
    private static final Duration REMEMBER_LIMIT = Duration.ofDays(7);
    private static final String COOKIE = "RUANGBACA";

    record Session(String token, Library.Account user) {}
    private record StoredSession(String account, Instant expires) {}

    private final Library library;
    private final Map<String, StoredSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, Notice> notices = new ConcurrentHashMap<>();

    Sessions(Library library) {
        this.library = library;
    }

    Session find(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie entry : cookies) {
            if (!entry.getName().equals(COOKIE)) {
                continue;
            }
            String token = entry.getValue();
            StoredSession stored = sessions.get(token);
            if (stored != null && stored.expires().isAfter(Instant.now())) {
                Library.Account account = library.account(stored.account());
                if (account != null && account.enabled()) {
                    return new Session(token, account);
                }
            }
            end(token);
        }
        return null;
    }

    Session start(HttpServletRequest request, HttpServletResponse response, Library.Account user,
            Session previous, boolean remember) {
        if (previous != null) {
            end(previous.token());
        }
        Instant now = Instant.now();
        sessions.forEach((token, stored) -> {
            if (!stored.expires().isAfter(now)) {
                end(token);
            }
        });

        Duration limit = remember ? REMEMBER_LIMIT : SESSION_LIMIT;
        String token = UUID.randomUUID().toString();
        sessions.put(token, new StoredSession(user.key(), now.plus(limit)));
        addCookie(request, response, token, remember ? limit : Duration.ofSeconds(-1));
        return new Session(token, user);
    }

    void logout(HttpServletRequest request, HttpServletResponse response, Session session) {
        end(session.token());
        addCookie(request, response, "", Duration.ZERO);
    }

    void flash(Session session, Notice notice) {
        notices.put(session.token(), notice);
    }

    ViewContext view(Session session) {
        return new ViewContext(session.user(), session.token(), notices.remove(session.token()));
    }

    private void end(String token) {
        sessions.remove(token);
        notices.remove(token);
    }

    private static void addCookie(HttpServletRequest request, HttpServletResponse response, String token, Duration age) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE, token)
                .path("/").httpOnly(true).secure(request.isSecure()).sameSite("Strict").maxAge(age).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
