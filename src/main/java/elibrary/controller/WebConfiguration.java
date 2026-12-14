package elibrary.controller;

import static elibrary.controller.Responses.*;

import elibrary.controller.Sessions.Session;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
class WebConfiguration implements WebMvcConfigurer {
    private final Sessions sessions;

    WebConfiguration(Sessions sessions) {
        this.sessions = sessions;
    }

    @Bean
    Filter responseHeaders() {
        return (request, response, chain) -> {
            HttpServletResponse http = (HttpServletResponse) response;
            http.setHeader("X-Content-Type-Options", "nosniff");
            http.setHeader("Cache-Control", "no-store");
            http.setHeader("Content-Security-Policy",
                    "default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
            chain.doFilter(request, response);
        };
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LibraryAccess());
    }

    private final class LibraryAccess implements HandlerInterceptor {
        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
            if (!(handler instanceof HandlerMethod method)) {
                return true;
            }
            boolean admin = method.getBeanType() == AdminController.class;
            if (!admin && method.getBeanType() != MemberController.class) {
                return true;
            }

            Session session = sessions.find(request);
            if (session == null) {
                return reject(response, redirect("/login"));
            }
            if (admin != session.user().admin()) {
                return reject(response, error(403, "Halaman ini tidak tersedia untuk akun Anda.", home(session.user())));
            }
            if (request.getMethod().equals("POST")) {
                Map<String, String> form = FormFields.read(request);
                if (!session.token().equals(form.get("csrf"))) {
                    return reject(response, invalidSession(session));
                }
                request.setAttribute("form", form);
            }
            request.setAttribute("session", session);
            return true;
        }

        private static boolean reject(HttpServletResponse response, ResponseEntity<String> result) throws IOException {
            response.setStatus(result.getStatusCode().value());
            result.getHeaders().forEach((name, values) -> values.forEach(value -> response.addHeader(name, value)));
            if (result.getBody() != null) {
                response.getWriter().write(result.getBody());
            }
            return false;
        }
    }
}
