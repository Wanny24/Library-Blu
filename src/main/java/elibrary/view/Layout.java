package elibrary.view;

import static elibrary.view.Html.*;

import java.util.Set;

public final class Layout {
    private static final Set<String> SERVICE_PAGES = Set.of("/catalog", "/loans", "/history", "/fines");

    private Layout() {}

    static String dashboard(ViewContext context, String current, String page, String content) {
        boolean admin = context.user().admin();
        String navigation = admin
                ? nav(current, "/admin", "home", "Dashboard")
                    + navGroup("book", "Master Data", true, nav(current, "/admin/books", "clipboard", "Data Buku")
                    + nav(current, "/admin/categories", "tag", "Kategori Buku")
                    + nav(current, "/admin/members", "users", "Data Anggota")
                    + nav(current, "/admin/cards", "qr", "Validasi Kartu")
                    + nav(current, "/admin/verification", "shield", "Verifikasi Anggota")
                    + nav(current, "/admin/staff", "users", "Data Petugas"))
                    + navGroup("books", "Transaksi", true, nav(current, "/admin/loans", "clipboard", "Peminjaman")
                    + nav(current, "/admin/returns", "history", "Pengembalian")
                    + nav(current, "/admin/fines", "wallet", "Denda")
                    + nav(current, "/admin/suggestions", "shield", "Usulan Buku"))
                    + nav(current, "/admin/reports", "chart", "Laporan")
                    + nav(current, "/admin/settings", "settings", "Pengaturan")
                : nav(current, "/dashboard", "home", "Beranda")
                    + navGroup("books", "Layanan", SERVICE_PAGES.contains(current),
                        nav(current, "/catalog", "book", "Katalog Buku")
                        + nav(current, "/loans", "clipboard", "Peminjaman Saya")
                        + nav(current, "/history", "history", "Riwayat Peminjaman")
                        + nav(current, "/fines", "wallet", "Denda Saya"))
                    + nav(current, "/suggestions", "shield", "Usulan Buku")
                    + nav(current, "/profile/card", "qr", "Kartu Anggota")
                    + nav(current, "/profile/verification", "shield", "Verifikasi Anggota");
        String profile = admin ? "/admin/settings" : "/profile";
        String alerts = admin ? "/admin/returns" : "/loans";
        return document(page, """
                <div class="dashboard %s">
                  <aside class="sidebar" id="sidebar">
                    %s
                    <nav aria-label="Navigasi utama">%s</nav>
                  </aside>
                  <button class="nav-backdrop" type="button" aria-label="Tutup menu" hidden></button>
                  <div class="workspace">
                    <header class="topbar">
                      <button class="bare menu-toggle" aria-label="Ubah tampilan menu" aria-controls="sidebar" aria-expanded="true">%s</button>
                      <div class="topbar-actions">
                        <a class="bell" href="%s" aria-label="%s">%s</a>
                        <details class="profile-menu">
                          <summary class="profile">
                            <span class="avatar" aria-hidden="true"></span>
                            <span><strong>%s</strong><small>%s</small></span>
                            <span class="profile-chevron">%s</span>
                          </summary>
                          <div class="account-menu">
                            <a class="nav-link" href="%s">%s %s</a>
                            <form action="/logout" method="post">%s<button class="nav-link" type="submit">%s Keluar</button></form>
                          </div>
                        </details>
                      </div>
                    </header>
                    <main class="main-content %s">%s%s</main>
                  </div>
                </div>
                """.formatted(admin ? "admin" : "student", brand(admin ? "/admin" : "/dashboard", admin), navigation,
                icon("menu"), alerts, admin ? "Lihat pengembalian" : "Lihat peminjaman", icon("bell"),
                escape(context.user().name()), admin ? "Administrator" : "NIM " + escape(context.user().number()), icon("chevron"),
                profile, icon("user"), admin ? "Pengaturan" : "Profil Saya", hidden("csrf", context.csrfToken()), icon("logout"),
                current.equals("/dashboard") ? "student-home" : "", notice(context.notice()), content));
    }

    static String brand(String path, boolean admin) {
        return "<a class=\"brand\" href=\"" + escape(path) + "\"><span class=\"brand-mark\">" + icon("logo")
                + "</span><span><strong>E-Library <span>Kampus</span></strong><small>"
                + (admin ? "Admin" : "Perpustakaan Digital Kampus") + "</small></span></a>";
    }

    private static String navGroup(String symbol, String label, boolean open, String links) {
        return "<details class=\"nav-group\"" + (open ? " open" : "") + "><summary class=\"nav-link\">" + icon(symbol) + "<span>" + label
                + "</span>" + icon("chevron") + "</summary><div class=\"subnav\">" + links + "</div></details>";
    }

    private static String nav(String current, String href, String symbol, String label) {
        return "<a class=\"nav-link" + (current.equals(href) ? " active\" aria-current=\"page" : "")
                + "\" href=\"" + href + "\">" + icon(symbol) + "<span>" + label + "</span></a>";
    }

    public static String error(String message, String home) {
        return document("E-Library Kampus", "<main class=\"error-page\">" + brand(home, false)
                + "<h1>" + escape(message) + "</h1><a class=\"button primary\" href=\"" + escape(home)
                + "\">Kembali</a></main>");
    }
}
