package elibrary.model;

import static elibrary.model.LibraryStore.ids;

import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class Library {
    private static final String ADMIN_EMAIL = "admin@ruangbaca.id";
    private static final String MEMBER_EMAIL = "anggota@ruangbaca.id";
    private static final List<String> GENRES = List.of("Fiksi", "Nonfiksi", "Pengembangan Diri", "Sains");
    private static final int LOAN_DAYS = 7;
    private static final Pattern CARD_CODE = Pattern.compile("ELK-[a-f0-9]{32}", Pattern.CASE_INSENSITIVE);

    public static final String ADMIN_PASSWORD = "admin123";
    public static final String MEMBER_PASSWORD = "baca123";
    public static final String MEMBER_NUMBER = "2022010010";
    public static final String ADMIN_NUMBER = "ADM001";

    public enum VerificationStatus { UNVERIFIED, PENDING, VERIFIED, REJECTED }

    public record Account(String key, String number, String name, String email, boolean admin, boolean enabled,
            VerificationStatus verificationStatus) {
        public boolean canBorrow() {
            return !admin && enabled && verificationStatus == VerificationStatus.VERIFIED;
        }
    }

    public record Verification(String requestId, String nik, String address, String contactName, String contactPhone) {}
    public record Suggestion(String id, String member, String title, String author, String reason, LocalDate date, String status) {}
    public record Fine(Loan loan, long days, long amount, boolean paid) {}

    public enum Status { ACTIVE, REQUESTED, RETURNED }

    public record Book(String id, String title, String author, String genre, int stock, int artwork, boolean archived,
            String description) {
        Book(String id, String title, String author, String genre, int stock, int artwork, boolean archived) {
            this(id, title, author, genre, stock, artwork, archived, BookDescriptions.forBook(title, author));
        }
    }

    public record Inventory(long total, long available, long borrowed) {}
    public record Loan(String id, String bookId, String member, LocalDate start, LocalDate due, Status status) {
        public boolean overdueOn(LocalDate date) {
            return status != Status.RETURNED && due.isBefore(date);
        }

        Loan withStatus(Status value) {
            return new Loan(id, bookId, member, start, due, value);
        }
    }

    public record Snapshot(List<Book> books, List<Loan> loans, List<String> genres, List<Account> accounts,
            List<Suggestion> suggestions, List<Fine> fines, List<String> saved, int loanDays, int fineRate,
            Map<String, LocalDate> returnDates) {
        private int checkedOut(String bookId) {
            return Math.toIntExact(loans.stream()
                    .filter(loan -> loan.bookId().equals(bookId) && loan.status() != Status.RETURNED).count());
        }

        public int available(Book book) {
            return book.stock() - checkedOut(book.id());
        }

        public Inventory inventory(Book book) {
            int borrowed = checkedOut(book.id());
            return new Inventory(book.stock(), book.stock() - borrowed, borrowed);
        }

        public Inventory catalogInventory() {
            Set<String> activeBooks = new HashSet<>();
            long total = 0;
            for (Book book : books) {
                if (!book.archived()) {
                    activeBooks.add(book.id());
                    total += book.stock();
                }
            }
            long borrowed = loans.stream()
                    .filter(loan -> loan.status() != Status.RETURNED && activeBooks.contains(loan.bookId()))
                    .count();
            return new Inventory(total, total - borrowed, borrowed);
        }

        public List<Loan> loansFor(String member) {
            return loans.stream().filter(loan -> loan.member().equals(member)).toList();
        }

        public String memberNumber(String id) {
            return accounts.stream().filter(account -> account.key().equals(id))
                    .map(Account::number).findFirst().orElse(id);
        }

        public Book book(String id) {
            return books.stream().filter(book -> book.id().equals(id)).findFirst().orElseThrow();
        }
    }

    public static final class Rule extends RuntimeException {
        public Rule(String message) {
            super(message);
        }
    }

    private final LibraryStore store;
    private final VerificationVault verificationVault;
    private final boolean demoEnabled;
    private Map<String, Book> books = new LinkedHashMap<>();
    private Map<String, Loan> loans = new LinkedHashMap<>();
    private Properties settings = new Properties();

    public Library(Path file) throws IOException {
        this(file, true, "");
    }

    public Library(Path file, boolean demoEnabled, String adminPassword) throws IOException {
        store = new LibraryStore(file);
        verificationVault = new VerificationVault(file);
        this.demoEnabled = demoEnabled;
        LibraryStore.State stored = store.load();
        if (stored != null) {
            books = stored.books();
            loans = stored.loans();
            settings = stored.settings();
        } else {
            seed("1", "Laskar Pelangi", "Andrea Hirata", "Fiksi", 5);
            seed("2", "Laut Bercerita", "Leila S. Chudori", "Fiksi", 4);
            seed("3", "Bumi Manusia", "Pramoedya Ananta Toer", "Fiksi", 3);
            seed("4", "Filosofi Teras", "Henry Manampiring", "Pengembangan Diri", 6);
            seed("5", "Atomic Habits", "James Clear", "Pengembangan Diri", 4);
            seed("6", "Kosmos", "Carl Sagan", "Sains", 2);
            seed("7", "Sapiens", "Yuval Noah Harari", "Nonfiksi", 3);
            seed("8", "Ikigai", "Héctor García & Francesc Miralles", "Nonfiksi", 3);
        }
        if (!settings.containsKey("campus.catalog")) {
            Map<String, Book> next = new LinkedHashMap<>(books);
            addCampusBook(next, "clean-code", "Clean Code", "Robert C. Martin", 3, 10);
            addCampusBook(next, "algoritma", "Algoritma dan Struktur Data", "Rinaldi Munir", 6, 11);
            addCampusBook(next, "basis-data", "Basis Data", "Abdul Kadir", 4, 12);
            addCampusBook(next, "dasar-pemrograman", "Dasar Pemrograman", "Budi Raharjo", 5, 13);
            addCampusBook(next, "sistem-basis-data", "Sistem Basis Data", "Kusrini", 5, 14);
            Properties updated = copySettings();
            updated.setProperty("campus.catalog", "true");
            if (!genres().contains("Teknologi") && genres().equals(GENRES)) {
                updated.setProperty("genres", String.join("\n", GENRES) + "\nTeknologi");
            }
            commit(next, loans, updated);
        }
        provisionAdminPassword(adminPassword);
        issueExistingMemberCards();
    }

    public boolean demoEnabled() {
        return demoEnabled;
    }

    private void provisionAdminPassword(String password) throws IOException {
        String key = "account." + ADMIN_EMAIL + ".";
        if (demoEnabled || (settings.containsKey(key + "hash") && !passwordMatches(ADMIN_EMAIL, ADMIN_PASSWORD))) {
            return;
        }
        if (password.isBlank() || password.length() < 12 || password.length() > 100) {
            throw new IllegalStateException("Set ELIBRARY_ADMIN_PASSWORD to a password of 12 to 100 characters.");
        }
        Properties updated = copySettings();
        writePassword(updated, key, password);
        commit(books, loans, updated);
    }

    private void issueExistingMemberCards() throws IOException {
        Properties updated = copySettings();
        for (Account account : accounts()) {
            String key = cardKey(account.key());
            if (!account.admin() && !updated.containsKey(key)) {
                updated.setProperty(key, newCardCode(updated));
            }
        }
        if (!updated.equals(settings)) {
            commit(books, loans, updated);
        }
    }

    private void addCampusBook(Map<String, Book> next, String id, String title, String author, int stock, int artwork) {
        if (books.values().stream().noneMatch(book -> book.title().equalsIgnoreCase(title))) {
            String genre = genres().equals(GENRES) ? "Teknologi" : genres().getFirst();
            next.put(id, new Book(id, title, author, genre, stock, artwork, false));
        }
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Jakarta"));
    }

    public synchronized Snapshot snapshot(String member) {
        List<Loan> ordered = List.copyOf(loans.values()).reversed();
        Map<String, LocalDate> returnDates = new LinkedHashMap<>();
        for (Loan loan : ordered) {
            String date = settings.getProperty("returned." + loan.id());
            if (date != null) {
                returnDates.put(loan.id(), LocalDate.parse(date));
            }
        }
        List<Fine> fines = ordered.stream().map(loan -> fine(loan, returnDates.get(loan.id())))
                .filter(fine -> fine.amount() > 0).toList();
        return new Snapshot(List.copyOf(books.values()), ordered, genres(), accounts(),
                ids(settings, "suggestions").reversed().stream().map(this::suggestion).toList(), fines,
                ids(settings, "saved." + member), loanDays(), fineRate(), Map.copyOf(returnDates));
    }

    private int checkedOut(String id) {
        return (int) loans.values().stream()
                .filter(loan -> loan.bookId().equals(id) && loan.status() != Status.RETURNED).count();
    }

    private List<String> genres() {
        String value = settings.getProperty("genres");
        return value == null ? GENRES : List.of(value.split("\n"));
    }

    private int loanDays() {
        return Integer.parseInt(settings.getProperty("rule.loanDays", Integer.toString(LOAN_DAYS)));
    }

    private int fineRate() {
        return Integer.parseInt(settings.getProperty("rule.fineRate", "1000"));
    }

    private Fine fine(Loan loan, LocalDate returned) {
        LocalDate end = loan.status() == Status.RETURNED ? (returned == null ? loan.due() : returned) : today();
        long days = Math.max(0, ChronoUnit.DAYS.between(loan.due(), end));
        int rate = Integer.parseInt(settings.getProperty("rate." + loan.id(), Integer.toString(fineRate())));
        return new Fine(loan, days, days * rate, settings.containsKey("paid." + loan.id()));
    }

    public synchronized void payFine(String id) throws IOException {
        Loan loan = loans.get(id);
        if (loan == null || loan.status() != Status.RETURNED) {
            throw new Rule("Konfirmasi pengembalian buku sebelum mencatat pembayaran.");
        }
        String date = settings.getProperty("returned." + id);
        if (date == null || fine(loan, LocalDate.parse(date)).amount() == 0 || settings.containsKey("paid." + id)) {
            throw new Rule("Denda belum dibayar tidak ditemukan.");
        }
        update("paid." + id, today().toString());
    }

    public synchronized void saveRules(int days, int rate) throws IOException {
        if (days < 1 || days > 90 || rate < 0 || rate > 1_000_000) {
            throw new Rule("Periksa rentang durasi dan tarif denda.");
        }
        Properties next = copySettings();
        next.setProperty("rule.loanDays", Integer.toString(days));
        next.setProperty("rule.fineRate", Integer.toString(rate));
        for (Loan loan : loans.values()) {
            next.putIfAbsent("rate." + loan.id(), Integer.toString(fineRate()));
        }
        commit(books, loans, next);
    }

    public synchronized void saveGenre(String previous, String name, boolean remove) throws IOException {
        List<String> genres = new ArrayList<>(genres());
        if (!previous.isEmpty() && !genres.contains(previous)) {
            throw new Rule("Kategori tidak ditemukan.");
        }
        Map<String, Book> nextBooks = new LinkedHashMap<>(books);
        if (remove) {
            if (previous.isEmpty() || genres.size() == 1 || books.values().stream().anyMatch(book -> book.genre().equals(previous))) {
                throw new Rule("Kategori yang masih digunakan atau kategori terakhir tidak bisa dihapus.");
            }
            genres.remove(previous);
        } else {
            if (name.isBlank() || name.length() > 45 || name.chars().anyMatch(Character::isISOControl)
                    || genres.stream().anyMatch(genre -> !genre.equals(previous) && genre.equalsIgnoreCase(name))) {
                throw new Rule("Masukkan nama kategori yang valid dan belum digunakan.");
            }
            if (previous.isEmpty()) {
                genres.add(name);
            } else {
                genres.set(genres.indexOf(previous), name);
                nextBooks.replaceAll((id, book) -> book.genre().equals(previous)
                        ? new Book(id, book.title(), book.author(), name, book.stock(), book.artwork(),
                                book.archived(), book.description()) : book);
            }
        }
        Properties next = copySettings();
        next.setProperty("genres", String.join("\n", genres));
        commit(nextBooks, loans, next);
    }

    public synchronized void toggleSaved(String account, String id) throws IOException {
        activeBook(id);
        String key = "saved." + account;
        List<String> saved = new ArrayList<>(ids(settings, key));
        if (!saved.remove(id)) {
            saved.add(id);
        }
        update(key, String.join(",", saved));
    }

    private Suggestion suggestion(String id) {
        String key = "suggestion." + id + ".";
        return new Suggestion(id, settings.getProperty(key + "member"), settings.getProperty(key + "title"),
                settings.getProperty(key + "author"), settings.getProperty(key + "reason"),
                LocalDate.parse(settings.getProperty(key + "date")), settings.getProperty(key + "status"));
    }

    public synchronized void suggest(String member, String title, String author, String reason) throws IOException {
        if (title.isBlank() || author.isBlank() || title.length() > 120 || author.length() > 100 || reason.length() > 500) {
            throw new Rule("Isi judul dan penulis dengan benar.");
        }
        String id = UUID.randomUUID().toString();
        String key = "suggestion." + id + ".";
        List<String> ids = new ArrayList<>(ids(settings, "suggestions"));
        ids.add(id);
        Properties next = copySettings();
        next.setProperty("suggestions", String.join(",", ids));
        next.setProperty(key + "member", member);
        next.setProperty(key + "title", title);
        next.setProperty(key + "author", author);
        next.setProperty(key + "reason", reason);
        next.setProperty(key + "date", today().toString());
        next.setProperty(key + "status", "Menunggu");
        commit(books, loans, next);
    }

    public synchronized void review(String id, String decision) throws IOException {
        String key = "suggestion." + id + ".status";
        if (!"Menunggu".equals(settings.getProperty(key)) || !List.of("Disetujui", "Ditolak").contains(decision)) {
            throw new Rule("Usulan ini sudah ditinjau atau tidak tersedia.");
        }
        update(key, decision);
    }

    private List<Account> accounts() {
        List<Account> entries = new ArrayList<>();
        entries.add(account(ADMIN_EMAIL));
        entries.add(account(MEMBER_EMAIL));
        ids(settings, "accounts").forEach(id -> entries.add(account(id)));
        return entries;
    }

    public synchronized Account account(String id) {
        String key = "account." + id + ".";
        boolean admin = id.equals(ADMIN_EMAIL);
        boolean demo = admin || id.equals(MEMBER_EMAIL);
        String number = settings.getProperty(key + "number", demo ? (admin ? ADMIN_NUMBER : MEMBER_NUMBER) : "");
        if (number.isEmpty()) {
            return null;
        }
        return new Account(id, number, settings.getProperty(key + "name", admin ? "Admin" : "Wanny"),
                settings.getProperty(key + "email", id), Boolean.parseBoolean(settings.getProperty(key + "admin", Boolean.toString(admin))),
                Boolean.parseBoolean(settings.getProperty(key + "enabled", "true")), verificationStatus(id));
    }

    private static String verificationKey(String member) {
        return "verification." + member + ".";
    }

    private VerificationStatus verificationStatus(String member) {
        return VerificationStatus.valueOf(
                settings.getProperty(verificationKey(member) + "status", VerificationStatus.UNVERIFIED.name()));
    }

    public synchronized Verification verification(String member) throws IOException {
        String key = verificationKey(member);
        String payload = settings.getProperty(key + "payload");
        return payload == null ? null : verificationVault.decrypt(member, settings.getProperty(key + "request"), payload);
    }

    public synchronized void submitVerification(String member, String nik, String address, String contactName,
            String contactPhone) throws IOException {
        Account account = account(member);
        if (account == null || account.admin() || !account.enabled()) {
            throw new Rule("Pengajuan hanya tersedia untuk mahasiswa aktif.");
        }
        if (account.verificationStatus() == VerificationStatus.PENDING || account.canBorrow()) {
            throw new Rule("Pengajuan sudah menunggu pemeriksaan atau telah disetujui.");
        }
        if (!nik.matches("[0-9]{16}")) {
            throw new Rule("Masukkan NIK yang terdiri dari 16 digit angka.");
        }
        if (address.isBlank() || address.length() > 500 || contactName.isBlank() || contactName.length() > 100) {
            throw new Rule("Isi alamat tempat tinggal dan nama kontak darurat dengan benar.");
        }
        String phone = contactPhone.replaceAll("[() -]", "");
        if (contactPhone.length() > 30 || !phone.matches("\\+?[0-9]{8,15}")) {
            throw new Rule("Masukkan nomor telepon kontak darurat yang valid.");
        }
        String requestId = UUID.randomUUID().toString();
        boolean firstVerification = settings.stringPropertyNames().stream()
                .noneMatch(name -> name.startsWith("verification.") && name.endsWith(".payload"));
        Verification details = new Verification(requestId, nik, address, contactName, phone);
        String key = verificationKey(member);
        Properties next = copySettings();
        next.setProperty(key + "request", requestId);
        next.setProperty(key + "payload", verificationVault.encrypt(member, details, firstVerification));
        next.setProperty(key + "status", VerificationStatus.PENDING.name());
        commit(books, loans, next);
    }

    public synchronized void reviewVerification(String member, String requestId, boolean approve) throws IOException {
        Account account = account(member);
        String key = verificationKey(member);
        if (account == null || account.admin() || account.verificationStatus() != VerificationStatus.PENDING
                || !requestId.equals(settings.getProperty(key + "request"))) {
            throw new Rule("Pengajuan sudah berubah atau tidak tersedia untuk diperiksa.");
        }
        if (approve) {
            Verification candidate = verification(member);
            if (candidate == null) {
                throw new Rule("Data pengajuan tidak tersedia.");
            }
            for (Account other : accounts()) {
                if (other.verificationStatus() == VerificationStatus.VERIFIED) {
                    Verification existing = verification(other.key());
                    if (existing == null) {
                        throw new IOException("Data verifikasi anggota tidak lengkap.");
                    }
                    if (candidate.nik().equals(existing.nik())) {
                        throw new Rule("NIK sudah digunakan oleh akun terverifikasi lain.");
                    }
                }
            }
        }
        update(key + "status", (approve ? VerificationStatus.VERIFIED : VerificationStatus.REJECTED).name());
    }

    public synchronized Account authenticate(String identity, String password, String role) {
        return accounts().stream().filter(Account::enabled)
                .filter(account -> role.isEmpty() || role.equals(account.admin() ? "staff" : "student"))
                .filter(account -> account.number().equalsIgnoreCase(identity) || account.email().equalsIgnoreCase(identity)
                        || (isDemo(account.key()) && account.key().equalsIgnoreCase(identity)))
                .filter(account -> passwordMatches(account.key(), password)).findFirst().orElse(null);
    }

    public synchronized Account registerStudent(String number, String name, String email, String password) throws IOException {
        return persistAccount("", "", false, number, name, email, password, true);
    }

    public synchronized String memberCardCode(String member) {
        return settings.getProperty(cardKey(member), "");
    }

    public synchronized Account memberByCardCode(String code) {
        if (!CARD_CODE.matcher(code).matches()) {
            return null;
        }
        return accounts().stream()
                .filter(account -> !account.admin() && code.equalsIgnoreCase(settings.getProperty(cardKey(account.key()))))
                .findFirst().orElse(null);
    }

    private static String cardKey(String member) {
        return "account." + member + ".card";
    }

    private static String newCardCode(Properties settings) {
        String code;
        do {
            code = "ELK-" + UUID.randomUUID().toString().replace("-", "");
        } while (settings.containsValue(code));
        return code;
    }

    public synchronized void saveAccount(String actor, String id, boolean admin, String number, String name,
            String email, String password, boolean enabled) throws IOException {
        if (!admin && id.isBlank()) {
            throw new Rule("Akun mahasiswa hanya dapat dibuat melalui formulir pendaftaran.");
        }
        persistAccount(actor, id, admin, number, name, email, password, enabled);
    }

    private Account persistAccount(String actor, String id, boolean admin, String number, String name,
            String email, String password, boolean enabled) throws IOException {
        Account previous = id.isEmpty() ? null : account(id);
        if (!id.isEmpty() && (previous == null || previous.admin() != admin)) {
            throw new Rule("Akun tidak ditemukan.");
        }
        if (!number.matches("[a-zA-Z0-9-]{3,30}") || name.isBlank() || name.length() > 75
                || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || email.length() > 120
                || (!password.isEmpty() && !validPassword(password)) || (previous == null && password.isEmpty())) {
            throw new Rule("Isi identitas, nama, email, dan kata sandi dengan benar.");
        }
        if (previous != null && actor.equals(id) && !enabled) {
            throw new Rule("Akun yang sedang digunakan tidak bisa dinonaktifkan.");
        }
        if (accounts().stream().anyMatch(account -> !account.key().equals(id)
                && (account.number().equalsIgnoreCase(number) || account.email().equalsIgnoreCase(email)
                || (isDemo(account.key()) && account.key().equalsIgnoreCase(email))))) {
            throw new Rule("ID atau email sudah digunakan.");
        }
        String target = previous == null ? UUID.randomUUID().toString() : id;
        Properties next = copySettings();
        if (previous == null) {
            List<String> ids = new ArrayList<>(ids(settings, "accounts"));
            ids.add(target);
            next.setProperty("accounts", String.join(",", ids));
            if (!admin) {
                next.setProperty(cardKey(target), newCardCode(next));
            }
        }
        String key = "account." + target + ".";
        next.setProperty(key + "number", number);
        next.setProperty(key + "name", name);
        next.setProperty(key + "email", email);
        next.setProperty(key + "admin", Boolean.toString(admin));
        next.setProperty(key + "enabled", Boolean.toString(enabled));
        if (!password.isEmpty()) {
            writePassword(next, key, password);
        }
        commit(books, loans, next);
        return account(target);
    }

    public synchronized void saveProfile(String id, String name, String email) throws IOException {
        Account account = account(id);
        saveAccount(id, id, account.admin(), account.number(), name, email, "", account.enabled());
    }

    public synchronized void changePassword(String id, String current, String password) throws IOException {
        if (!passwordMatches(id, current)) {
            throw new Rule("Kata sandi saat ini kurang tepat.");
        }
        if (!validPassword(password)) {
            throw new Rule("Gunakan kata sandi antara 7 dan 100 karakter.");
        }
        Properties next = copySettings();
        writePassword(next, "account." + id + ".", password);
        commit(books, loans, next);
    }

    private static boolean validPassword(String password) {
        return password.length() >= 7 && password.length() <= 100;
    }

    private static boolean isDemo(String id) {
        return id.equals(ADMIN_EMAIL) || id.equals(MEMBER_EMAIL);
    }

    private boolean passwordMatches(String id, String password) {
        String key = "account." + id + ".";
        String salt = settings.getProperty(key + "salt");
        if (salt == null) {
            return demoEnabled && isDemo(id) && (id.equals(ADMIN_EMAIL) ? ADMIN_PASSWORD : MEMBER_PASSWORD).equals(password);
        }
        return password.length() <= 100 && MessageDigest.isEqual(
                hash(password, Base64.getDecoder().decode(salt)), Base64.getDecoder().decode(settings.getProperty(key + "hash")));
    }

    private static void writePassword(Properties next, String key, String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        next.setProperty(key + "salt", Base64.getEncoder().encodeToString(salt));
        next.setProperty(key + "hash", Base64.getEncoder().encodeToString(hash(password, salt)));
    }

    private static byte[] hash(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 210_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }

    private Properties copySettings() {
        Properties next = new Properties();
        next.putAll(settings);
        return next;
    }

    private void update(String key, String value) throws IOException {
        Properties next = copySettings();
        next.setProperty(key, value);
        commit(books, loans, next);
    }

    public synchronized void saveBook(String id, String title, String author, String genre, int stock, String description)
            throws IOException {
        if (title.isBlank() || author.isBlank() || title.length() > 120 || author.length() > 100
                || !genres().contains(genre) || stock < 0 || stock > 999) {
            throw new Rule("Isi judul, penulis, kategori, dan stok dengan benar.");
        }
        Book previous = id.isBlank() ? null : activeBook(id);
        String summary = description;
        if (summary == null) {
            summary = previous == null ? BookDescriptions.forBook(title, author) : previous.description();
        }
        if ((description != null || previous == null) && (summary.isBlank() || summary.length() > 1200)) {
            throw new Rule("Isi deskripsi buku dengan maksimal 1.200 karakter.");
        }
        if (previous != null && stock < checkedOut(id)) {
            throw new Rule("Stok total tidak boleh kurang dari jumlah eksemplar yang masih dipinjam.");
        }
        String bookId = previous == null ? UUID.randomUUID().toString() : previous.id();
        int artwork = previous == null ? 0 : previous.artwork();
        Map<String, Book> next = new LinkedHashMap<>(books);
        next.put(bookId, new Book(bookId, title, author, genre, stock, artwork, false, summary));
        commit(next, loans);
    }

    public synchronized void archiveBook(String id) throws IOException {
        Book book = activeBook(id);
        if (checkedOut(id) > 0) {
            throw new Rule("Buku masih dipinjam dan belum bisa diarsipkan.");
        }
        Map<String, Book> next = new LinkedHashMap<>(books);
        next.put(id, new Book(id, book.title(), book.author(), book.genre(), book.stock(), book.artwork(), true,
                book.description()));
        commit(next, loans);
    }

    public synchronized void borrow(String member, String id) throws IOException {
        Account account = account(member);
        if (account == null || account.admin() || !account.enabled()) {
            throw new Rule("Pilih anggota yang masih aktif.");
        }
        if (!account.canBorrow()) {
            throw new Rule("Peminjaman tersedia setelah verifikasi anggota disetujui petugas.");
        }
        Book book = activeBook(id);
        if (loans.values().stream().anyMatch(loan -> loan.member().equals(member)
                && loan.bookId().equals(id) && loan.status() != Status.RETURNED)) {
            throw new Rule("Buku ini sudah ada di peminjaman aktif Anda.");
        }
        if ((book.stock() - checkedOut(id)) < 1) {
            throw new Rule("Semua eksemplar sedang dipinjam.");
        }
        LocalDate start = today();
        String loanId = UUID.randomUUID().toString();
        Map<String, Loan> next = new LinkedHashMap<>(loans);
        next.put(loanId, new Loan(loanId, id, member, start, start.plusDays(loanDays()), Status.ACTIVE));
        Properties updated = copySettings();
        updated.setProperty("rate." + loanId, Integer.toString(fineRate()));
        commit(books, next, updated);
    }

    public synchronized void requestReturn(String member, String id) throws IOException {
        Loan loan = loans.get(id);
        if (loan == null || !loan.member().equals(member) || loan.status() != Status.ACTIVE) {
            throw new Rule("Peminjaman aktif tidak ditemukan.");
        }
        changeStatus(loan, Status.REQUESTED);
    }

    public synchronized void confirmReturn(String id, boolean inPerson) throws IOException {
        Loan loan = loans.get(id);
        if (loan == null || loan.status() == Status.RETURNED || (!inPerson && loan.status() != Status.REQUESTED)) {
            throw new Rule("Pengajuan pengembalian tidak ditemukan.");
        }
        changeStatus(loan, Status.RETURNED);
    }

    private void changeStatus(Loan loan, Status status) throws IOException {
        Map<String, Loan> next = new LinkedHashMap<>(loans);
        next.put(loan.id(), loan.withStatus(status));
        Properties updated = copySettings();
        if (status == Status.RETURNED) {
            updated.setProperty("returned." + loan.id(), today().toString());
            updated.putIfAbsent("rate." + loan.id(), Integer.toString(fineRate()));
        }
        commit(books, next, updated);
    }

    private Book activeBook(String id) {
        Book book = books.get(id);
        if (book == null || book.archived()) {
            throw new Rule("Buku tidak ditemukan di katalog.");
        }
        return book;
    }

    private void seed(String id, String title, String author, String genre, int stock) {
        books.put(id, new Book(id, title, author, genre, stock, Integer.parseInt(id), false));
    }

    private void commit(Map<String, Book> nextBooks, Map<String, Loan> nextLoans) throws IOException {
        commit(nextBooks, nextLoans, settings);
    }

    private void commit(Map<String, Book> nextBooks, Map<String, Loan> nextLoans, Properties nextSettings) throws IOException {
        store.save(nextBooks, nextLoans, nextSettings);
        books = nextBooks;
        loans = nextLoans;
        settings = nextSettings;
    }
}
