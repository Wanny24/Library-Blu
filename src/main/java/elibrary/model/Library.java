package elibrary.model;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

public final class Library {
    static final String ADMIN_EMAIL = "admin@ruangbaca.id";
    static final String MEMBER_EMAIL = "anggota@ruangbaca.id";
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

    public Library(JdbcTemplate jdbc, PlatformTransactionManager txManager, Path legacyFile,
            boolean demoEnabled, String adminPassword, String verificationAesKey, String verificationHmacKey)
            throws IOException {
        this.store = new LibraryStore(jdbc, txManager);
        this.verificationVault = new VerificationVault(legacyFile, verificationAesKey, verificationHmacKey);
        this.demoEnabled = demoEnabled;
        this.store.initialize(legacyFile, verificationVault, demoEnabled, adminPassword);
    }

    public boolean demoEnabled() {
        return demoEnabled;
    }

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Jakarta"));
    }

    public Snapshot snapshot(String member) {
        return store.snapshot(member);
    }

    public void payFine(String id) throws IOException {
        payFine("", id);
    }

    public void payFine(String actor, String id) throws IOException {
        store.payFine(actor, id);
    }

    public void saveRules(int days, int rate) throws IOException {
        if (days < 1 || days > 90 || rate < 0 || rate > 1_000_000) {
            throw new Rule("Periksa rentang durasi dan tarif denda.");
        }
        store.saveRules(days, rate);
    }

    public void saveGenre(String previous, String name, boolean remove) throws IOException {
        store.saveGenre(previous, name, remove);
    }

    public void toggleSaved(String account, String id) throws IOException {
        store.toggleSaved(account, id);
    }

    public void suggest(String member, String title, String author, String reason) throws IOException {
        if (title.isBlank() || author.isBlank() || title.length() > 120 || author.length() > 100
                || reason.isBlank() || reason.length() > 500) {
            throw new Rule("Isi judul, penulis, dan alasan usulan dengan benar.");
        }
        store.suggest(member, title, author, reason);
    }

    public void review(String id, String decision) throws IOException {
        review("", id, decision);
    }

    public void review(String actor, String id, String decision) throws IOException {
        store.reviewSuggestion(actor, id, decision);
    }

    public Account account(String id) {
        return store.account(id);
    }

    public Verification verification(String member) throws IOException {
        return store.verification(member, verificationVault);
    }

    public void submitVerification(String member, String nik, String address, String contactName,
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
        store.submitVerification(member, nik, address, contactName, phone, verificationVault);
    }

    public void reviewVerification(String member, String requestId, boolean approve) throws IOException {
        reviewVerification("", member, requestId, approve);
    }

    public void reviewVerification(String actor, String member, String requestId, boolean approve) throws IOException {
        Account account = account(member);
        if (account == null || account.admin() || account.verificationStatus() != VerificationStatus.PENDING) {
            throw new Rule("Pengajuan sudah berubah atau tidak tersedia untuk diperiksa.");
        }
        if (approve) {
            Verification candidate = verification(member);
            if (candidate == null || !requestId.equals(candidate.requestId())) {
                throw new Rule("Data pengajuan tidak tersedia.");
            }
        }
        store.reviewVerification(actor, member, requestId, approve);
    }

    public Account authenticate(String identity, String password, String role) {
        return store.authenticate(identity, password, role, demoEnabled);
    }

    public Account registerStudent(String number, String name, String email, String password) throws IOException {
        return persistAccount("", "", false, number, name, email, password, true);
    }

    public String memberCardCode(String member) {
        return store.memberCardCode(member);
    }

    public Account memberByCardCode(String code) {
        if (!CARD_CODE.matcher(code).matches()) {
            return null;
        }
        return store.memberByCardCode(code);
    }

    public void saveAccount(String actor, String id, boolean admin, String number, String name,
            String email, String password, boolean enabled) throws IOException {
        if (!admin && id.isBlank()) {
            throw new Rule("Akun mahasiswa hanya dapat dibuat melalui formulir pendaftaran.");
        }
        persistAccount(actor, id, admin, number, name, email, password, enabled);
    }

    private Account persistAccount(String actor, String id, boolean admin, String number, String name,
            String email, String password, boolean enabled) {
        Account previous = id.isEmpty() ? null : account(id);
        if (!id.isEmpty() && (previous == null || previous.admin() != admin)) {
            throw new Rule("Akun tidak ditemukan.");
        }
        if (!number.matches("[a-zA-Z0-9-]{3,30}") || name.isBlank() || name.length() > 75
                || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || email.length() > 120
                || (!password.isEmpty() && !validPassword(password)) || (previous == null && password.isEmpty())) {
            throw new Rule("Isi identitas, nama, email, dan kata sandi dengan benar.");
        }
        return store.persistAccount(actor, id, admin, number, name, email, password, enabled, demoEnabled);
    }

    public void saveProfile(String id, String name, String email) throws IOException {
        Account account = account(id);
        if (account == null) {
            throw new Rule("Akun tidak ditemukan.");
        }
        saveAccount(id, id, account.admin(), account.number(), name, email, "", account.enabled());
    }

    public void changePassword(String id, String current, String password) throws IOException {
        if (!store.verifyCurrentPassword(id, current, demoEnabled)) {
            throw new Rule("Kata sandi saat ini kurang tepat.");
        }
        if (!validPassword(password)) {
            throw new Rule("Gunakan kata sandi antara 7 dan 100 karakter.");
        }
        store.updatePassword(id, password);
    }

    private static boolean validPassword(String password) {
        return password.length() >= 7 && password.length() <= 100;
    }

    public void saveBook(String id, String title, String author, String genre, int stock, String description)
            throws IOException {
        if (title.isBlank() || author.isBlank() || title.length() > 120 || author.length() > 100
                || stock < 0 || stock > 999) {
            throw new Rule("Isi judul, penulis, kategori, dan stok dengan benar.");
        }
        store.saveBook(id, title, author, genre, stock, description);
    }

    public void archiveBook(String id) throws IOException {
        store.archiveBook(id);
    }

    public void borrow(String member, String id) throws IOException {
        store.borrow(member, id);
    }

    public void requestReturn(String member, String id) throws IOException {
        store.requestReturn(member, id);
    }

    public void confirmReturn(String id, boolean inPerson) throws IOException {
        confirmReturn("", id, inPerson);
    }

    public void confirmReturn(String actor, String id, boolean inPerson) throws IOException {
        store.confirmReturn(actor, id, inPerson);
    }
}
