package elibrary.model;

import elibrary.model.Library.Account;
import elibrary.model.Library.Book;
import elibrary.model.Library.Fine;
import elibrary.model.Library.Loan;
import elibrary.model.Library.Rule;
import elibrary.model.Library.Snapshot;
import elibrary.model.Library.Status;
import elibrary.model.Library.Suggestion;
import elibrary.model.Library.Verification;
import elibrary.model.Library.VerificationStatus;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

final class LibraryStore {
    private static final String MEMBER_PREFIX = "member:";
    private static final String STAFF_PREFIX = "staff:";
    private static final List<String> DEFAULT_GENRES = List.of("Fiksi", "Nonfiksi", "Pengembangan Diri", "Sains", "Teknologi");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final SecureRandom random = new SecureRandom();

    LibraryStore(JdbcTemplate jdbc, PlatformTransactionManager txManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(txManager);
    }

    static String memberKey(String nim) {
        return MEMBER_PREFIX + nim;
    }

    static String staffKey(String kode) {
        return STAFF_PREFIX + kode;
    }

    static String stripPrefix(String key) {
        if (key == null) {
            return "";
        }
        if (key.startsWith(MEMBER_PREFIX)) {
            return key.substring(MEMBER_PREFIX.length());
        }
        if (key.startsWith(STAFF_PREFIX)) {
            return key.substring(STAFF_PREFIX.length());
        }
        return key;
    }

    void initialize(Path legacyFile, VerificationVault vault, boolean demoEnabled, String adminPassword)
            throws IOException {
        LibrarySchema.ensureInitialized(jdbc, tx);
        Integer bookCount = jdbc.queryForObject("SELECT count(*) FROM elibrary.buku", Integer.class);
        if (bookCount != null && bookCount == 0) {
            if (legacyFile != null && Files.exists(legacyFile)) {
                migrateFromLegacyFile(legacyFile, vault);
            } else {
                seedDefaults(demoEnabled);
            }
        }
        ensureAdminExists();
        if (demoEnabled) {
            ensureDemoMemberExists();
        }
        provisionAdminPassword(demoEnabled, adminPassword);
    }

    private void seedDefaults(boolean demoEnabled) {
        tx.executeWithoutResult(status -> {
            ensureGenre("fiksi", "Fiksi");
            ensureGenre("nonfiksi", "Nonfiksi");
            ensureGenre("pengembangan-diri", "Pengembangan Diri");
            ensureGenre("sains", "Sains");
            ensureGenre("teknologi", "Teknologi");

            seedBook("1", "Laskar Pelangi", "Andrea Hirata", "fiksi", 5, 1);
            seedBook("2", "Laut Bercerita", "Leila S. Chudori", "fiksi", 4, 2);
            seedBook("3", "Bumi Manusia", "Pramoedya Ananta Toer", "fiksi", 3, 3);
            seedBook("4", "Filosofi Teras", "Henry Manampiring", "pengembangan-diri", 6, 4);
            seedBook("5", "Atomic Habits", "James Clear", "pengembangan-diri", 4, 5);
            seedBook("6", "Kosmos", "Carl Sagan", "sains", 2, 6);
            seedBook("7", "Sapiens", "Yuval Noah Harari", "nonfiksi", 3, 7);
            seedBook("8", "Ikigai", "Héctor García & Francesc Miralles", "nonfiksi", 3, 8);
            seedBook("clean-code", "Clean Code", "Robert C. Martin", "teknologi", 3, 10);
            seedBook("algoritma", "Algoritma dan Struktur Data", "Rinaldi Munir", "teknologi", 6, 11);
            seedBook("basis-data", "Basis Data", "Abdul Kadir", "teknologi", 4, 12);
            seedBook("dasar-pemrograman", "Dasar Pemrograman", "Budi Raharjo", "teknologi", 5, 13);
            seedBook("sistem-basis-data", "Sistem Basis Data", "Kusrini", "teknologi", 5, 14);

            ensureAdminExists();
            if (demoEnabled) {
                ensureDemoMemberExists();
            }
        });
    }

    private void ensureGenre(String id, String nama) {
        jdbc.update("""
                INSERT INTO elibrary.kategori_buku (id, nama) VALUES (?, ?)
                ON CONFLICT (id) DO NOTHING
                """, id, nama);
    }

    private void seedBook(String id, String title, String author, String kategoriId, int stock, int artwork) {
        jdbc.update("""
                INSERT INTO elibrary.buku (id, kategori_id, judul, penulis, deskripsi, stok_total, indeks_sampul, diarsipkan)
                VALUES (?, ?, ?, ?, ?, ?, ?, false)
                ON CONFLICT (id) DO NOTHING
                """, id, kategoriId, title, author, BookDescriptions.forBook(title, author), stock, artwork);
    }

    private void ensureAdminExists() {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM elibrary.petugas WHERE kode = ?", Integer.class, Library.ADMIN_NUMBER);
        if (count == null || count == 0) {
            jdbc.update("""
                    INSERT INTO elibrary.petugas (kode, nama, email, aktif)
                    VALUES (?, 'Admin', ?, true)
                    ON CONFLICT (kode) DO NOTHING
                    """, Library.ADMIN_NUMBER, Library.ADMIN_EMAIL);
        }
    }

    private void ensureDemoMemberExists() {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM elibrary.anggota WHERE nim = ?", Integer.class, Library.MEMBER_NUMBER);
        if (count == null || count == 0) {
            jdbc.update("""
                    INSERT INTO elibrary.anggota (nim, nama, email, aktif)
                    VALUES (?, 'Wanny', ?, true)
                    ON CONFLICT (nim) DO NOTHING
                    """, Library.MEMBER_NUMBER, Library.MEMBER_EMAIL);
        }
    }

    private void provisionAdminPassword(boolean demoEnabled, String adminPassword) {
        if (demoEnabled) {
            return;
        }
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT salt_kata_sandi, hash_kata_sandi FROM elibrary.petugas WHERE kode = ?", Library.ADMIN_NUMBER);
        byte[] salt = (byte[]) row.get("salt_kata_sandi");
        byte[] hash = (byte[]) row.get("hash_kata_sandi");
        if (salt != null && hash != null && !passwordMatches(salt, hash, Library.ADMIN_PASSWORD)) {
            return;
        }
        if (adminPassword == null || adminPassword.isBlank()
                || adminPassword.length() < 12 || adminPassword.length() > 100) {
            throw new IllegalStateException("Set ELIBRARY_ADMIN_PASSWORD to a password of 12 to 100 characters.");
        }
        PasswordPair pair = hashPassword(adminPassword);
        jdbc.update("UPDATE elibrary.petugas SET salt_kata_sandi = ?, hash_kata_sandi = ? WHERE kode = ?",
                pair.salt(), pair.hash(), Library.ADMIN_NUMBER);
    }

    private void migrateFromLegacyFile(Path legacyFile, VerificationVault vault) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(legacyFile, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }

        tx.executeWithoutResult(status -> {
            // 1. Rules
            int loanDays = Integer.parseInt(properties.getProperty("setting.rule.loanDays", "7"));
            int fineRate = Integer.parseInt(properties.getProperty("setting.rule.fineRate", "1000"));
            jdbc.update("UPDATE elibrary.pengaturan_peminjaman SET durasi_hari = ?, tarif_denda_harian = ? WHERE satu_baris",
                    loanDays, fineRate);

            // 2. Genres
            String genresRaw = properties.getProperty("setting.genres");
            List<String> genreNames = genresRaw == null ? DEFAULT_GENRES : List.of(genresRaw.split("\n"));
            Map<String, String> genreIdByName = new LinkedHashMap<>();
            for (String genreName : genreNames) {
                if (!genreName.isBlank()) {
                    String genreId = resolveOrCreateGenreId(genreName.trim());
                    genreIdByName.put(genreName.trim(), genreId);
                }
            }

            // 3. Books
            for (String id : ids(properties, "books")) {
                String prefix = "book." + id + ".";
                String title = properties.getProperty(prefix + "title");
                String author = properties.getProperty(prefix + "author");
                String genre = properties.getProperty(prefix + "genre", "Fiksi");
                String genreId = genreIdByName.computeIfAbsent(genre, this::resolveOrCreateGenreId);
                int stock = Integer.parseInt(properties.getProperty(prefix + "stock", "1"));
                int artwork = Integer.parseInt(properties.getProperty(prefix + "artwork", "0"));
                boolean archived = Boolean.parseBoolean(properties.getProperty(prefix + "archived", "false"));
                String description = properties.getProperty(prefix + "description", BookDescriptions.forBook(title, author));
                jdbc.update("""
                        INSERT INTO elibrary.buku (id, kategori_id, judul, penulis, deskripsi, stok_total, indeks_sampul, diarsipkan)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO NOTHING
                        """, id, genreId, title, author, description, stock, artwork, archived);
            }

            // 4. Accounts (demo admin, demo member, and additional accounts)
            Map<String, String> legacyAccountIdToNim = new LinkedHashMap<>();
            Map<String, String> legacyAccountIdToStaffKode = new LinkedHashMap<>();
            List<String> legacyAccountIds = new ArrayList<>();
            legacyAccountIds.add(Library.ADMIN_EMAIL);
            legacyAccountIds.add(Library.MEMBER_EMAIL);
            legacyAccountIds.addAll(ids(properties, "setting.accounts"));

            for (String legacyId : legacyAccountIds) {
                String prefix = "setting.account." + legacyId + ".";
                boolean admin = Boolean.parseBoolean(
                        properties.getProperty(prefix + "admin", Boolean.toString(legacyId.equals(Library.ADMIN_EMAIL))));
                boolean demo = legacyId.equals(Library.ADMIN_EMAIL) || legacyId.equals(Library.MEMBER_EMAIL);
                String number = properties.getProperty(prefix + "number",
                        demo ? (admin ? Library.ADMIN_NUMBER : Library.MEMBER_NUMBER) : "");
                if (number.isEmpty()) {
                    continue;
                }
                String name = properties.getProperty(prefix + "name", admin ? "Admin" : "Wanny");
                String email = properties.getProperty(prefix + "email", legacyId);
                boolean enabled = Boolean.parseBoolean(properties.getProperty(prefix + "enabled", "true"));
                String saltB64 = properties.getProperty(prefix + "salt");
                String hashB64 = properties.getProperty(prefix + "hash");
                byte[] salt = saltB64 != null ? Base64.getDecoder().decode(saltB64) : null;
                byte[] hash = hashB64 != null ? Base64.getDecoder().decode(hashB64) : null;

                if (admin) {
                    legacyAccountIdToStaffKode.put(legacyId, number);
                    jdbc.update("""
                            INSERT INTO elibrary.petugas (kode, nama, email, salt_kata_sandi, hash_kata_sandi, aktif)
                            VALUES (?, ?, ?, ?, ?, ?)
                            ON CONFLICT (kode) DO NOTHING
                            """, number, name, email, salt, hash, enabled);
                } else {
                    legacyAccountIdToNim.put(legacyId, number);
                    String card = properties.getProperty(prefix + "card");
                    if (card != null && card.matches("(?i)ELK-[a-f0-9]{32}")) {
                        jdbc.update("""
                                INSERT INTO elibrary.anggota (nim, nama, email, salt_kata_sandi, hash_kata_sandi, aktif, kode_qr)
                                VALUES (?, ?, ?, ?, ?, ?, ?)
                                ON CONFLICT (nim) DO NOTHING
                                """, number, name, email, salt, hash, enabled, card.toLowerCase(Locale.ROOT));
                    } else {
                        jdbc.update("""
                                INSERT INTO elibrary.anggota (nim, nama, email, salt_kata_sandi, hash_kata_sandi, aktif)
                                VALUES (?, ?, ?, ?, ?, ?)
                                ON CONFLICT (nim) DO NOTHING
                                """, number, name, email, salt, hash, enabled);
                    }
                }
            }

            ensureAdminExists();

            // 5. Verifications
            for (Map.Entry<String, String> entry : legacyAccountIdToNim.entrySet()) {
                String legacyId = entry.getKey();
                String nim = entry.getValue();
                String vPrefix = "setting.verification." + legacyId + ".";
                String reqId = properties.getProperty(vPrefix + "request");
                String payloadB64 = properties.getProperty(vPrefix + "payload");
                String vStatus = properties.getProperty(vPrefix + "status", "UNVERIFIED");
                if (reqId == null || payloadB64 == null || "UNVERIFIED".equals(vStatus)) {
                    continue;
                }
                try {
                    Verification decrypted = vault.decrypt(legacyId, reqId, payloadB64);
                    byte[] encrypted = vault.encryptBytes(nim, decrypted, true);
                    byte[] nikHash = vault.nikFingerprint(decrypted.nik(), true);
                    boolean reviewed = "VERIFIED".equals(vStatus) || "REJECTED".equals(vStatus);
                    if (reviewed) {
                        jdbc.update("""
                                INSERT INTO elibrary.verifikasi_anggota
                                    (id, nim, payload_terenkripsi, sidik_nik, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
                                VALUES (?::uuid, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?)
                                ON CONFLICT (nim) DO NOTHING
                                """, reqId, nim, encrypted, nikHash, vStatus, Library.ADMIN_NUMBER);
                    } else {
                        jdbc.update("""
                                INSERT INTO elibrary.verifikasi_anggota
                                    (id, nim, payload_terenkripsi, sidik_nik, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
                                VALUES (?::uuid, ?, ?, ?, ?, CURRENT_TIMESTAMP, NULL, NULL)
                                ON CONFLICT (nim) DO NOTHING
                                """, reqId, nim, encrypted, nikHash, vStatus);
                    }
                } catch (IOException ignored) {
                    // Skip unreadable legacy verification entry
                }
            }

            // 6. Loans & Fines
            for (String loanId : ids(properties, "loans")) {
                String prefix = "loan." + loanId + ".";
                String bookId = properties.getProperty(prefix + "book");
                String legacyMember = properties.getProperty(prefix + "member");
                String nim = legacyAccountIdToNim.getOrDefault(legacyMember, legacyMember);
                LocalDate start = LocalDate.parse(properties.getProperty(prefix + "start"));
                LocalDate due = LocalDate.parse(properties.getProperty(prefix + "due"));
                Status loanStatus = Status.valueOf(properties.getProperty(prefix + "status").toUpperCase(Locale.ROOT));
                int rate = Integer.parseInt(properties.getProperty("setting.rate." + loanId, Integer.toString(fineRate)));

                // Insert as ACTIVE first (satisfies peminjaman_baru trigger), then transition if needed.
                jdbc.update("""
                        INSERT INTO elibrary.peminjaman (id, buku_id, nim, tanggal_pinjam, tanggal_jatuh_tempo, tarif_denda_harian, status)
                        VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE')
                        ON CONFLICT (id) DO NOTHING
                        """, loanId, bookId, nim, Date.valueOf(start), Date.valueOf(due), rate);

                if (loanStatus == Status.REQUESTED) {
                    jdbc.update("UPDATE elibrary.peminjaman SET status = 'REQUESTED' WHERE id = ?", loanId);
                } else if (loanStatus == Status.RETURNED) {
                    String returnedStr = properties.getProperty("setting.returned." + loanId);
                    LocalDate returnedDate = returnedStr != null ? LocalDate.parse(returnedStr) : start;
                    if (returnedDate.isBefore(start)) {
                        returnedDate = start;
                    }
                    jdbc.update("""
                            UPDATE elibrary.peminjaman
                            SET status = 'RETURNED', tanggal_kembali = ?, diterima_oleh = ?
                            WHERE id = ?
                            """, Date.valueOf(returnedDate), Library.ADMIN_NUMBER, loanId);

                    if (properties.containsKey("setting.paid." + loanId)
                            && rate > 0
                            && returnedDate.isAfter(due)) {
                        jdbc.update("""
                                INSERT INTO elibrary.pembayaran_denda (peminjaman_id, tanggal_bayar, diterima_oleh)
                                VALUES (?, ?, ?)
                                ON CONFLICT (peminjaman_id) DO NOTHING
                                """, loanId, Date.valueOf(returnedDate), Library.ADMIN_NUMBER);
                    }
                }
            }

            // 7. Suggestions
            for (String sugId : ids(properties, "setting.suggestions")) {
                String prefix = "setting.suggestion." + sugId + ".";
                String legacyMember = properties.getProperty(prefix + "member");
                String nim = legacyAccountIdToNim.getOrDefault(legacyMember, legacyMember);
                String title = properties.getProperty(prefix + "title");
                String author = properties.getProperty(prefix + "author");
                String reason = properties.getProperty(prefix + "reason", "");
                LocalDate date = LocalDate.parse(properties.getProperty(prefix + "date"));
                String sugStatus = properties.getProperty(prefix + "status", "Menunggu");
                boolean reviewed = !"Menunggu".equals(sugStatus);
                if (reviewed) {
                    jdbc.update("""
                            INSERT INTO elibrary.usulan_buku
                                (id, nim, judul, penulis, alasan, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
                            VALUES (?::uuid, ?, ?, ?, ?, ?, ?::date::timestamptz,
                                    GREATEST(CURRENT_TIMESTAMP, ?::date::timestamptz), ?)
                            ON CONFLICT (id) DO NOTHING
                            """, sugId, nim, title, author, reason, sugStatus, date.toString(),
                            date.toString(), Library.ADMIN_NUMBER);
                } else {
                    jdbc.update("""
                            INSERT INTO elibrary.usulan_buku
                                (id, nim, judul, penulis, alasan, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
                            VALUES (?::uuid, ?, ?, ?, ?, ?, ?::date::timestamptz, NULL, NULL)
                            ON CONFLICT (id) DO NOTHING
                            """, sugId, nim, title, author, reason, sugStatus, date.toString());
                }
            }

            // 8. Saved books
            for (Map.Entry<String, String> entry : legacyAccountIdToNim.entrySet()) {
                String legacyId = entry.getKey();
                String nim = entry.getValue();
                for (String bookId : ids(properties, "setting.saved." + legacyId)) {
                    jdbc.update("""
                            INSERT INTO elibrary.buku_tersimpan (nim, buku_id) VALUES (?, ?)
                            ON CONFLICT (nim, buku_id) DO NOTHING
                            """, nim, bookId);
                }
            }
        });
    }

    Snapshot snapshot(String memberKey) {
        List<Book> books = jdbc.query("""
                SELECT b.id, b.judul, b.penulis, k.nama AS kategori, b.stok_total, b.indeks_sampul, b.diarsipkan, b.deskripsi
                FROM elibrary.buku b
                JOIN elibrary.kategori_buku k ON k.id = b.kategori_id
                ORDER BY CASE WHEN b.id ~ '^[0-9]{1,9}$' THEN b.id::int ELSE 2147483647 END, b.indeks_sampul, b.judul, b.id
                """, (rs, rowNum) -> mapBook(rs));

        List<String> genres = jdbc.queryForList(
                "SELECT nama FROM elibrary.kategori_buku ORDER BY nama", String.class);

        List<Account> accounts = accounts();

        List<LoanRow> loanRows = jdbc.query("""
                SELECT p.id, p.buku_id, p.nim, p.tanggal_pinjam, p.tanggal_jatuh_tempo, p.tarif_denda_harian,
                       p.status, p.tanggal_kembali, d.peminjaman_id IS NOT NULL AS paid
                FROM elibrary.peminjaman p
                LEFT JOIN elibrary.pembayaran_denda d ON d.peminjaman_id = p.id
                ORDER BY p.tanggal_pinjam DESC, p.id DESC
                """, (rs, rowNum) -> new LoanRow(
                new Loan(
                        rs.getString("id"),
                        rs.getString("buku_id"),
                        memberKey(rs.getString("nim")),
                        rs.getDate("tanggal_pinjam").toLocalDate(),
                        rs.getDate("tanggal_jatuh_tempo").toLocalDate(),
                        Status.valueOf(rs.getString("status"))),
                rs.getInt("tarif_denda_harian"),
                toLocalDate(rs.getDate("tanggal_kembali")),
                rs.getBoolean("paid")));

        List<Loan> loans = new ArrayList<>(loanRows.size());
        Map<String, LocalDate> returnDates = new LinkedHashMap<>();
        List<Fine> fines = new ArrayList<>();
        LocalDate today = Library.today();
        for (LoanRow row : loanRows) {
            Loan loan = row.loan();
            loans.add(loan);
            if (row.returnedDate() != null) {
                returnDates.put(loan.id(), row.returnedDate());
            }
            LocalDate end = loan.status() == Status.RETURNED
                    ? (row.returnedDate() == null ? loan.due() : row.returnedDate())
                    : today;
            long days = Math.max(0, ChronoUnit.DAYS.between(loan.due(), end));
            long amount = days * row.fineRate();
            if (amount > 0) {
                fines.add(new Fine(loan, days, amount, row.paid()));
            }
        }

        List<Suggestion> suggestions = jdbc.query("""
                SELECT id::text AS id, nim, judul, penulis, alasan,
                       (diajukan_pada AT TIME ZONE 'Asia/Jakarta')::date AS tanggal, status
                FROM elibrary.usulan_buku
                ORDER BY diajukan_pada DESC
                """, (rs, rowNum) -> new Suggestion(
                rs.getString("id"),
                memberKey(rs.getString("nim")),
                rs.getString("judul"),
                rs.getString("penulis"),
                rs.getString("alasan"),
                rs.getDate("tanggal").toLocalDate(),
                rs.getString("status")));

        List<String> saved = memberKey != null && memberKey.startsWith(MEMBER_PREFIX)
                ? jdbc.queryForList(
                        "SELECT buku_id FROM elibrary.buku_tersimpan WHERE nim = ? ORDER BY disimpan_pada",
                        String.class, stripPrefix(memberKey))
                : List.of();

        Map<String, Object> rules = jdbc.queryForMap(
                "SELECT durasi_hari, tarif_denda_harian FROM elibrary.pengaturan_peminjaman WHERE satu_baris");
        int loanDays = ((Number) rules.get("durasi_hari")).intValue();
        int fineRate = ((Number) rules.get("tarif_denda_harian")).intValue();

        return new Snapshot(
                List.copyOf(books),
                List.copyOf(loans),
                List.copyOf(genres),
                List.copyOf(accounts),
                List.copyOf(suggestions),
                List.copyOf(fines),
                List.copyOf(saved),
                loanDays,
                fineRate,
                Map.copyOf(returnDates));
    }

    List<Account> accounts() {
        List<Account> result = new ArrayList<>();
        result.addAll(jdbc.query("""
                SELECT kode, nama, email, aktif
                FROM elibrary.petugas
                ORDER BY dibuat_pada, kode
                """, (rs, rowNum) -> new Account(
                staffKey(rs.getString("kode")),
                rs.getString("kode"),
                rs.getString("nama"),
                rs.getString("email"),
                true,
                rs.getBoolean("aktif"),
                VerificationStatus.UNVERIFIED)));

        result.addAll(jdbc.query("""
                SELECT a.nim, a.nama, a.email, a.aktif, coalesce(v.status, 'UNVERIFIED') AS status_verifikasi
                FROM elibrary.anggota a
                LEFT JOIN elibrary.verifikasi_anggota v ON v.nim = a.nim
                ORDER BY a.terdaftar_pada, a.nim
                """, (rs, rowNum) -> new Account(
                memberKey(rs.getString("nim")),
                rs.getString("nim"),
                rs.getString("nama"),
                rs.getString("email"),
                false,
                rs.getBoolean("aktif"),
                VerificationStatus.valueOf(rs.getString("status_verifikasi")))));
        return result;
    }

    Account account(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        if (id.startsWith(STAFF_PREFIX)) {
            return findStaff(stripPrefix(id));
        }
        if (id.startsWith(MEMBER_PREFIX)) {
            return findMember(stripPrefix(id));
        }
        Account member = findMember(id);
        return member != null ? member : findStaff(id);
    }

    private Account findStaff(String kode) {
        List<Account> list = jdbc.query("""
                SELECT kode, nama, email, aktif
                FROM elibrary.petugas
                WHERE kode = ?
                """, (rs, rowNum) -> new Account(
                staffKey(rs.getString("kode")),
                rs.getString("kode"),
                rs.getString("nama"),
                rs.getString("email"),
                true,
                rs.getBoolean("aktif"),
                VerificationStatus.UNVERIFIED), kode);
        return list.isEmpty() ? null : list.getFirst();
    }

    private Account findMember(String nim) {
        List<Account> list = jdbc.query("""
                SELECT a.nim, a.nama, a.email, a.aktif, coalesce(v.status, 'UNVERIFIED') AS status_verifikasi
                FROM elibrary.anggota a
                LEFT JOIN elibrary.verifikasi_anggota v ON v.nim = a.nim
                WHERE a.nim = ?
                """, (rs, rowNum) -> new Account(
                memberKey(rs.getString("nim")),
                rs.getString("nim"),
                rs.getString("nama"),
                rs.getString("email"),
                false,
                rs.getBoolean("aktif"),
                VerificationStatus.valueOf(rs.getString("status_verifikasi"))), nim);
        return list.isEmpty() ? null : list.getFirst();
    }

    Account authenticate(String identity, String password, String role, boolean demoEnabled) {
        if (identity == null || identity.isBlank() || password == null) {
            return null;
        }
        if (role.isEmpty() || "staff".equals(role)) {
            List<AuthRow> staffRows = jdbc.query("""
                    SELECT kode AS number, nama, email, salt_kata_sandi, hash_kata_sandi, aktif
                    FROM elibrary.petugas
                    WHERE aktif AND (
                        lower(kode) = lower(?) OR lower(email) = lower(?)
                        OR (?::boolean AND lower(?::text) = lower(?::text) AND kode = ?)
                    )
                    """, (rs, rowNum) -> new AuthRow(
                    staffKey(rs.getString("number")),
                    rs.getString("number"),
                    rs.getString("nama"),
                    rs.getString("email"),
                    true,
                    rs.getBoolean("aktif"),
                    VerificationStatus.UNVERIFIED,
                    rs.getBytes("salt_kata_sandi"),
                    rs.getBytes("hash_kata_sandi")),
                    identity, identity, demoEnabled, identity, Library.ADMIN_EMAIL, Library.ADMIN_NUMBER);
            for (AuthRow row : staffRows) {
                if (verifyPassword(row, password, demoEnabled)) {
                    return row.toAccount();
                }
            }
        }
        if (role.isEmpty() || "student".equals(role)) {
            List<AuthRow> memberRows = jdbc.query("""
                    SELECT a.nim AS number, a.nama, a.email, a.salt_kata_sandi, a.hash_kata_sandi, a.aktif,
                           coalesce(v.status, 'UNVERIFIED') AS status_verifikasi
                    FROM elibrary.anggota a
                    LEFT JOIN elibrary.verifikasi_anggota v ON v.nim = a.nim
                    WHERE a.aktif AND (
                        lower(a.nim) = lower(?) OR lower(a.email) = lower(?)
                        OR (?::boolean AND lower(?::text) = lower(?::text) AND a.nim = ?)
                    )
                    """, (rs, rowNum) -> new AuthRow(
                    memberKey(rs.getString("number")),
                    rs.getString("number"),
                    rs.getString("nama"),
                    rs.getString("email"),
                    false,
                    rs.getBoolean("aktif"),
                    VerificationStatus.valueOf(rs.getString("status_verifikasi")),
                    rs.getBytes("salt_kata_sandi"),
                    rs.getBytes("hash_kata_sandi")),
                    identity, identity, demoEnabled, identity, Library.MEMBER_EMAIL, Library.MEMBER_NUMBER);
            for (AuthRow row : memberRows) {
                if (verifyPassword(row, password, demoEnabled)) {
                    return row.toAccount();
                }
            }
        }
        return null;
    }

    private boolean verifyPassword(AuthRow row, String password, boolean demoEnabled) {
        if (row.salt() == null || row.hash() == null) {
            if (!demoEnabled) {
                return false;
            }
            if (row.admin() && Library.ADMIN_NUMBER.equalsIgnoreCase(row.number())) {
                return Library.ADMIN_PASSWORD.equals(password);
            }
            if (!row.admin() && Library.MEMBER_NUMBER.equalsIgnoreCase(row.number())) {
                return Library.MEMBER_PASSWORD.equals(password);
            }
            return false;
        }
        return passwordMatches(row.salt(), row.hash(), password);
    }

    boolean verifyCurrentPassword(String accountKey, String currentPassword, boolean demoEnabled) {
        boolean admin = accountKey.startsWith(STAFF_PREFIX);
        String number = stripPrefix(accountKey);
        List<AuthRow> rows = admin
                ? jdbc.query("""
                        SELECT kode AS number, nama, email, salt_kata_sandi, hash_kata_sandi, aktif
                        FROM elibrary.petugas WHERE kode = ?
                        """, (rs, rowNum) -> new AuthRow(
                        accountKey, rs.getString("number"), rs.getString("nama"), rs.getString("email"),
                        true, rs.getBoolean("aktif"), VerificationStatus.UNVERIFIED,
                        rs.getBytes("salt_kata_sandi"), rs.getBytes("hash_kata_sandi")), number)
                : jdbc.query("""
                        SELECT a.nim AS number, a.nama, a.email, a.salt_kata_sandi, a.hash_kata_sandi, a.aktif,
                               coalesce(v.status, 'UNVERIFIED') AS status_verifikasi
                        FROM elibrary.anggota a
                        LEFT JOIN elibrary.verifikasi_anggota v ON v.nim = a.nim
                        WHERE a.nim = ?
                        """, (rs, rowNum) -> new AuthRow(
                        accountKey, rs.getString("number"), rs.getString("nama"), rs.getString("email"),
                        false, rs.getBoolean("aktif"), VerificationStatus.valueOf(rs.getString("status_verifikasi")),
                        rs.getBytes("salt_kata_sandi"), rs.getBytes("hash_kata_sandi")), number);
        return !rows.isEmpty() && verifyPassword(rows.getFirst(), currentPassword, demoEnabled);
    }

    void updatePassword(String accountKey, String newPassword) {
        PasswordPair pair = hashPassword(newPassword);
        String number = stripPrefix(accountKey);
        if (accountKey.startsWith(STAFF_PREFIX)) {
            jdbc.update("UPDATE elibrary.petugas SET salt_kata_sandi = ?, hash_kata_sandi = ? WHERE kode = ?",
                    pair.salt(), pair.hash(), number);
        } else {
            jdbc.update("UPDATE elibrary.anggota SET salt_kata_sandi = ?, hash_kata_sandi = ? WHERE nim = ?",
                    pair.salt(), pair.hash(), number);
        }
    }

    Account persistAccount(String actorKey, String id, boolean admin, String number, String name,
            String email, String password, boolean enabled, boolean demoEnabled) {
        return tx.execute(status -> {
            Account previous = id.isEmpty() ? null : account(id);
            if (!id.isEmpty() && (previous == null || previous.admin() != admin)) {
                throw new Rule("Akun tidak ditemukan.");
            }
            if (previous != null && actorKey.equals(previous.key()) && !enabled) {
                throw new Rule("Akun yang sedang digunakan tidak bisa dinonaktifkan.");
            }

            String excludeNumber = previous == null ? "" : previous.number();
            Integer conflictPetugas = jdbc.queryForObject("""
                    SELECT count(*) FROM elibrary.petugas
                    WHERE NOT (?::boolean AND kode = ?)
                      AND (lower(kode) = lower(?) OR lower(email) = lower(?)
                           OR (?::boolean AND lower(?::text) = lower(?::text) AND kode = ?))
                    """, Integer.class,
                    previous != null && previous.admin(), excludeNumber, number, email,
                    demoEnabled, email, Library.ADMIN_EMAIL, Library.ADMIN_NUMBER);
            Integer conflictAnggota = jdbc.queryForObject("""
                    SELECT count(*) FROM elibrary.anggota
                    WHERE NOT (?::boolean AND nim = ?)
                      AND (lower(nim) = lower(?) OR lower(email) = lower(?)
                           OR (?::boolean AND lower(?::text) = lower(?::text) AND nim = ?))
                    """, Integer.class,
                    previous != null && !previous.admin(), excludeNumber, number, email,
                    demoEnabled, email, Library.MEMBER_EMAIL, Library.MEMBER_NUMBER);
            if ((conflictPetugas != null && conflictPetugas > 0) || (conflictAnggota != null && conflictAnggota > 0)) {
                throw new Rule("ID atau email sudah digunakan.");
            }

            PasswordPair pair = password.isEmpty() ? null : hashPassword(password);
            if (admin) {
                if (previous == null) {
                    jdbc.update("""
                            INSERT INTO elibrary.petugas (kode, nama, email, salt_kata_sandi, hash_kata_sandi, aktif)
                            VALUES (?, ?, ?, ?, ?, ?)
                            """, number, name, email, pair.salt(), pair.hash(), enabled);
                } else if (pair != null) {
                    jdbc.update("""
                            UPDATE elibrary.petugas
                            SET kode = ?, nama = ?, email = ?, salt_kata_sandi = ?, hash_kata_sandi = ?, aktif = ?
                            WHERE kode = ?
                            """, number, name, email, pair.salt(), pair.hash(), enabled, previous.number());
                } else {
                    jdbc.update("""
                            UPDATE elibrary.petugas
                            SET kode = ?, nama = ?, email = ?, aktif = ?
                            WHERE kode = ?
                            """, number, name, email, enabled, previous.number());
                }
                return findStaff(number);
            } else {
                if (previous == null) {
                    jdbc.update("""
                            INSERT INTO elibrary.anggota (nim, nama, email, salt_kata_sandi, hash_kata_sandi, aktif)
                            VALUES (?, ?, ?, ?, ?, ?)
                            """, number, name, email, pair.salt(), pair.hash(), enabled);
                } else {
                    if (!previous.number().equals(number) && memberHasReferences(previous.number())) {
                        throw new Rule("NIM tidak dapat diubah karena sudah memiliki riwayat transaksi atau verifikasi.");
                    }
                    if (pair != null) {
                        jdbc.update("""
                                UPDATE elibrary.anggota
                                SET nim = ?, nama = ?, email = ?, salt_kata_sandi = ?, hash_kata_sandi = ?, aktif = ?
                                WHERE nim = ?
                                """, number, name, email, pair.salt(), pair.hash(), enabled, previous.number());
                    } else {
                        jdbc.update("""
                                UPDATE elibrary.anggota
                                SET nim = ?, nama = ?, email = ?, aktif = ?
                                WHERE nim = ?
                                """, number, name, email, enabled, previous.number());
                    }
                }
                return findMember(number);
            }
        });
    }

    private boolean memberHasReferences(String nim) {
        Integer refs = jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM elibrary.peminjaman WHERE nim = ?)
                     + (SELECT count(*) FROM elibrary.verifikasi_anggota WHERE nim = ?)
                     + (SELECT count(*) FROM elibrary.usulan_buku WHERE nim = ?)
                     + (SELECT count(*) FROM elibrary.buku_tersimpan WHERE nim = ?)
                """, Integer.class, nim, nim, nim, nim);
        return refs != null && refs > 0;
    }

    String memberCardCode(String memberKey) {
        if (memberKey == null || !memberKey.startsWith(MEMBER_PREFIX)) {
            return "";
        }
        List<String> list = jdbc.queryForList(
                "SELECT kode_qr FROM elibrary.anggota WHERE nim = ?", String.class, stripPrefix(memberKey));
        return list.isEmpty() ? "" : list.getFirst();
    }

    Account memberByCardCode(String code) {
        List<String> list = jdbc.queryForList(
                "SELECT nim FROM elibrary.anggota WHERE lower(kode_qr) = lower(?)", String.class, code);
        return list.isEmpty() ? null : findMember(list.getFirst());
    }

    Verification verification(String memberKey, VerificationVault vault) throws IOException {
        if (memberKey == null || !memberKey.startsWith(MEMBER_PREFIX)) {
            return null;
        }
        String nim = stripPrefix(memberKey);
        List<VerificationRow> rows = jdbc.query("""
                SELECT id::text AS id, payload_terenkripsi
                FROM elibrary.verifikasi_anggota
                WHERE nim = ?
                """, (rs, rowNum) -> new VerificationRow(rs.getString("id"), rs.getBytes("payload_terenkripsi")), nim);
        if (rows.isEmpty()) {
            return null;
        }
        VerificationRow row = rows.getFirst();
        return vault.decryptBytes(nim, row.id(), row.payload());
    }

    void submitVerification(String memberKey, String nik, String address, String contactName,
            String contactPhone, VerificationVault vault) throws IOException {
        String nim = stripPrefix(memberKey);
        String requestId = UUID.randomUUID().toString();
        Verification details = new Verification(requestId, nik, address, contactName, contactPhone);
        byte[] encrypted = vault.encryptBytes(nim, details, true);
        byte[] sidikNik = vault.nikFingerprint(nik, true);
        tx.executeWithoutResult(status -> {
            jdbc.update("""
                    INSERT INTO elibrary.verifikasi_anggota
                        (id, nim, payload_terenkripsi, sidik_nik, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
                    VALUES (?::uuid, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP, NULL, NULL)
                    ON CONFLICT (nim) DO UPDATE
                    SET id = EXCLUDED.id,
                        payload_terenkripsi = EXCLUDED.payload_terenkripsi,
                        sidik_nik = EXCLUDED.sidik_nik,
                        status = 'PENDING',
                        diajukan_pada = CURRENT_TIMESTAMP,
                        diperiksa_pada = NULL,
                        diperiksa_oleh = NULL
                    """, requestId, nim, encrypted, sidikNik);
        });
    }

    void reviewVerification(String actorKey, String memberKey, String requestId, boolean approve) {
        String nim = stripPrefix(memberKey);
        String staffKode = resolveStaffKode(actorKey);
        tx.executeWithoutResult(status -> {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT id::text AS id, sidik_nik, status
                    FROM elibrary.verifikasi_anggota
                    WHERE nim = ?
                    FOR UPDATE
                    """, nim);
            if (rows.isEmpty()) {
                throw new Rule("Pengajuan sudah berubah atau tidak tersedia untuk diperiksa.");
            }
            Map<String, Object> row = rows.getFirst();
            if (!"PENDING".equals(row.get("status")) || !requestId.equals(row.get("id"))) {
                throw new Rule("Pengajuan sudah berubah atau tidak tersedia untuk diperiksa.");
            }
            if (approve) {
                byte[] sidikNik = (byte[]) row.get("sidik_nik");
                Integer dup = jdbc.queryForObject("""
                        SELECT count(*) FROM elibrary.verifikasi_anggota
                        WHERE sidik_nik = ? AND status = 'VERIFIED' AND nim <> ?
                        """, Integer.class, sidikNik, nim);
                if (dup != null && dup > 0) {
                    throw new Rule("NIK sudah digunakan oleh akun terverifikasi lain.");
                }
            }
            String nextStatus = approve ? VerificationStatus.VERIFIED.name() : VerificationStatus.REJECTED.name();
            try {
                jdbc.update("""
                        UPDATE elibrary.verifikasi_anggota
                        SET status = ?, diperiksa_pada = GREATEST(CURRENT_TIMESTAMP, diajukan_pada), diperiksa_oleh = ?
                        WHERE nim = ? AND id = ?::uuid
                        """, nextStatus, staffKode, nim, requestId);
            } catch (DuplicateKeyException e) {
                throw new Rule("NIK sudah digunakan oleh akun terverifikasi lain.");
            }
        });
    }

    void saveBook(String id, String title, String author, String genre, int stock, String description) {
        tx.executeWithoutResult(status -> {
            List<String> genreIds = jdbc.queryForList(
                    "SELECT id FROM elibrary.kategori_buku WHERE nama = ?", String.class, genre);
            if (genreIds.isEmpty()) {
                throw new Rule("Isi judul, penulis, kategori, dan stok dengan benar.");
            }
            String kategoriId = genreIds.getFirst();
            Book previous = id.isBlank() ? null : findActiveBook(id);
            String summary = description;
            if (summary == null) {
                summary = previous == null ? BookDescriptions.forBook(title, author) : previous.description();
            }
            if ((description != null || previous == null) && (summary.isBlank() || summary.length() > 1200)) {
                throw new Rule("Isi deskripsi buku dengan maksimal 1.200 karakter.");
            }
            if (previous != null) {
                int checkedOut = countCheckedOut(previous.id());
                if (stock < checkedOut) {
                    throw new Rule("Stok total tidak boleh kurang dari jumlah eksemplar yang masih dipinjam.");
                }
                jdbc.update("""
                        UPDATE elibrary.buku
                        SET kategori_id = ?, judul = ?, penulis = ?, deskripsi = ?, stok_total = ?
                        WHERE id = ?
                        """, kategoriId, title, author, summary, stock, previous.id());
            } else {
                String bookId = UUID.randomUUID().toString();
                jdbc.update("""
                        INSERT INTO elibrary.buku (id, kategori_id, judul, penulis, deskripsi, stok_total, indeks_sampul, diarsipkan)
                        VALUES (?, ?, ?, ?, ?, ?, 0, false)
                        """, bookId, kategoriId, title, author, summary, stock);
            }
        });
    }

    void archiveBook(String id) {
        tx.executeWithoutResult(status -> {
            Book book = findActiveBook(id);
            if (countCheckedOut(book.id()) > 0) {
                throw new Rule("Buku masih dipinjam dan belum bisa diarsipkan.");
            }
            jdbc.update("UPDATE elibrary.buku SET diarsipkan = true WHERE id = ?", book.id());
        });
    }

    void saveGenre(String previous, String name, boolean remove) {
        tx.executeWithoutResult(status -> {
            List<String> genres = jdbc.queryForList("SELECT nama FROM elibrary.kategori_buku ORDER BY nama", String.class);
            if (!previous.isEmpty() && !genres.contains(previous)) {
                throw new Rule("Kategori tidak ditemukan.");
            }
            if (remove) {
                Integer inUse = jdbc.queryForObject("""
                        SELECT count(*) FROM elibrary.buku b
                        JOIN elibrary.kategori_buku k ON k.id = b.kategori_id
                        WHERE k.nama = ?
                        """, Integer.class, previous);
                if (previous.isEmpty() || genres.size() <= 1 || (inUse != null && inUse > 0)) {
                    throw new Rule("Kategori yang masih digunakan atau kategori terakhir tidak bisa dihapus.");
                }
                jdbc.update("DELETE FROM elibrary.kategori_buku WHERE nama = ?", previous);
            } else {
                if (name.isBlank() || name.length() > 45 || name.chars().anyMatch(Character::isISOControl)
                        || genres.stream().anyMatch(g -> !g.equals(previous) && g.equalsIgnoreCase(name))) {
                    throw new Rule("Masukkan nama kategori yang valid dan belum digunakan.");
                }
                if (previous.isEmpty()) {
                    resolveOrCreateGenreId(name);
                } else {
                    jdbc.update("UPDATE elibrary.kategori_buku SET nama = ? WHERE nama = ?", name, previous);
                }
            }
        });
    }

    void saveRules(int days, int rate) {
        jdbc.update("""
                UPDATE elibrary.pengaturan_peminjaman
                SET durasi_hari = ?, tarif_denda_harian = ?
                WHERE satu_baris
                """, days, rate);
    }

    void toggleSaved(String memberKey, String bookId) {
        tx.executeWithoutResult(status -> {
            findActiveBook(bookId);
            String nim = stripPrefix(memberKey);
            int deleted = jdbc.update(
                    "DELETE FROM elibrary.buku_tersimpan WHERE nim = ? AND buku_id = ?", nim, bookId);
            if (deleted == 0) {
                jdbc.update("INSERT INTO elibrary.buku_tersimpan (nim, buku_id) VALUES (?, ?)", nim, bookId);
            }
        });
    }

    void borrow(String memberKey, String bookId) {
        tx.executeWithoutResult(status -> {
            Account account = account(memberKey);
            if (account == null || account.admin() || !account.enabled()) {
                throw new Rule("Pilih anggota yang masih aktif.");
            }
            if (!account.canBorrow()) {
                throw new Rule("Peminjaman tersedia setelah verifikasi anggota disetujui petugas.");
            }
            Book book = findActiveBook(bookId);
            String nim = account.number();
            Integer existing = jdbc.queryForObject("""
                    SELECT count(*) FROM elibrary.peminjaman
                    WHERE buku_id = ? AND nim = ? AND status <> 'RETURNED'
                    """, Integer.class, book.id(), nim);
            if (existing != null && existing > 0) {
                throw new Rule("Buku ini sudah ada di peminjaman aktif Anda.");
            }
            if ((book.stock() - countCheckedOut(book.id())) < 1) {
                throw new Rule("Semua eksemplar sedang dipinjam.");
            }
            Map<String, Object> rules = jdbc.queryForMap(
                    "SELECT durasi_hari, tarif_denda_harian FROM elibrary.pengaturan_peminjaman WHERE satu_baris");
            int loanDays = ((Number) rules.get("durasi_hari")).intValue();
            int fineRate = ((Number) rules.get("tarif_denda_harian")).intValue();
            LocalDate start = Library.today();
            String loanId = UUID.randomUUID().toString();
            try {
                jdbc.update("""
                        INSERT INTO elibrary.peminjaman
                            (id, buku_id, nim, tanggal_pinjam, tanggal_jatuh_tempo, tarif_denda_harian, status)
                        VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE')
                        """, loanId, book.id(), nim, Date.valueOf(start), Date.valueOf(start.plusDays(loanDays)), fineRate);
            } catch (DataAccessException e) {
                throw new Rule(extractDbRuleMessage(e, "Peminjaman gagal dicatat."));
            }
        });
    }

    void requestReturn(String memberKey, String loanId) {
        String nim = stripPrefix(memberKey);
        int updated = jdbc.update("""
                UPDATE elibrary.peminjaman
                SET status = 'REQUESTED'
                WHERE id = ? AND nim = ? AND status = 'ACTIVE'
                """, loanId, nim);
        if (updated == 0) {
            throw new Rule("Peminjaman aktif tidak ditemukan.");
        }
    }

    void confirmReturn(String actorKey, String loanId, boolean inPerson) {
        String staffKode = resolveStaffKode(actorKey);
        tx.executeWithoutResult(status -> {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT status, tanggal_pinjam
                    FROM elibrary.peminjaman
                    WHERE id = ?
                    FOR UPDATE
                    """, loanId);
            if (rows.isEmpty()) {
                throw new Rule("Pengajuan pengembalian tidak ditemukan.");
            }
            String currentStatus = (String) rows.getFirst().get("status");
            if ("RETURNED".equals(currentStatus) || (!inPerson && !"REQUESTED".equals(currentStatus))) {
                throw new Rule("Pengajuan pengembalian tidak ditemukan.");
            }
            LocalDate start = ((Date) rows.getFirst().get("tanggal_pinjam")).toLocalDate();
            LocalDate returned = Library.today();
            if (returned.isBefore(start)) {
                returned = start;
            }
            jdbc.update("""
                    UPDATE elibrary.peminjaman
                    SET status = 'RETURNED', tanggal_kembali = ?, diterima_oleh = ?
                    WHERE id = ?
                    """, Date.valueOf(returned), staffKode, loanId);
        });
    }

    void payFine(String actorKey, String loanId) {
        String staffKode = resolveStaffKode(actorKey);
        tx.executeWithoutResult(status -> {
            List<Map<String, Object>> rows = jdbc.queryForList("""
                    SELECT p.status, p.tanggal_jatuh_tempo, p.tanggal_kembali, p.tarif_denda_harian,
                           d.peminjaman_id IS NOT NULL AS paid
                    FROM elibrary.peminjaman p
                    LEFT JOIN elibrary.pembayaran_denda d ON d.peminjaman_id = p.id
                    WHERE p.id = ?
                    """, loanId);
            if (rows.isEmpty() || !"RETURNED".equals(rows.getFirst().get("status"))) {
                throw new Rule("Konfirmasi pengembalian buku sebelum mencatat pembayaran.");
            }
            Map<String, Object> row = rows.getFirst();
            Date dueDate = (Date) row.get("tanggal_jatuh_tempo");
            Date returnedDate = (Date) row.get("tanggal_kembali");
            int rate = ((Number) row.get("tarif_denda_harian")).intValue();
            boolean paid = Boolean.TRUE.equals(row.get("paid"));
            if (returnedDate == null || !returnedDate.toLocalDate().isAfter(dueDate.toLocalDate())
                    || rate <= 0 || paid) {
                throw new Rule("Denda belum dibayar tidak ditemukan.");
            }
            LocalDate payDate = Library.today();
            if (payDate.isBefore(returnedDate.toLocalDate())) {
                payDate = returnedDate.toLocalDate();
            }
            jdbc.update("""
                    INSERT INTO elibrary.pembayaran_denda (peminjaman_id, tanggal_bayar, diterima_oleh)
                    VALUES (?, ?, ?)
                    """, loanId, Date.valueOf(payDate), staffKode);
        });
    }

    void suggest(String memberKey, String title, String author, String reason) {
        String nim = stripPrefix(memberKey);
        String id = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO elibrary.usulan_buku (id, nim, judul, penulis, alasan, status, diajukan_pada)
                VALUES (?::uuid, ?, ?, ?, ?, 'Menunggu', CURRENT_TIMESTAMP)
                """, id, nim, title, author, reason);
    }

    void reviewSuggestion(String actorKey, String id, String decision) {
        if (!List.of("Disetujui", "Ditolak").contains(decision)) {
            throw new Rule("Usulan ini sudah ditinjau atau tidak tersedia.");
        }
        String staffKode = resolveStaffKode(actorKey);
        int updated;
        try {
            updated = jdbc.update("""
                    UPDATE elibrary.usulan_buku
                    SET status = ?, diperiksa_pada = GREATEST(CURRENT_TIMESTAMP, diajukan_pada), diperiksa_oleh = ?
                    WHERE id = ?::uuid AND status = 'Menunggu'
                    """, decision, staffKode, id);
        } catch (DataAccessException e) {
            updated = 0;
        }
        if (updated == 0) {
            throw new Rule("Usulan ini sudah ditinjau atau tidak tersedia.");
        }
    }

    private Book findActiveBook(String id) {
        List<Book> list = jdbc.query("""
                SELECT b.id, b.judul, b.penulis, k.nama AS kategori, b.stok_total, b.indeks_sampul, b.diarsipkan, b.deskripsi
                FROM elibrary.buku b
                JOIN elibrary.kategori_buku k ON k.id = b.kategori_id
                WHERE b.id = ? AND NOT b.diarsipkan
                """, (rs, rowNum) -> mapBook(rs), id);
        if (list.isEmpty()) {
            throw new Rule("Buku tidak ditemukan di katalog.");
        }
        return list.getFirst();
    }

    private int countCheckedOut(String bookId) {
        Integer count = jdbc.queryForObject("""
                SELECT count(*) FROM elibrary.peminjaman
                WHERE buku_id = ? AND status <> 'RETURNED'
                """, Integer.class, bookId);
        return count == null ? 0 : count;
    }

    private String resolveStaffKode(String actorKey) {
        if (actorKey != null && !actorKey.isBlank()) {
            String kode = stripPrefix(actorKey);
            Integer count = jdbc.queryForObject(
                    "SELECT count(*) FROM elibrary.petugas WHERE kode = ?", Integer.class, kode);
            if (count != null && count > 0) {
                return kode;
            }
        }
        return Library.ADMIN_NUMBER;
    }

    private String resolveOrCreateGenreId(String name) {
        List<String> existing = jdbc.queryForList(
                "SELECT id FROM elibrary.kategori_buku WHERE lower(nama) = lower(?)", String.class, name);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }
        String base = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isEmpty()) {
            base = "kategori";
        }
        String candidate = base.length() > 30 ? base.substring(0, 30) : base;
        int suffix = 2;
        while (genreIdExists(candidate)) {
            String tail = "-" + suffix++;
            int maxBase = Math.max(1, 30 - tail.length());
            candidate = (base.length() > maxBase ? base.substring(0, maxBase) : base) + tail;
        }
        jdbc.update("INSERT INTO elibrary.kategori_buku (id, nama) VALUES (?, ?) ON CONFLICT (id) DO NOTHING",
                candidate, name);
        return candidate;
    }

    private boolean genreIdExists(String id) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM elibrary.kategori_buku WHERE id = ?", Integer.class, id);
        return count != null && count > 0;
    }

    private PasswordPair hashPassword(String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        return new PasswordPair(salt, pbkdf2(password, salt));
    }

    private static boolean passwordMatches(byte[] salt, byte[] hash, String password) {
        return password.length() <= 100 && MessageDigest.isEqual(pbkdf2(password, salt), hash);
    }

    private static byte[] pbkdf2(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 210_000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }

    private static Book mapBook(ResultSet rs) throws SQLException {
        return new Book(
                rs.getString("id"),
                rs.getString("judul"),
                rs.getString("penulis"),
                rs.getString("kategori"),
                rs.getInt("stok_total"),
                rs.getInt("indeks_sampul"),
                rs.getBoolean("diarsipkan"),
                rs.getString("deskripsi"));
    }

    private static LocalDate toLocalDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    private static String extractDbRuleMessage(DataAccessException e, String fallback) {
        Throwable cause = e.getMostSpecificCause();
        String msg = cause == null ? "" : cause.getMessage();
        if (msg != null && !msg.isBlank()) {
            int lineEnd = msg.indexOf('\n');
            String firstLine = lineEnd > 0 ? msg.substring(0, lineEnd) : msg;
            if (firstLine.startsWith("ERROR: ")) {
                return firstLine.substring("ERROR: ".length()).trim();
            }
        }
        return fallback;
    }

    static List<String> ids(Properties properties, String name) {
        String value = properties.getProperty(name, "");
        return value.isEmpty() ? List.of() : List.of(value.split(","));
    }

    private record LoanRow(Loan loan, int fineRate, LocalDate returnedDate, boolean paid) {}
    private record AuthRow(String key, String number, String name, String email, boolean admin,
            boolean enabled, VerificationStatus verificationStatus, byte[] salt, byte[] hash) {
        Account toAccount() {
            return new Account(key, number, name, email, admin, enabled, verificationStatus);
        }
    }
    private record VerificationRow(String id, byte[] payload) {}
    private record PasswordPair(byte[] salt, byte[] hash) {}
}
