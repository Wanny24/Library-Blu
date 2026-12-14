package elibrary.view;

import static elibrary.view.Html.*;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library.Account;

public final class CardView {
    private static final String QR_SCRIPTS = """
            <script src="/vendor/zxing-browser.min.js" defer></script>
            <script src="/member-cards.js" defer></script>
            """;

    private CardView() {}

    public static String memberCard(ViewContext context, String code) {
        Account student = context.user();
        String card = """
                <section class="membership-card" aria-label="Kartu perpustakaan digital">
                  <div class="membership-identity">
                    <div class="membership-brand">%s <span>E-Library Kampus</span></div>
                    <h2>%s</h2>
                    <dl class="membership-fields">
                      <div><dt>NIM</dt><dd>%s</dd></div>
                      <div><dt>Email</dt><dd>%s</dd></div>
                    </dl>
                  </div>
                  <div class="membership-qr">
                    <div class="qr-frame" data-membership-qr="%s" role="img" aria-label="QR kartu anggota"></div>
                    <code class="membership-code" aria-label="Kode kartu anggota">%s</code>
                    <noscript>Aktifkan JavaScript untuk menampilkan QR. Kode kartu dapat diperiksa secara manual.</noscript>
                  </div>
                </section>
                """.formatted(icon("logo"), escape(student.name()), escape(student.number()), escape(student.email()),
                escape(code), escape(code));
        return dashboard(context, "/profile/card", "Kartu Anggota",
                pageTitle("Kartu Anggota", "Tunjukkan kartu ini kepada petugas saat masuk perpustakaan.", "")
                + card + QR_SCRIPTS);
    }

    public static String validation(ViewContext context, boolean checked, Account member) {
        String form = """
                <section class="panel scan-panel" aria-labelledby="card-scan-heading">
                  <h2 id="card-scan-heading">Periksa kartu anggota</h2>
                  <p class="scan-help">Gunakan kamera, atau pilih kolom kode kartu sebelum memindai dengan scanner QR USB.</p>
                  <div class="scan-camera-controls">
                    <button type="button" class="button secondary" id="start-card-camera" hidden>%s Gunakan kamera</button>
                    <button type="button" class="button secondary" id="stop-card-camera" hidden>Matikan kamera</button>
                  </div>
                  <video class="scan-preview" id="card-camera" playsinline muted autoplay hidden></video>
                  <p id="camera-status" class="scan-help" role="status"></p>
                  <form method="post" action="/admin/cards" class="scan-form" id="card-validation-form">
                    %s
                    <label for="card-code">Kode kartu</label>
                    <div class="scan-input">
                      <input id="card-code" name="code" placeholder="Pindai atau masukkan kode ELK-..." required maxlength="80"
                        autocomplete="off" autocapitalize="none" spellcheck="false">
                      <button class="button primary" type="submit">Validasi</button>
                    </div>
                  </form>
                </section>
                """.formatted(icon("qr"), hidden("csrf", context.csrfToken()));
        return dashboard(context, "/admin/cards", "Validasi Kartu",
                pageTitle("Validasi Kartu", "Periksa status keanggotaan sebelum mengizinkan masuk.", "")
                + (checked ? result(member) : "") + form + QR_SCRIPTS);
    }

    private static String result(Account member) {
        if (member == null) {
            return notice(new ViewContext.Notice("Kartu tidak terdaftar. Akses masuk ditolak.", true));
        }
        boolean active = member.enabled();
        return """
                <section class="panel scan-result" aria-label="Hasil validasi">
                  %s
                  <dl class="membership-fields">
                    <div><dt>Nama anggota</dt><dd>%s</dd></div>
                    <div><dt>NIM</dt><dd>%s</dd></div>
                    <div><dt>Email</dt><dd>%s</dd></div>
                    <div><dt>Verifikasi pinjam</dt><dd>%s</dd></div>
                  </dl>
                </section>
                """.formatted(notice(new ViewContext.Notice(active
                        ? "Anggota terdaftar dan aktif. Boleh masuk."
                        : "Akun anggota nonaktif. Akses masuk ditolak.", !active)),
                escape(member.name()), escape(member.number()), escape(member.email()),
                VerificationView.statusBadge(member.verificationStatus()));
    }
}
