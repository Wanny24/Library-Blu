-- E-Library Kampus. PostgreSQL 14+.
-- Jalankan pada database tujuan. Objek dibuat di skema elibrary.
-- Seluruh akun dan transaksi di bagian data awal adalah data contoh.
-- Akun contoh memiliki kolom kata sandi kosong dan belum dapat dipakai untuk login.

BEGIN;

CREATE SCHEMA elibrary;
SET LOCAL search_path TO elibrary, pg_catalog;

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
);

CREATE UNIQUE INDEX anggota_email_unik ON anggota (lower(email));
CREATE UNIQUE INDEX anggota_nim_unik ON anggota (lower(nim));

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
);

CREATE UNIQUE INDEX petugas_email_unik ON petugas (lower(email));
CREATE UNIQUE INDEX petugas_kode_unik ON petugas (lower(kode));

-- Salt dan hash memakai PBKDF2-HMAC-SHA256 dengan 210.000 iterasi seperti aplikasi Java.
-- Satu pengajuan terkini per anggota. Data NIK, alamat, nama dan telepon kontak
-- darurat disimpan dalam payload AES-256-GCM. Sidik NIK memakai HMAC-SHA256.
-- Aplikasi perlu menyimpan kunci enkripsi dan HMAC di luar database.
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
);

CREATE UNIQUE INDEX nik_terverifikasi_unik ON verifikasi_anggota (sidik_nik) WHERE status = 'VERIFIED';

CREATE TABLE kategori_buku (
    id varchar(30) PRIMARY KEY,
    nama varchar(75) NOT NULL CHECK (btrim(nama) <> '')
);

CREATE UNIQUE INDEX kategori_nama_unik ON kategori_buku (lower(nama));

CREATE TABLE buku (
    id varchar(36) PRIMARY KEY DEFAULT gen_random_uuid()::text,
    kategori_id varchar(30) NOT NULL REFERENCES kategori_buku (id),
    judul varchar(120) NOT NULL CHECK (btrim(judul) <> ''),
    penulis varchar(100) NOT NULL CHECK (btrim(penulis) <> ''),
    deskripsi varchar(1200) NOT NULL CHECK (btrim(deskripsi) <> ''),
    stok_total integer NOT NULL CHECK (stok_total BETWEEN 0 AND 999),
    indeks_sampul integer NOT NULL DEFAULT 0 CHECK (indeks_sampul >= 0),
    diarsipkan boolean NOT NULL DEFAULT false
);

CREATE INDEX buku_kategori_idx ON buku (kategori_id);

CREATE TABLE pengaturan_peminjaman (
    satu_baris boolean PRIMARY KEY DEFAULT true CHECK (satu_baris),
    durasi_hari integer NOT NULL DEFAULT 7 CHECK (durasi_hari BETWEEN 1 AND 90),
    tarif_denda_harian integer NOT NULL DEFAULT 1000 CHECK (tarif_denda_harian BETWEEN 0 AND 1000000)
);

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
);

CREATE UNIQUE INDEX peminjaman_aktif_unik ON peminjaman (buku_id, nim) WHERE status <> 'RETURNED';
CREATE INDEX peminjaman_riwayat_idx ON peminjaman (nim, tanggal_pinjam DESC);

CREATE TABLE pembayaran_denda (
    peminjaman_id varchar(36) PRIMARY KEY REFERENCES peminjaman (id),
    tanggal_bayar date NOT NULL DEFAULT ((CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Jakarta')::date),
    diterima_oleh varchar(30) NOT NULL REFERENCES petugas (kode) ON UPDATE CASCADE
);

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
);

CREATE INDEX usulan_anggota_idx ON usulan_buku (nim, diajukan_pada DESC);

CREATE TABLE buku_tersimpan (
    nim varchar(30) NOT NULL REFERENCES anggota (nim) ON DELETE CASCADE,
    buku_id varchar(36) NOT NULL REFERENCES buku (id) ON DELETE CASCADE,
    disimpan_pada timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (nim, buku_id)
);

-- Anggota aktif dapat masuk dengan QR. Hanya anggota yang sudah diverifikasi dapat meminjam.
CREATE VIEW v_status_anggota AS
SELECT a.nim, a.nama, a.email, a.kode_qr, a.aktif,
       coalesce(v.status, 'UNVERIFIED') AS status_verifikasi,
       a.aktif AS dapat_masuk,
       a.aktif AND coalesce(v.status = 'VERIFIED', false) AS dapat_meminjam
FROM anggota AS a
LEFT JOIN verifikasi_anggota AS v ON v.nim = a.nim;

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

    -- Tulis baris buku untuk menyelaraskan peminjaman serentak atas eksemplar yang sama.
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
$$;

CREATE TRIGGER peminjaman_baru BEFORE INSERT ON peminjaman
FOR EACH ROW EXECUTE FUNCTION cek_peminjaman_baru();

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
$$;

CREATE TRIGGER peminjaman_diubah BEFORE UPDATE ON peminjaman
FOR EACH ROW EXECUTE FUNCTION cek_perubahan_peminjaman();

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
$$;

CREATE TRIGGER stok_buku_diubah BEFORE UPDATE OF stok_total, diarsipkan ON buku
FOR EACH ROW WHEN (OLD.stok_total IS DISTINCT FROM NEW.stok_total OR OLD.diarsipkan IS DISTINCT FROM NEW.diarsipkan)
EXECUTE FUNCTION cek_perubahan_stok();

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
$$;

CREATE TRIGGER pembayaran_dicatat BEFORE INSERT OR UPDATE ON pembayaran_denda
FOR EACH ROW EXECUTE FUNCTION cek_pembayaran_denda();

CREATE VIEW v_stok_buku AS
SELECT b.id, b.judul, b.penulis, k.nama AS kategori, b.deskripsi, b.indeks_sampul, b.diarsipkan,
       b.stok_total, b.stok_total - count(p.id) AS stok_tersedia, count(p.id) AS stok_dipinjam
FROM buku AS b
JOIN kategori_buku AS k ON k.id = b.kategori_id
LEFT JOIN peminjaman AS p ON p.buku_id = b.id AND p.status <> 'RETURNED'
GROUP BY b.id, k.nama;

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
WHERE keterlambatan.hari > 0 AND p.tarif_denda_harian > 0;

CREATE VIEW v_laporan_transaksi_bulanan AS
SELECT date_trunc('month', tanggal::timestamp)::date AS bulan,
       count(*) FILTER (WHERE jenis = 'peminjaman') AS jumlah_peminjaman,
       count(*) FILTER (WHERE jenis = 'pengembalian') AS jumlah_pengembalian
FROM (
    SELECT tanggal_pinjam AS tanggal, 'peminjaman' AS jenis FROM peminjaman
    UNION ALL
    SELECT tanggal_kembali, 'pengembalian' FROM peminjaman WHERE status = 'RETURNED'
) AS transaksi
GROUP BY 1;

-- Data awal untuk mencoba katalog, kartu anggota, verifikasi, dan transaksi.
INSERT INTO petugas (kode, nama, email, aktif, dibuat_pada) VALUES
    ('ADM001', 'Admin Perpustakaan (Demo)', 'admin@example.test', true, CURRENT_TIMESTAMP - interval '120 days'),
    ('PTG002', 'Hana (Demo)', 'hana@example.test', true, CURRENT_TIMESTAMP - interval '100 days'),
    ('PTG003', 'Dimas (Demo)', 'dimas@example.test', false, CURRENT_TIMESTAMP - interval '80 days');

INSERT INTO anggota (nim, nama, email, terdaftar_pada) VALUES
    ('2022010010', 'Wanny (Demo)', 'wanny@example.test', CURRENT_TIMESTAMP - interval '62 days'),
    ('2022010008', 'Alya (Demo)', 'alya@example.test', CURRENT_TIMESTAMP - interval '47 days'),
    ('2022010025', 'Fajar (Demo)', 'fajar@example.test', CURRENT_TIMESTAMP - interval '3 days'),
    ('2022010031', 'Dewi (Demo)', 'dewi@example.test', CURRENT_TIMESTAMP - interval '8 days'),
    ('2022010038', 'Rafi (Demo)', 'rafi@example.test', CURRENT_TIMESTAMP);

-- Payload contoh berisi data fiktif. Formatnya nonce 12 byte, ciphertext, dan tag 16 byte.
-- AAD memakai nim:id_pengajuan. Urutan payload mengikuti empat nilai writeUTF di Java.
-- Kunci publik khusus contoh (hex):
-- AES  c821cc1146e4ee9c7dc0acbae3cb8e8201de089666b6900997d2e0af266f5fb2
-- HMAC 9fa04ab7513070612b156645ac98fb3973c786337314090df4f5f10a482a1a6c
INSERT INTO verifikasi_anggota
    (id, nim, payload_terenkripsi, sidik_nik, status, diajukan_pada, diperiksa_pada, diperiksa_oleh)
VALUES
    ('9588cc68-3013-4232-b4ea-81da8c5d79ba', '2022010010',
     decode('cmD/dIKlM4Q4tcGPZCIN9BWin8nVaLrYUr3F1XWx+u7dYYEQVDz+7G8FfoJ0xu52wdqDnmD02AxrylhUDlsiWQXGQRRNnwkFb9fKDpi5wVuSDhGx3hF1vcm7PSc=', 'base64'),
     decode('e7290349472719ed3a91272a0c80ed41a7c4c54ea94c0f17eec48a60874a5a74', 'hex'),
     'VERIFIED', CURRENT_TIMESTAMP - interval '60 days', CURRENT_TIMESTAMP - interval '59 days', 'ADM001'),
    ('09d13b9d-4483-456f-a197-ff48a57f6d16', '2022010008',
     decode('XFzj7OXdwrqDnu4DmtaerSmkJPsiQRyjD9iBe1gFL+DHo49spgXqQfxwDQ2necynzpsfvXWdzU9ACAE2heScm4lExW2B17+CQr1xQBAVgvXxTTzN+iDrMP7+BQ==', 'base64'),
     decode('e5e35893baed8287669022115945999a03d6ad01bae2fb31484b4f6b9a7c3244', 'hex'),
     'VERIFIED', CURRENT_TIMESTAMP - interval '45 days', CURRENT_TIMESTAMP - interval '44 days', 'PTG002'),
    ('70389c8e-3dff-40bb-bb93-bfa56963bdcb', '2022010025',
     decode('m5iJQopDCIA38M5D1LV6EaKTGL3VMCryoXIHNyKS8SowB97WlO/GkwTCS6NMPF7UbWvhNpOa2EPwl46X3QwFZHsjO1b4DHy2WSIjIGEW3XpPGg+zFjRCi/YTU8w=', 'base64'),
     decode('94f307677ac19c49bf94614515418509483b4b2edb792ffb2364830e96f42125', 'hex'),
     'PENDING', CURRENT_TIMESTAMP - interval '1 day', NULL, NULL),
    ('29ccf8fe-7fba-436e-a4c0-0cbbf50f9c36', '2022010031',
     decode('QCMMb8WmEDrzHx7Da3j5UneMPs1VO8OAXezNwfzPTx22zH1k8qQtCA16tes1GgMd9yJ8Bu90KJHphgZrS9+IeEOOrWRW5TV0kOlH0nIoFXcQ5P6Q2aj6OtgTfg==', 'base64'),
     decode('bcd996c93945bd71e93e4cf40d9d7b2994ce4e8bbccbab35d0c9b42b55c4e619', 'hex'),
     'REJECTED', CURRENT_TIMESTAMP - interval '6 days', CURRENT_TIMESTAMP - interval '5 days', 'PTG002');

INSERT INTO kategori_buku (id, nama) VALUES
    ('fiksi', 'Fiksi'),
    ('nonfiksi', 'Nonfiksi'),
    ('pengembangan-diri', 'Pengembangan Diri'),
    ('sains', 'Sains'),
    ('teknologi', 'Teknologi');

INSERT INTO buku (id, kategori_id, judul, penulis, deskripsi, stok_total, indeks_sampul) VALUES
    ('1', 'fiksi', 'Laskar Pelangi', 'Andrea Hirata',
     'Kisah persahabatan Ikal dan teman-temannya di sebuah sekolah kecil di Belitung, beserta upaya guru mereka mempertahankan kesempatan belajar.', 5, 0),
    ('2', 'fiksi', 'Laut Bercerita', 'Leila S. Chudori',
     'Kisah aktivis mahasiswa pada akhir Orde Baru dan keluarga yang mencari jawaban atas penghilangan paksa.', 4, 1),
    ('3', 'fiksi', 'Bumi Manusia', 'Pramoedya Ananta Toer',
     'Hubungan Minke dan Annelies mempertemukan mereka dengan hukum dan hierarki masyarakat kolonial Hindia Belanda.', 3, 2),
    ('4', 'pengembangan-diri', 'Filosofi Teras', 'Henry Manampiring',
     'Pengantar Stoikisme melalui contoh sehari-hari, termasuk cara mengenali hal yang berada dalam kendali kita.', 6, 3),
    ('5', 'pengembangan-diri', 'Atomic Habits', 'James Clear',
     'Panduan membentuk kebiasaan melalui langkah kecil dan menata lingkungan agar perilaku baik mudah diulang.', 4, 4),
    ('6', 'sains', 'Kosmos', 'Carl Sagan',
     'Penjelajahan sejarah astronomi, perkembangan kehidupan, dan tempat manusia di alam semesta.', 2, 5),
    ('7', 'nonfiksi', 'Sapiens', 'Yuval Noah Harari',
     'Tinjauan sejarah Homo sapiens dari masyarakat pemburu-peramu hingga dunia modern dan kemampuan manusia bekerja sama.', 3, 6),
    ('8', 'pengembangan-diri', 'Ikigai', 'Héctor García & Francesc Miralles',
     'Pembahasan tentang tujuan hidup melalui rutinitas, hubungan sosial, dan kebiasaan warga Okinawa.', 3, 7),
    ('clean-code', 'teknologi', 'Clean Code', 'Robert C. Martin',
     'Panduan membuat program yang mudah dibaca dan dirawat, termasuk penamaan, pembagian fungsi, pengujian, dan refaktor.', 3, 10),
    ('algoritma', 'teknologi', 'Algoritma dan Struktur Data', 'Rinaldi Munir',
     'Pengenalan langkah penyelesaian masalah, dasar pencarian dan pengurutan, serta pemilihan struktur data.', 6, 11),
    ('basis-data', 'teknologi', 'Basis Data', 'Abdul Kadir',
     'Dasar penyusunan data dalam tabel, hubungan melalui kunci, dan pencarian informasi dalam basis data.', 4, 12),
    ('dasar-pemrograman', 'teknologi', 'Dasar Pemrograman', 'Budi Raharjo',
     'Panduan menerjemahkan masalah menjadi program menggunakan variabel, percabangan, perulangan, dan fungsi.', 5, 13),
    ('sistem-basis-data', 'teknologi', 'Sistem Basis Data', 'Kusrini',
     'Pengenalan sistem pengelola basis data, pemodelan hubungan antardata, dan normalisasi tabel.', 5, 14);

INSERT INTO pengaturan_peminjaman DEFAULT VALUES;

WITH kalender AS (SELECT (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Jakarta')::date AS hari_ini)
INSERT INTO peminjaman (id, buku_id, nim, tanggal_pinjam)
SELECT contoh.id, contoh.buku_id, contoh.nim, kalender.hari_ini - contoh.hari_lalu
FROM kalender CROSS JOIN (VALUES
    ('PJ-0158', 'clean-code', '2022010010', 2),
    ('PJ-0157', 'basis-data', '2022010008', 12),
    ('PJ-0156', 'algoritma', '2022010008', 10),
    ('PJ-0155', 'dasar-pemrograman', '2022010010', 20),
    ('PJ-0154', 'sistem-basis-data', '2022010008', 27),
    ('PJ-0153', '2', '2022010010', 35)
) AS contoh(id, buku_id, nim, hari_lalu);

UPDATE peminjaman SET status = 'REQUESTED' WHERE id = 'PJ-0157';
UPDATE peminjaman SET status = 'RETURNED', tanggal_kembali = tanggal_jatuh_tempo + 3, diterima_oleh = 'PTG002'
WHERE id IN ('PJ-0155', 'PJ-0154');
UPDATE peminjaman SET status = 'RETURNED', tanggal_kembali = tanggal_jatuh_tempo - 1, diterima_oleh = 'ADM001'
WHERE id = 'PJ-0153';

INSERT INTO pembayaran_denda (peminjaman_id, tanggal_bayar, diterima_oleh)
SELECT id, tanggal_kembali, 'PTG002' FROM peminjaman WHERE id = 'PJ-0155';

INSERT INTO usulan_buku (nim, judul, penulis, alasan, status, diajukan_pada, diperiksa_pada, diperiksa_oleh) VALUES
    ('2022010010', 'The Pragmatic Programmer', 'David Thomas & Andrew Hunt',
     'Referensi untuk mata kuliah rekayasa perangkat lunak.', 'Menunggu', CURRENT_TIMESTAMP, NULL, NULL),
    ('2022010008', 'Designing Data-Intensive Applications', 'Martin Kleppmann',
     'Referensi untuk mempelajari sistem data terdistribusi.', 'Disetujui',
     CURRENT_TIMESTAMP - interval '10 days', CURRENT_TIMESTAMP - interval '8 days', 'ADM001'),
    ('2022010025', 'Deep Work', 'Cal Newport',
     'Bahan bacaan tambahan untuk manajemen waktu belajar.', 'Ditolak',
     CURRENT_TIMESTAMP - interval '7 days', CURRENT_TIMESTAMP - interval '5 days', 'PTG002');

INSERT INTO buku_tersimpan (nim, buku_id) VALUES
    ('2022010010', 'clean-code'),
    ('2022010010', '5'),
    ('2022010008', 'basis-data');

COMMIT;

-- Contoh kueri:
-- SELECT * FROM elibrary.v_stok_buku WHERE NOT diarsipkan ORDER BY judul;
-- SELECT * FROM elibrary.v_status_anggota ORDER BY nim;
-- SELECT * FROM elibrary.v_denda WHERE NOT lunas ORDER BY peminjaman_id;
-- SELECT * FROM elibrary.v_laporan_transaksi_bulanan ORDER BY bulan;
