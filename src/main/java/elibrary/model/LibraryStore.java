package elibrary.model;

import elibrary.model.Library.Book;
import elibrary.model.Library.Loan;
import elibrary.model.Library.Status;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

final class LibraryStore {
    record State(Map<String, Book> books, Map<String, Loan> loans, Properties settings) {}

    private final Path file;

    LibraryStore(Path file) throws IOException {
        this.file = file.toAbsolutePath();
        Files.createDirectories(this.file.getParent());
    }

    State load() throws IOException {
        if (!Files.exists(file)) {
            return null;
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        Properties settings = new Properties();
        Map<String, Book> books = new LinkedHashMap<>();
        Map<String, Loan> loans = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("setting.")) {
                settings.setProperty(key.substring("setting.".length()), properties.getProperty(key));
            }
        }
        for (String id : ids(properties, "books")) {
            String key = "book." + id + ".";
            String title = properties.getProperty(key + "title");
            String author = properties.getProperty(key + "author");
            books.put(id, new Book(id, title, author,
                    properties.getProperty(key + "genre"), Integer.parseInt(properties.getProperty(key + "stock")),
                    Integer.parseInt(properties.getProperty(key + "artwork")),
                    Boolean.parseBoolean(properties.getProperty(key + "archived")),
                    properties.getProperty(key + "description", BookDescriptions.forBook(title, author))));
        }
        for (String id : ids(properties, "loans")) {
            String key = "loan." + id + ".";
            loans.put(id, new Loan(id, properties.getProperty(key + "book"), properties.getProperty(key + "member"),
                    LocalDate.parse(properties.getProperty(key + "start")), LocalDate.parse(properties.getProperty(key + "due")),
                    Status.valueOf(properties.getProperty(key + "status").toUpperCase(Locale.ROOT))));
        }
        return new State(books, loans, settings);
    }

    void save(Map<String, Book> nextBooks, Map<String, Loan> nextLoans, Properties nextSettings) throws IOException {
        Properties properties = new Properties();
        nextSettings.forEach((key, value) -> properties.put("setting." + key, value));
        properties.setProperty("books", String.join(",", nextBooks.keySet()));
        properties.setProperty("loans", String.join(",", nextLoans.keySet()));
        for (Book book : nextBooks.values()) {
            String key = "book." + book.id() + ".";
            properties.setProperty(key + "title", book.title());
            properties.setProperty(key + "author", book.author());
            properties.setProperty(key + "genre", book.genre());
            properties.setProperty(key + "description", book.description());
            properties.setProperty(key + "stock", Integer.toString(book.stock()));
            properties.setProperty(key + "artwork", Integer.toString(book.artwork()));
            properties.setProperty(key + "archived", Boolean.toString(book.archived()));
        }
        for (Loan loan : nextLoans.values()) {
            String key = "loan." + loan.id() + ".";
            properties.setProperty(key + "book", loan.bookId());
            properties.setProperty(key + "member", loan.member());
            properties.setProperty(key + "start", loan.start().toString());
            properties.setProperty(key + "due", loan.due().toString());
            properties.setProperty(key + "status", loan.status().name());
        }
        Path temporary = Files.createTempFile(file.getParent(), "library-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "E-Library Kampus");
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static List<String> ids(Properties properties, String name) {
        String value = properties.getProperty(name, "");
        return value.isEmpty() ? List.of() : List.of(value.split(","));
    }
}
