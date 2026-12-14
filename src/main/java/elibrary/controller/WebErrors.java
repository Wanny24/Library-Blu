package elibrary.controller;

import static elibrary.controller.Responses.*;

import elibrary.view.Layout;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
final class WebErrors {
    private static final Logger LOG = LoggerFactory.getLogger(WebErrors.class);

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<String> invalidRequest() {
        return error(400, "Permintaan tidak valid.", "/");
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    ResponseEntity<String> notFound() {
        return error(404, "Halaman tidak ditemukan.", "/");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<String> methodNotAllowed(HttpRequestMethodNotSupportedException exception) {
        return ResponseEntity.status(405).headers(exception.getHeaders()).contentType(HTML)
                .body(Layout.error("Metode permintaan tidak didukung.", "/"));
    }

    @ExceptionHandler(IOException.class)
    ResponseEntity<String> ioFailure(IOException exception) {
        LOG.error("Permintaan tidak dapat diselesaikan.", exception);
        return error(500, "Terjadi kesalahan. Silakan coba lagi.", "/");
    }
}
