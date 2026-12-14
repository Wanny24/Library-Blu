package elibrary.view;

import static elibrary.view.Html.*;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library.Account;
import elibrary.model.Library.Verification;
import elibrary.model.Library.VerificationStatus;
import java.util.Comparator;
import java.util.List;

public final class VerificationView {
    private VerificationView() {}

    public static String member(ViewContext context) {
        VerificationStatus status = context.user().verificationStatus();
        String message = switch (status) {
            case UNVERIFIED -> "Verifikasi diperlukan untuk meminjam buku. Kartu anggota tetap bisa digunakan untuk masuk.";
            case PENDING -> "Petugas sedang memeriksa pengajuan Anda. Anda dapat meminjam setelah pengajuan disetujui.";
            case VERIFIED -> "Data Anda sudah disetujui. Anda dapat meminjam buku dari katalog.";
            case REJECTED -> "Pengajuan sebelumnya ditolak. Periksa data Anda, lalu kirim pengajuan baru.";
        };
        String summary = """
                <section class="panel verification-panel">
                  <div class="verification-heading"><h2>Status verifikasi</h2>%s</div>
                  <p>%s</p>
                </section>
                """.formatted(statusBadge(status), message);
        String form = "";
        if (status == VerificationStatus.UNVERIFIED || status == VerificationStatus.REJECTED) {
            form = """
                    <form action="/profile/verification/submit" method="post" class="book-editor verification-panel">
                      <h2>Data verifikasi</h2>%s
                      <label>NIK<input name="nik" inputmode="numeric" autocomplete="off" pattern="[0-9]{16}"
                        maxlength="16" placeholder="Masukkan 16 digit NIK" required></label>
                      <label>Alamat tempat tinggal<textarea name="address" rows="3" autocomplete="street-address"
                        maxlength="500" placeholder="Nama jalan, nomor rumah, kecamatan, dan kota" required></textarea></label>
                      <fieldset class="verification-contact">
                        <legend>Kontak darurat</legend>
                        <div class="field-grid">
                          <label>Nama<input name="contactName" autocomplete="off" maxlength="100"
                            placeholder="Nama orang yang dapat dihubungi" required></label>
                          <label>Nomor telepon<input type="tel" name="contactPhone" autocomplete="off" maxlength="30"
                            placeholder="Nomor telepon kontak darurat" required></label>
                        </div>
                      </fieldset>
                      <div class="editor-actions"><button class="button primary">%s Kirim pengajuan</button></div>
                    </form>
                    """.formatted(hidden("csrf", context.csrfToken()), icon("arrow"));
        }
        String catalog = status == VerificationStatus.VERIFIED
                ? "<a class=\"button primary\" href=\"/catalog\">Buka katalog</a>" : "";
        return dashboard(context, "/profile/verification", "Verifikasi Anggota",
                pageTitle("Verifikasi Anggota", "Lengkapi data ini jika Anda ingin meminjam buku.", catalog)
                + summary + form);
    }

    public static String queue(ViewContext context, List<Account> accounts) {
        List<Account> submitted = accounts.stream()
                .filter(account -> !account.admin() && account.verificationStatus() != VerificationStatus.UNVERIFIED)
                .sorted(Comparator.comparing(account -> account.verificationStatus() != VerificationStatus.PENDING))
                .toList();
        StringBuilder rows = new StringBuilder();
        for (Account account : submitted) {
            rows.append("""
                    <tr><th scope="row">%s</th><td>%s</td><td>%s</td>
                    <td><a class="button secondary small" href="/admin/verification/review?member=%s">%s</a></td></tr>
                    """.formatted(escape(account.number()), escape(account.name()), statusBadge(account.verificationStatus()),
                    encode(account.key()), account.verificationStatus() == VerificationStatus.PENDING ? "Periksa" : "Lihat detail"));
        }
        String list = rows.isEmpty()
                ? empty("shield", "Belum ada pengajuan", "Pengajuan verifikasi dari mahasiswa akan tampil di sini.", "")
                : table("NIM|Nama|Status verifikasi|Aksi", rows.toString());
        return dashboard(context, "/admin/verification", "Verifikasi Anggota",
                pageTitle("Verifikasi Anggota", "Periksa data pengajuan sebelum memberi akses peminjaman.", "") + list);
    }

    public static String review(ViewContext context, Account account, Verification details) {
        String form = account.verificationStatus() == VerificationStatus.PENDING ? """
                <form action="/admin/verification/review" method="post" class="book-editor verification-panel">
                  <h2>Keputusan verifikasi</h2>%s%s%s
                  <p>Cocokkan data dengan identitas mahasiswa sebelum menyetujui.</p>
                  <div class="editor-actions">
                    <button class="button primary" name="decision" value="approve">Setujui</button>
                    <button class="button secondary danger" name="decision" value="reject">Tolak</button>
                  </div>
                </form>
                """.formatted(hidden("csrf", context.csrfToken()), hidden("id", account.key()),
                hidden("requestId", details.requestId())) : "";
        String identity = """
                <section class="panel verification-panel">
                  <div class="verification-heading"><h2>%s</h2>%s</div>
                  <dl class="membership-fields">
                    <div><dt>NIM</dt><dd>%s</dd></div>
                    <div><dt>NIK</dt><dd>%s</dd></div>
                    <div><dt>Alamat tempat tinggal</dt><dd class="verification-address">%s</dd></div>
                    <div><dt>Nama kontak darurat</dt><dd>%s</dd></div>
                    <div><dt>Nomor telepon kontak darurat</dt><dd>%s</dd></div>
                  </dl>
                </section>
                """.formatted(escape(account.name()), statusBadge(account.verificationStatus()), escape(account.number()),
                escape(details.nik()), escape(details.address()), escape(details.contactName()), escape(details.contactPhone()));
        return dashboard(context, "/admin/verification", "Detail Verifikasi",
                pageTitle("Detail Verifikasi", "Data pengajuan anggota.",
                        "<a class=\"button secondary\" href=\"/admin/verification\">Kembali ke pengajuan</a>") + identity + form);
    }

    static String statusBadge(VerificationStatus status) {
        return switch (status) {
            case VERIFIED -> badge("green", "Sudah diverifikasi");
            case PENDING -> badge("gold", "Menunggu pemeriksaan");
            case REJECTED -> badge("red", "Belum diverifikasi · Ditolak");
            case UNVERIFIED -> badge("blue", "Belum diverifikasi");
        };
    }
}
