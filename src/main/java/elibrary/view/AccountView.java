package elibrary.view;

import static elibrary.view.Html.*;
import static elibrary.view.Layout.brand;
import static elibrary.view.Layout.dashboard;

import elibrary.model.Library;
import java.util.List;
import java.util.Map;

public final class AccountView {
    private AccountView() {}

    public static String login(String message, String role, String identity, boolean demoEnabled) {
        boolean staff = role.equals("staff");
        String content = """
                      <h1 id="login-title">Masuk ke<br>E-Library Kampus</h1>
                      <p class="intro">Akses koleksi buku, ajukan peminjaman, dan kelola perpustakaan secara digital.</p>
                      %s
                      <form action="/login" method="post" id="login-form" class="login-form">
                        <fieldset class="role-tabs" aria-label="Jenis akun">
                          <label><input type="radio" name="role" value="student" %s><span>%s Mahasiswa</span></label>
                          <label><input type="radio" name="role" value="staff" %s><span>%s Petugas</span></label>
                        </fieldset>
                        <div class="login-field">
                          <label for="email" id="identity-label">%s</label>
                          <div class="icon-field">%s<input id="email" name="email" value="%s" placeholder="%s" autocomplete="username" required></div>
                        </div>
                        <div class="login-field">
                          <label for="password">Password</label>
                          <div class="icon-field password-field">%s<input type="password" id="password" name="password" placeholder="Masukkan kata sandi" autocomplete="current-password" required>
                            <button type="button" id="show-password" class="bare" aria-label="Tampilkan kata sandi" aria-pressed="false">%s</button>
                          </div>
                        </div>
                        <div class="login-options">
                          <label><input type="checkbox" name="remember" value="1"> Ingat saya</label>
                          <button type="button" class="text-link" id="forgot-password">Lupa password?</button>
                        </div>
                        <button class="button primary login-submit" type="submit">%s Masuk</button>
                      </form>
                      <p class="auth-switch">Belum punya akun? <a class="text-link" href="/register">Daftar Mahasiswa</a></p>
                """.formatted(errorNotice(message), staff ? "" : "checked", icon("user"), staff ? "checked" : "", icon("users"),
                staff ? "ID Petugas" : "NIM (ID Anggota)", icon("user"), escape(identity),
                staff ? Library.ADMIN_NUMBER : Library.MEMBER_NUMBER, icon("lock"), icon("eye"), icon("arrow"));
        String demo = demoEnabled ? """
                    <div class="demo">
                      <p>Akun demo</p>
                      <button type="button" class="button secondary demo-login" data-role="student" data-id="%s" data-password="%s">Isi akun Mahasiswa</button>
                      <button type="button" class="button secondary demo-login" data-role="staff" data-id="%s" data-password="%s">Isi akun Petugas</button>
                    </div>
                """.formatted(Library.MEMBER_NUMBER, Library.MEMBER_PASSWORD, Library.ADMIN_NUMBER, Library.ADMIN_PASSWORD) : "";
        String help = """
                  <dialog id="password-help" class="help-dialog">
                    <h2>Bantuan kata sandi</h2>
                    <p>Hubungi petugas perpustakaan untuk mengatur ulang kata sandi akun kampus.</p>
                    %s
                    <form method="dialog"><button class="button primary">Tutup</button></form>
                  </dialog>
                """.formatted(demo);
        return accessPage("Masuk", content, help);
    }

    public static String register(String message, String number, String name, String email) {
        String content = """
                  <h1 id="login-title">Daftar Akun<br>Mahasiswa</h1>
                  <p class="intro">Gunakan NIM dan email untuk membuat akun perpustakaan.</p>
                  %s
                  <form action="/register" method="post" class="login-form">
                    <div class="login-field">
                      <label for="register-name">Nama lengkap</label>
                      <div class="icon-field">%s<input id="register-name" name="name" value="%s"
                        placeholder="Contoh: Siti Rahma" maxlength="75" autocomplete="name" required></div>
                    </div>
                    <div class="login-field">
                      <label for="register-number">NIM (ID Anggota)</label>
                      <div class="icon-field">%s<input id="register-number" name="number" value="%s"
                        minlength="3" maxlength="30" pattern="[a-zA-Z0-9\\-]{3,30}" title="Gunakan 3–30 huruf, angka, atau tanda hubung"
                        placeholder="Contoh: 2026010001" autocomplete="username" required></div>
                    </div>
                    <div class="login-field">
                      <label for="register-email">Email</label>
                      <div class="icon-field">%s<input type="email" id="register-email" name="email" value="%s"
                        placeholder="Contoh: siti@kampus.ac.id" maxlength="120" autocomplete="email" required></div>
                    </div>
                    <div class="login-field">
                      <label for="register-password">Kata sandi</label>
                      <div class="icon-field">%s<input type="password" id="register-password" name="password"
                        placeholder="Buat kata sandi" minlength="7" maxlength="100" autocomplete="new-password"
                        aria-describedby="password-length" required></div>
                      <small id="password-length" class="field-hint">Minimal 7 karakter.</small>
                    </div>
                    <div class="login-field">
                      <label for="register-confirmation">Konfirmasi kata sandi</label>
                      <div class="icon-field">%s<input type="password" id="register-confirmation" name="confirmation"
                        placeholder="Ulangi kata sandi" minlength="7" maxlength="100" autocomplete="new-password" required></div>
                    </div>
                    <button class="button primary login-submit" type="submit">%s Daftar</button>
                  </form>
                  <p class="auth-switch">Sudah punya akun? <a class="text-link" href="/login">Masuk</a></p>
                """.formatted(errorNotice(message), icon("user"), escape(name), icon("clipboard"), escape(number),
                icon("mail"), escape(email), icon("lock"), icon("lock"), icon("arrow"));
        return accessPage("Daftar Akun Mahasiswa", content, "");
    }

    private static String accessPage(String title, String content, String dialog) {
        return document(title, """
                <main class="login">
                  <section class="login-panel" aria-labelledby="login-title">
                    %s
                    <div class="login-content">%s</div>
                    <img class="campus-art" src="/campus.webp" alt="">
                  </section>
                  %s
                </main>
                """.formatted(brand("/", false), content, dialog));
    }

    private static String errorNotice(String message) {
        return message.isEmpty() ? "" : notice(new ViewContext.Notice(message, true));
    }

    public static String accounts(ViewContext context, Library.Snapshot data, Map<String, String> query, String path) {
        boolean staff = path.equals("/admin/staff");
        String title = staff ? "Data Petugas" : "Data Anggota";
        List<Library.Account> accounts = data.accounts().stream().filter(account -> account.admin() == staff).toList();
        Library.Account selected = accounts.stream().filter(account -> account.key().equals(query.get("edit"))).findFirst().orElse(null);
        String editor = "";
        if (selected != null || (staff && query.containsKey("baru"))) {
            boolean enabled = selected == null || selected.enabled();
            String statusField = staff ? """
                    <label>Status akun<select name="account_status" required>%s%s</select></label>
                    """.formatted(option("active", "Aktif", enabled), option("inactive", "Nonaktif", !enabled))
                    : "<label class=\"check-line\"><input type=\"checkbox\" name=\"enabled\" value=\"1\" "
                            + (enabled ? "checked" : "") + "> Akun aktif</label>";
            editor = """
                    <form action="%s/save" method="post" class="book-editor" id="form-akun">
                      <h2>%s</h2>%s%s
                      <div class="field-grid">
                        <label>%s<input name="number" value="%s" required maxlength="30" pattern="[a-zA-Z0-9\\-]{3,30}"></label>
                        <label>Nama lengkap<input name="name" value="%s" required maxlength="75"></label>
                        <label>Email<input type="email" name="email" value="%s" required maxlength="120"></label>
                        <label>%s<input type="password" name="password" autocomplete="new-password" minlength="7" maxlength="100" %s></label>
                      </div>
                      %s
                      <div class="editor-actions"><button class="button primary">Simpan akun</button>
                        <a href="%s" class="button secondary">Batal</a></div>
                    </form>
                    """.formatted(path, selected == null ? "Tambah akun" : "Edit akun", hidden("csrf", context.csrfToken()),
                    hidden("id", selected == null ? "" : selected.key()), staff ? "ID Petugas" : "NIM",
                    selected == null ? "" : escape(selected.number()), selected == null ? "" : escape(selected.name()),
                    selected == null ? "" : escape(selected.email()),
                    selected == null ? "Kata sandi" : "Kata sandi baru (opsional)", selected == null ? "required" : "",
                    statusField, path);
        }
        StringBuilder rows = new StringBuilder();
        for (Library.Account account : accounts) {
            rows.append("""
                    <tr><th scope="row">%s</th><td>%s</td><td>%s</td><td>%s</td>
                    %s<td><a class="button secondary small" href="%s?edit=%s#form-akun">Edit</a></td></tr>
                    """.formatted(escape(account.number()), escape(account.name()), escape(account.email()),
                    account.enabled() ? badge("green", "Aktif") : badge("red", "Nonaktif"),
                    staff ? "" : "<td>" + VerificationView.statusBadge(account.verificationStatus()) + "</td>",
                    path, encode(account.key())));
        }
        String newAccount = staff
                ? "<a class=\"button primary\" href=\"/admin/staff?baru=1#form-akun\">" + icon("plus") + " Tambah akun</a>"
                : "";
        return dashboard(context, path, title,
                pageTitle(title, staff ? "Kelola akun dengan akses ke administrasi perpustakaan."
                        : "Kelola akun mahasiswa yang sudah mendaftar.", newAccount)
                + editor + table(staff ? "ID Petugas|Nama|Email|Status akun|Aksi"
                        : "NIM|Nama|Email|Status akun|Status verifikasi|Aksi", rows.toString()));
    }

    public static String settings(ViewContext context, Library.Snapshot data) {
        Library.Account user = context.user();
        String path = user.admin() ? "/admin/settings" : "/profile";
        String title = user.admin() ? "Pengaturan" : "Profil Saya";
        String forms = """
                <div class="settings-grid">
                  <form class="book-editor" action="%s/save" method="post"><h2>Data profil</h2>%s
                    <label>%s<input value="%s" readonly></label>
                    <label>Nama lengkap<input name="name" value="%s" required maxlength="75"></label>
                    <label>Email<input type="email" name="email" value="%s" required maxlength="120"></label>
                    <div class="editor-actions"><button class="button primary">Simpan profil</button></div>
                  </form>
                  <form class="book-editor" action="%s/password" method="post"><h2>Ubah kata sandi</h2>%s
                    <label>Kata sandi saat ini<input type="password" name="current" autocomplete="current-password" required></label>
                    <label>Kata sandi baru<input type="password" name="password" autocomplete="new-password" minlength="7" maxlength="100" required></label>
                    <label>Konfirmasi kata sandi<input type="password" name="confirmation" autocomplete="new-password" required></label>
                    <div class="editor-actions"><button class="button primary">Ubah kata sandi</button></div>
                  </form>
                </div>
                """.formatted(path, hidden("csrf", context.csrfToken()), user.admin() ? "ID Petugas" : "NIM", escape(user.number()),
                escape(user.name()), escape(user.email()), path, hidden("csrf", context.csrfToken()));
        String rules = user.admin() ? """
                <form class="book-editor" action="/admin/settings/rules" method="post">
                  <h2>Aturan peminjaman dan denda</h2>%s
                  <div class="field-grid">
                    <label>Durasi peminjaman (hari)<input type="number" name="days" min="1" max="90" required value="%d"></label>
                    <label>Denda per hari (Rp)<input type="number" name="rate" min="0" max="1000000" required value="%d"></label>
                  </div>
                  <div class="editor-actions"><button class="button primary">Simpan aturan</button></div>
                </form>
                """.formatted(hidden("csrf", context.csrfToken()), data.loanDays(), data.fineRate()) : "";
        String verification = user.admin() ? "" : "<a class=\"button secondary profile-verification\" href=\"/profile/verification\">"
                + icon("shield") + " Verifikasi anggota " + VerificationView.statusBadge(user.verificationStatus()) + "</a>";
        return dashboard(context, path, title,
                pageTitle(title, "Perbarui informasi profil dan pengaturan akun.", verification) + forms + rules);
    }
}
