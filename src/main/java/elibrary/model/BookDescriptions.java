package elibrary.model;

import static java.util.Map.entry;

import java.util.Locale;
import java.util.Map;

final class BookDescriptions {
    private static final Map<String, String> DEFAULTS = Map.ofEntries(
            entry("laskar pelangi|andrea hirata",
                    "Ikal dan sembilan temannya bersekolah di sebuah SD Muhammadiyah di Belitung yang nyaris ditutup. "
                    + "Novel ini mengikuti persahabatan mereka dan upaya para guru menjaga kesempatan anak-anak itu untuk belajar."),
            entry("laut bercerita|leila s. chudori",
                    "Biru Laut dan kawan-kawannya menjadi aktivis mahasiswa pada tahun-tahun terakhir Orde Baru. "
                    + "Lewat pengalaman mereka dan pencarian keluarga yang ditinggalkan, novel ini menelusuri dampak penghilangan paksa."),
            entry("bumi manusia|pramoedya ananta toer",
                    "Minke, pelajar Jawa di penghujung abad ke-19, jatuh cinta kepada Annelies, putri Nyai Ontosoroh. "
                    + "Hubungan itu mempertemukannya dengan batas-batas yang ditetapkan hukum dan hierarki sosial kolonial."),
            entry("filosofi teras|henry manampiring",
                    "Pengantar Stoikisme lewat contoh sehari-hari. Buku ini mengajak pembaca membedakan peristiwa di luar kendalinya "
                    + "dari sikap dan tindakan yang dapat dipilih saat menghadapi tekanan."),
            entry("atomic habits|james clear",
                    "Panduan membangun kebiasaan lewat langkah kecil yang diulang. James Clear membahas cara menata lingkungan "
                    + "dan rutinitas agar perilaku baik lebih mudah dimulai dan dipertahankan."),
            entry("kosmos|carl sagan",
                    "Perjalanan dari Bumi ke bintang dan galaksi melalui sejarah penemuan ilmiah. Carl Sagan menghubungkan astronomi, "
                    + "perkembangan kehidupan, dan pertanyaan tentang tempat manusia di alam semesta."),
            entry("sapiens|yuval noah harari",
                    "Tinjauan sejarah Homo sapiens dari masyarakat pemburu-peramu hingga zaman modern. Pertanian, uang, agama, "
                    + "dan negara dibahas dalam kaitannya dengan kemampuan manusia bekerja sama dalam kelompok besar."),
            entry("ikigai|héctor garcía & francesc miralles",
                    "Pengenalan konsep Jepang tentang hal yang memberi alasan untuk menjalani hari. Berangkat dari kebiasaan warga Okinawa, "
                    + "buku ini membahas aktivitas harian, hubungan sosial, dan rasa punya tujuan."),
            entry("clean code|robert c. martin",
                    "Panduan menulis program yang mudah dibaca dan dirawat. Topiknya mencakup pemilihan nama, pembagian tanggung jawab fungsi, "
                    + "pengujian, dan perbaikan struktur kode."),
            entry("algoritma dan struktur data|rinaldi munir",
                    "Pengantar menyusun langkah penyelesaian masalah dan memilih cara menyimpan data yang sesuai. Cocok untuk mempelajari "
                    + "dasar pencarian, pengurutan, dan pengorganisasian data."),
            entry("basis data|abdul kadir",
                    "Pengantar untuk memahami cara data disusun dalam tabel dan dihubungkan melalui kunci. Topiknya berguna sebagai dasar "
                    + "merancang penyimpanan data dan menemukan kembali informasi."),
            entry("dasar pemrograman|budi raharjo",
                    "Bacaan awal untuk menerjemahkan persoalan sederhana menjadi program. Topiknya meliputi variabel, kondisi, perulangan, "
                    + "dan pemecahan pekerjaan menjadi fungsi."),
            entry("sistem basis data|kusrini",
                    "Pengantar cara kerja sistem pengelola basis data. Topiknya berkisar dari pemodelan hubungan antardata dan normalisasi "
                    + "hingga penggunaan rancangan tersebut untuk mengelola informasi.")
    );

    private BookDescriptions() {}

    static String forBook(String title, String author) {
        return DEFAULTS.getOrDefault((title + "|" + author).toLowerCase(Locale.ROOT), "");
    }
}
