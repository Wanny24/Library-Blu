package elibrary.model;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

final class LibrarySchema {
    private static final List<String> DDL_STATEMENTS = List.of(
            "CREATE SCHEMA IF NOT EXISTS elibrary",
            "SET LOCAL search_path TO elibrary, pg_catalog",
            """
            CREATE TABLE anggota (
                nim varchar(30) PRIMARY KEY CHECK (nim ~ '^[a-zA-Z0-9-]{3,30}$'),
                nama varchar(75) NOT NULL CHECK (btrim(nama) <> ''),
                email varchar(120) NOT NULL CHECK (email ~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$'),
                salt_kata_sandi bytea,
                hash_kata_sandi bytea,
                aktif boolean NOT NULL DEFAULT true,
                kode_qr varchar(36) NOT NULL UNIQUE DEFAULT ('ELK-' || replace(gen_random_uuid()::text, '-', '')),
                terdaftar_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CHECK (kode_qr ~ '^ELK-[a-f0-9]{32}$'),
                CHECK ((salt_kata_sandi IS NULL AND hash_kata_sandi IS NULL) OR
                       (salt_kata_sandi IS NOT NULL AND octet_length(salt_kata_sandi) = 16 AND
                        hash_kata_sandi IS NOT NULL AND octet_length(hash_kata_sandi) = 32))
            )
            """,
            "CREATE UNIQUE INDEX anggota_email_unik ON anggota (lower(email))",
            "CREATE UNIQUE INDEX anggota_nim_unik ON anggota (lower(nim))",
            """
            CREATE TABLE petugas (
                kode varchar(30) PRIMARY KEY CHECK (kode ~ '^[a-zA-Z0-9-]{3,30}$'),
                nama varchar(75) NOT NULL CHECK (btrim(nama) <> ''),
                email varchar(120) NOT NULL CHECK (email ~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$'),
                salt_kata_sandi bytea,
                hash_kata_sandi bytea,
                aktif boolean NOT NULL DEFAULT true,
                dibuat_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                CHECK ((salt_kata_sandi IS NULL AND hash_kata_sandi IS NULL) OR
                       (salt_kata_sandi IS NOT NULL AND octet_length(salt_kata_sandi) = 16 AND
                        hash_kata_sandi IS NOT NULL AND octet_length(hash_kata_sandi) = 32))
            )
            """,
            "CREATE UNIQUE INDEX petugas_email_unik ON petugas (lower(email))",
            "CREATE UNIQUE INDEX petugas_kode_unik ON petugas (lower(kode))",
            """
            CREATE TABLE verifikasi_anggota (
                id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
                nim varchar(30) NOT NULL UNIQUE REFERENCES anggota (nim),
                payload_terenkripsi bytea NOT NULL CHECK (octet_length(payload_terenkripsi) > 28),
                sidik_nik bytea NOT NULL CHECK (octet_length(sidik_nik) = 32),
                status varchar(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'VERIFIED', 'REJECTED')),
                diajukan_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                diperiksa_pada timestamptz,
                diperiksa_oleh varchar(30) REFERENCES petugas (kode) ON UPDATE CASCADE,
                CHECK ((status = 'PENDING' AND diperiksa_pada IS NULL AND diperiksa_oleh IS NULL) OR
                       (status IN ('VERIFIED', 'REJECTED') AND diperiksa_pada IS NOT NULL AND diperiksa_oleh IS NOT NULL)),
                CHECK (diperiksa_pada >= diajukan_pada)
            )
            """,
            "CREATE UNIQUE INDEX nik_terverifikasi_unik ON verifikasi_anggota (sidik_nik) WHERE status = 'VERIFIED'",
            """
            CREATE TABLE kategori_buku (
                id varchar(30) PRIMARY KEY,
                nama varchar(75) NOT NULL CHECK (btrim(nama) <> '')
            )
            """,
            "CREATE UNIQUE INDEX kategori_nama_unik ON kategori_buku (lower(nama))",
            """
            CREATE TABLE buku (
                id varchar(36) PRIMARY KEY DEFAULT gen_random_uuid()::text,
                kategori_id varchar(30) NOT NULL REFERENCES kategori_buku (id),
                judul varchar(120) NOT NULL CHECK (btrim(judul) <> ''),
                penulis varchar(100) NOT NULL CHECK (btrim(penulis) <> ''),
                deskripsi varchar(1200) NOT NULL CHECK (btrim(deskripsi) <> ''),
                stok_total integer NOT NULL CHECK (stok_total BETWEEN 0 AND 999),
                indeks_sampul integer NOT NULL DEFAULT 0 CHECK (indeks_sampul >= 0),
                diarsipkan boolean NOT NULL DEFAULT false
            )
            """,
            "CREATE INDEX buku_kategori_idx ON buku (kategori_id)",
            """
            CREATE TABLE pengaturan_peminjaman (
                satu_baris boolean PRIMARY KEY DEFAULT true CHECK (satu_baris),
                durasi_hari integer NOT NULL DEFAULT 7 CHECK (durasi_hari BETWEEN 1 AND 90),
                tarif_denda_harian integer NOT NULL DEFAULT 1000 CHECK (tarif_denda_harian BETWEEN 0 AND 1000000)
            )
            """,
            """
            CREATE TABLE peminjaman (
                id varchar(36) PRIMARY KEY DEFAULT gen_random_uuid()::text,
                buku_id varchar(36) NOT NULL REFERENCES buku (id),
                nim varchar(30) NOT NULL REFERENCES anggota (nim),
                tanggal_pinjam date NOT NULL DEFAULT ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Jakarta')::date),
                tanggal_jatuh_tempo date NOT NULL,
                tarif_denda_harian integer NOT NULL CHECK (tarif_denda_harian BETWEEN 0 AND 1000000),
                status varchar(9) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REQUESTED', 'RETURNED')),
                tanggal_kembali date,
                diterima_oleh varchar(30) REFERENCES petugas (kode) ON UPDATE CASCADE,
                CHECK (tanggal_jatuh_tempo >= tanggal_pinjam),
                CHECK (tanggal_kembali >= tanggal_pinjam),
                CHECK ((status = 'RETURNED' AND tanggal_kembali IS NOT NULL AND diterima_oleh IS NOT NULL) OR
                       (status <> 'RETURNED' AND tanggal_kembali IS NULL AND diterima_oleh IS NULL))
            )
            """,
            "CREATE UNIQUE INDEX peminjaman_aktif_unik ON peminjaman (buku_id, nim) WHERE status <> 'RETURNED'",
            "CREATE INDEX peminjaman_riwayat_idx ON peminjaman (nim, tanggal_pinjam DESC)",
            """
            CREATE TABLE pembayaran_denda (
                peminjaman_id varchar(36) PRIMARY KEY REFERENCES peminjaman (id),
                tanggal_bayar date NOT NULL DEFAULT ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Jakarta')::date),
                diterima_oleh varchar(30) NOT NULL REFERENCES petugas (kode) ON UPDATE CASCADE
            )
            """,
            """
            CREATE TABLE usulan_buku (
                id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
                nim varchar(30) NOT NULL REFERENCES anggota (nim),
                judul varchar(120) NOT NULL CHECK (btrim(judul) <> ''),
                penulis varchar(100) NOT NULL CHECK (btrim(penulis) <> ''),
                alasan varchar(500) NOT NULL CHECK (btrim(alasan) <> ''),
                status varchar(10) NOT NULL DEFAULT 'Menunggu' CHECK (status IN ('Menunggu', 'Disetujui', 'Ditolak')),
                diajukan_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                diperiksa_pada timestamptz,
                diperiksa_oleh varchar(30) REFERENCES petugas (kode) ON UPDATE CASCADE,
                CHECK ((status = 'Menunggu' AND diperiksa_pada IS NULL AND diperiksa_oleh IS NULL) OR
                       (status <> 'Menunggu' AND diperiksa_pada IS NOT NULL AND diperiksa_oleh IS NOT NULL)),
                CHECK (diperiksa_pada >= diajukan_pada)
            )
            """,
            "CREATE INDEX usulan_anggota_idx ON usulan_buku (nim, diajukan_pada DESC)",
            """
            CREATE TABLE buku_tersimpan (
                nim varchar(30) NOT NULL REFERENCES anggota (nim) ON DELETE CASCADE,
                buku_id varchar(36) NOT NULL REFERENCES buku (id) ON DELETE CASCADE,
                disimpan_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (nim, buku_id)
            )
            """,
            """
            CREATE VIEW v_status_anggota AS
            SELECT a.nim, a.nama, a.email, a.kode_qr, a.aktif,
                   coalesce(v.status, 'UNVERIFIED') AS status_verifikasi,
                   a.aktif AS dapat_masuk,
                   a.aktif AND coalesce(v.status = 'VERIFIED', false) AS dapat_meminjam
            FROM anggota AS a
            LEFT JOIN verifikasi_anggota AS v ON v.nim = a.nim
            """,
            """
            CREATE FUNCTION cek_peminjaman_baru() RETURNS trigger
            LANGUAGE plpgsql SET search_path TO elibrary, pg_catalog AS $$
            DECLARE
                stok integer;
                aturan pengaturan_peminjaman%ROWTYPE;
            BEGIN
                IF NEW.status <> 'ACTIVE' THEN
                    RAISE EXCEPTION 'Peminjaman baru harus berstatus ACTIVE.';
                END IF;

                IF NOT EXISTS (SELECT 1 FROM v_status_anggota WHERE nim = NEW.nim AND dapat_meminjam) THEN
                    RAISE EXCEPTION 'Peminjaman hanya tersedia bagi anggota aktif yang sudah terverifikasi.';
                END IF;

                UPDATE buku SET stok_total = stok_total
                WHERE id = NEW.buku_id AND NOT diarsipkan
                RETURNING stok_total INTO stok;
                IF NOT FOUND THEN
                    RAISE EXCEPTION 'Buku tidak tersedia di katalog.';
                END IF;

                IF stok <= (SELECT count(*) FROM peminjaman WHERE buku_id = NEW.buku_id AND status <> 'RETURNED') THEN
                    RAISE EXCEPTION 'Semua eksemplar sedang dipinjam.';
                END IF;

                SELECT * INTO STRICT aturan FROM pengaturan_peminjaman WHERE satu_baris;
                NEW.tanggal_jatuh_tempo := NEW.tanggal_pinjam + aturan.durasi_hari;
                NEW.tarif_denda_harian := aturan.tarif_denda_harian;
                RETURN NEW;
            END;
            $$
            """,
            """
            CREATE TRIGGER peminjaman_baru BEFORE INSERT ON peminjaman
            FOR EACH ROW EXECUTE FUNCTION cek_peminjaman_baru()
            """,
            """
            CREATE FUNCTION cek_perubahan_peminjaman() RETURNS trigger
            LANGUAGE plpgsql SET search_path TO elibrary, pg_catalog AS $$
            BEGIN
                IF ROW(OLD.id, OLD.buku_id, OLD.nim, OLD.tanggal_pinjam, OLD.tanggal_jatuh_tempo, OLD.tarif_denda_harian)
                   IS DISTINCT FROM
                   ROW(NEW.id, NEW.buku_id, NEW.nim, NEW.tanggal_pinjam, NEW.tanggal_jatuh_tempo, NEW.tarif_denda_harian) THEN
                    RAISE EXCEPTION 'Data awal peminjaman tidak dapat diubah.';
                END IF;

                IF (OLD.status = 'REQUESTED' AND NEW.status = 'ACTIVE') OR
                   (OLD.status = 'RETURNED' AND ROW(OLD.status, OLD.tanggal_kembali) IS DISTINCT FROM
                                                ROW(NEW.status, NEW.tanggal_kembali)) THEN
                    RAISE EXCEPTION 'Status peminjaman tidak dapat dikembalikan ke tahap sebelumnya.';
                END IF;
                RETURN NEW;
            END;
            $$
            """,
            """
            CREATE TRIGGER peminjaman_diubah BEFORE UPDATE ON peminjaman
            FOR EACH ROW EXECUTE FUNCTION cek_perubahan_peminjaman()
            """,
            """
            CREATE FUNCTION cek_perubahan_stok() RETURNS trigger
            LANGUAGE plpgsql SET search_path TO elibrary, pg_catalog AS $$
            DECLARE
                jumlah_dipinjam bigint;
            BEGIN
                SELECT count(*) INTO jumlah_dipinjam
                FROM peminjaman WHERE buku_id = OLD.id AND status <> 'RETURNED';

                IF NEW.stok_total < jumlah_dipinjam OR (NEW.diarsipkan AND jumlah_dipinjam > 0) THEN
                    RAISE EXCEPTION 'Masih ada eksemplar yang dipinjam.';
                END IF;
                RETURN NEW;
            END;
            $$
            """,
            """
            CREATE TRIGGER stok_buku_diubah BEFORE UPDATE OF stok_total, diarsipkan ON buku
            FOR EACH ROW WHEN (OLD.stok_total IS DISTINCT FROM NEW.stok_total OR OLD.diarsipkan IS DISTINCT FROM NEW.diarsipkan)
            EXECUTE FUNCTION cek_perubahan_stok()
            """,
            """
            CREATE FUNCTION cek_pembayaran_denda() RETURNS trigger
            LANGUAGE plpgsql SET search_path TO elibrary, pg_catalog AS $$
            BEGIN
                IF NOT EXISTS (
                    SELECT 1 FROM peminjaman
                    WHERE id = NEW.peminjaman_id AND status = 'RETURNED' AND tarif_denda_harian > 0
                      AND tanggal_kembali > tanggal_jatuh_tempo AND NEW.tanggal_bayar >= tanggal_kembali
                ) THEN
                    RAISE EXCEPTION 'Pembayaran memerlukan peminjaman dengan denda yang sudah dikembalikan.';
                END IF;
                RETURN NEW;
            END;
            $$
            """,
            """
            CREATE TRIGGER pembayaran_dicatat BEFORE INSERT OR UPDATE ON pembayaran_denda
            FOR EACH ROW EXECUTE FUNCTION cek_pembayaran_denda()
            """,
            """
            CREATE VIEW v_stok_buku AS
            SELECT b.id, b.judul, b.penulis, k.nama AS kategori, b.deskripsi, b.indeks_sampul, b.diarsipkan,
                   b.stok_total, b.stok_total - count(p.id) AS stok_tersedia, count(p.id) AS stok_dipinjam
            FROM buku AS b
            JOIN kategori_buku AS k ON k.id = b.kategori_id
            LEFT JOIN peminjaman AS p ON p.buku_id = b.id AND p.status <> 'RETURNED'
            GROUP BY b.id, k.nama
            """,
            """
            CREATE VIEW v_denda AS
            SELECT p.id AS peminjaman_id, p.nim, p.buku_id, p.status AS status_peminjaman,
                   keterlambatan.hari AS hari_terlambat, keterlambatan.hari::bigint * p.tarif_denda_harian AS total_denda,
                   d.peminjaman_id IS NOT NULL AS lunas, d.tanggal_bayar
            FROM peminjaman AS p
            LEFT JOIN pembayaran_denda AS d ON d.peminjaman_id = p.id
            CROSS JOIN LATERAL (
                SELECT coalesce(p.tanggal_kembali, (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Jakarta')::date)
                       - p.tanggal_jatuh_tempo AS hari
            ) AS keterlambatan
            WHERE keterlambatan.hari > 0 AND p.tarif_denda_harian > 0
            """,
            """
            CREATE VIEW v_laporan_transaksi_bulanan AS
            SELECT date_trunc('month', tanggal::timestamp)::date AS bulan,
                   count(*) FILTER (WHERE jenis = 'peminjaman') AS jumlah_peminjaman,
                   count(*) FILTER (WHERE jenis = 'pengembalian') AS jumlah_pengembalian
            FROM (
                SELECT tanggal_pinjam AS tanggal, 'peminjaman' AS jenis FROM peminjaman
                UNION ALL
                SELECT tanggal_kembali, 'pengembalian' FROM peminjaman WHERE status = 'RETURNED'
            ) AS transaksi
            GROUP BY 1
            """,
            "INSERT INTO pengaturan_peminjaman DEFAULT VALUES ON CONFLICT (satu_baris) DO NOTHING"
    );

    private LibrarySchema() {}

    static void ensureInitialized(JdbcTemplate jdbc, TransactionTemplate tx) {
        Boolean exists = jdbc.queryForObject("SELECT to_regclass('elibrary.buku') IS NOT NULL", Boolean.class);
        if (Boolean.TRUE.equals(exists)) {
            jdbc.execute("INSERT INTO elibrary.pengaturan_peminjaman DEFAULT VALUES ON CONFLICT (satu_baris) DO NOTHING");
            return;
        }
        tx.executeWithoutResult(status -> {
            Boolean recheck = jdbc.queryForObject("SELECT to_regclass('elibrary.buku') IS NOT NULL", Boolean.class);
            if (Boolean.TRUE.equals(recheck)) {
                return;
            }
            for (String ddl : DDL_STATEMENTS) {
                jdbc.execute(ddl);
            }
        });
    }
}
