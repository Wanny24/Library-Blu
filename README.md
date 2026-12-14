# E-Library Kampus

Aplikasi perpustakaan kampus berbahasa Indonesia dengan dashboard Mahasiswa dan Admin/Petugas. Proyek menggunakan Java 21, Spring Boot 4.2, dan Spring MVC. Antarmuka dirender sebagai HTML dengan CSS dan JavaScript lokal.

## Menjalankan di Windows

Dari folder proyek, jalankan perintah berikut di PowerShell.

~~~powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\run.ps1
~~~

Pada penggunaan pertama, Maven Wrapper mengunduh Maven dan dependensi. Setelah Tomcat siap, buka [E-Library Kampus](http://127.0.0.1:8080). Jika port 8080 dipakai aplikasi lain, tambahkan -Port 8090 ke perintah dan buka [port 8090](http://127.0.0.1:8090). Jalankan satu server untuk setiap berkas data.

Untuk membangun dan menjalankan JAR secara terpisah, gunakan perintah berikut.

~~~powershell
.\mvnw.cmd package
java -jar .\target\elibrary.jar
~~~

Konfigurasi port, alamat server, dan lokasi data ada di [application.properties](src/main/resources/application.properties).

## Deploy ke Railway

Gunakan service yang menjalankan server. Jika service bertipe **Website**, pilih tipe **Server** di pengaturan Website. Arahkan **Root Directory** ke folder yang berisi `pom.xml` dan `Dockerfile`. [railway.toml](railway.toml) memilih build Docker dan memeriksa `/login` sebelum deployment menerima trafik.

Pada tab **Variables**, isi `PORT=8080` dan atur `ELIBRARY_ADMIN_PASSWORD` ke kata sandi baru sepanjang 12–100 karakter. Akun awal Petugas memakai ID `ADM001`. Kata sandi awal tersebut disimpan saat pertama kali aplikasi dijalankan. Gunakan target port `8080` untuk domain.

Pasang volume di `/app/data` agar data tersimpan saat deployment diganti. Aplikasi menggunakan profil Railway yang membuka akses jaringan dan menonaktifkan akun demo. Berkas data dan kunci verifikasi lokal dikecualikan dari unggahan dan image.

## Masuk ke aplikasi

Pilih peran, masukkan ID atau email, lalu klik **Masuk**. Tombol **Lupa password?** juga menyediakan pilihan untuk mengisi akun demo pada formulir.

Mahasiswa baru membuat akun melalui **Daftar Mahasiswa** di halaman login. Akun anggota aktif dan mendapat kartu QR untuk masuk. Verifikasi bersifat opsional dan hanya diperlukan untuk meminjam buku. Admin menambahkan akun petugas dan mengedit status Aktif atau Nonaktif dari **Data Petugas**.

| Peran | ID | Email | Kata sandi awal |
| --- | --- | --- | --- |
| Mahasiswa | 2022010010 | anggota@ruangbaca.id | baca123 |
| Petugas | ADM001 | admin@ruangbaca.id | admin123 |

## Struktur proyek (MVC)

~~~text
pom.xml                        Konfigurasi Maven dan Spring Boot
src/main/
|-- java/elibrary/
|   |-- App.java               Titik masuk Spring Boot
|   |-- controller/            Rute Spring MVC dan pengelolaan sesi
|   |-- model/                 Aturan bisnis dan penyimpanan data
|   `-- view/                  Halaman HTML dan komponen
`-- resources/
    |-- application.properties Konfigurasi aplikasi
    `-- static/                CSS, JavaScript, dan gambar
data/                          Data perpustakaan dan kunci verifikasi
~~~

| Bagian | Lokasi pengembangan |
| --- | --- |
| Model | [Library](src/main/java/elibrary/model/Library.java) menangani koleksi, akun, transaksi, dan denda. [LibraryStore](src/main/java/elibrary/model/LibraryStore.java) membaca dan menyimpan data ke file. |
| View | [MemberView](src/main/java/elibrary/view/MemberView.java) untuk beranda dan katalog, [AdminView](src/main/java/elibrary/view/AdminView.java) untuk dashboard dan pengelolaan koleksi, [CirculationView](src/main/java/elibrary/view/CirculationView.java) untuk transaksi dan usulan, serta [AccountView](src/main/java/elibrary/view/AccountView.java) untuk halaman akun. |
| Controller | [AuthController](src/main/java/elibrary/controller/AuthController.java) mengelola masuk, daftar, dan keluar. [MemberController](src/main/java/elibrary/controller/MemberController.java) melayani fitur mahasiswa. [AdminController](src/main/java/elibrary/controller/AdminController.java) melayani administrasi perpustakaan. |

Permintaan `POST /loans/borrow` melewati pemeriksaan sesi, peran, dan token formulir di [WebConfiguration](src/main/java/elibrary/controller/WebConfiguration.java). `MemberController` lalu memanggil `Library.borrow` untuk memvalidasi status verifikasi dan stok.

## Menu Mahasiswa

- **Beranda** menampilkan ringkasan pinjaman, jatuh tempo, denda, usulan, dan rekomendasi.
- **Layanan** adalah dropdown dengan empat menu.
  - **Katalog Buku** menyediakan pencarian, filter kategori, deskripsi, jumlah eksemplar total, tersedia, dan dipinjam, serta fitur simpan dan pinjam buku.
  - **Peminjaman Saya** menampilkan pinjaman berjalan dan menerima pengajuan pengembalian.
  - **Riwayat Peminjaman** menampilkan buku yang pengembaliannya sudah dikonfirmasi.
  - **Denda Saya** menampilkan rincian keterlambatan dan status pembayaran.
- **Usulan Buku** menyediakan formulir pengajuan dan riwayat keputusan.
- **Kartu Anggota** menampilkan QR yang dibuat otomatis untuk akun mahasiswa.
- **Verifikasi Anggota** menerima NIK, alamat tempat tinggal, serta nama dan nomor telepon kontak darurat.
- **Profil Saya** dapat dibuka dari menu akun di kanan atas untuk memperbarui profil dan kata sandi.

## Menu Admin atau Petugas

- **Dashboard** menampilkan statistik, grafik transaksi, dan aktivitas terbaru.
- **Validasi Kartu** tersedia dari tombol **Pindai Kartu** di dashboard. Gunakan kamera browser, scanner QR USB dalam mode keyboard, atau masukkan kode kartu secara manual.
- **Verifikasi Anggota** menampilkan antrean. Petugas memeriksa data yang diajukan dan memilih **Setujui** atau **Tolak**. Mahasiswa yang ditolak dapat mengajukan ulang.
- **Master Data** berisi Data Buku, Kategori Buku, Data Anggota, dan Data Petugas.
- **Transaksi** berisi Peminjaman, Pengembalian, Denda, dan Usulan Buku.
- **Laporan** menyediakan rekap tahunan yang dapat dicetak dari browser.
- **Pengaturan** menyediakan pengaturan profil, kata sandi, durasi pinjam, dan tarif denda.

Peminjaman mengurangi stok tersedia. Setelah petugas mengonfirmasi penerimaan buku, stok tersedia bertambah dan transaksi masuk riwayat. Jika ada denda, petugas dapat mengonfirmasi pembayaran setelah buku dikembalikan.

QR memuat kode unik yang menghubungkan kartu dengan data anggota. Petugas dapat melihat nama, NIM, email, dan keputusan izin masuk setelah kode diperiksa. Anggota lama mendapat kartu saat aplikasi dijalankan. Untuk pemindaian dengan kamera, buka aplikasi melalui localhost atau HTTPS dan izinkan akses kamera di browser. Aplikasi membawa pustaka QR secara lokal. Lisensinya tersedia di [zxing-LICENSES.txt](src/main/resources/static/vendor/zxing-LICENSES.txt).

Peminjaman baru diperbolehkan setelah petugas menyetujui verifikasi. Anggota yang belum terverifikasi masih bisa menggunakan QR dan menyelesaikan pengembalian sebelumnya. Pemeriksaan NIK dilakukan oleh petugas. Data verifikasi dienkripsi di berkas penyimpanan dengan kunci lokal yang dibuat saat pengajuan pertama. Simpan salinan `data/library.properties.verification.key` secara aman saat mencadangkan data yang sudah berisi pengajuan.

Data tersimpan di data/library.properties. Ketika versi ini dijalankan pertama kali, aplikasi menambahkan contoh koleksi teknologi untuk melengkapi rekomendasi dan memuat data katalog serta peminjaman lama. Angka di dashboard dihitung dari data aplikasi.

Ilustrasi kampus, pembaca, sidebar, avatar, dan sampul rekomendasi diambil dari mockup yang diberikan. Sampul ilustrasi katalog lainnya menggunakan aset covers.png yang sudah tersedia.
