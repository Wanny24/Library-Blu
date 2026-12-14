const loginForm = document.querySelector("#login-form");

if (loginForm) {
  const identity = document.querySelector("#email");
  const label = document.querySelector("#identity-label");
  const password = document.querySelector("#password");
  const toggle = document.querySelector("#show-password");
  const dialog = document.querySelector("#password-help");

  function updateRole() {
    const staff = loginForm.elements.role.value === "staff";
    label.textContent = staff ? "ID Petugas" : "NIM (ID Anggota)";
    identity.placeholder = staff ? "ADM001" : "2022010010";
  }

  for (const role of loginForm.querySelectorAll("[name=role]")) {
    role.addEventListener("change", updateRole);
  }
  document.querySelector("#forgot-password").addEventListener("click", () => dialog.showModal());

  for (const button of dialog.querySelectorAll(".demo-login")) {
    button.addEventListener("click", () => {
      loginForm.elements.role.value = button.dataset.role;
      updateRole();
      identity.value = button.dataset.id;
      password.value = button.dataset.password;
      dialog.close();
      loginForm.querySelector(".login-submit").focus();
    });
  }

  toggle.addEventListener("click", () => {
    const show = password.type === "password";
    password.type = show ? "text" : "password";
    toggle.setAttribute("aria-pressed", String(show));
    toggle.setAttribute("aria-label", show ? "Sembunyikan kata sandi" : "Tampilkan kata sandi");
  });
}

for (const form of document.querySelectorAll("form[data-confirm]")) {
  form.addEventListener("submit", (event) => {
    if (!window.confirm(form.dataset.confirm)) {
      event.preventDefault();
    }
  });
}

const shell = document.querySelector(".dashboard");
if (shell) {
  shell.classList.add("has-menu-toggle");
  const sidebar = shell.querySelector(".sidebar");
  const toggle = shell.querySelector(".menu-toggle");
  const backdrop = shell.querySelector(".nav-backdrop");
  const mobile = window.matchMedia("(max-width: 760px)");

  function syncMenu() {
    const open = mobile.matches ? shell.classList.contains("drawer-open") : !shell.classList.contains("sidebar-hidden");
    sidebar.inert = !open;
    toggle.setAttribute("aria-expanded", String(open));
    backdrop.hidden = !mobile.matches || !open;
  }

  function closeDrawer() {
    shell.classList.remove("drawer-open");
    syncMenu();
    toggle.focus();
  }

  toggle.addEventListener("click", () => {
    shell.classList.toggle(mobile.matches ? "drawer-open" : "sidebar-hidden");
    syncMenu();
    if (mobile.matches && shell.classList.contains("drawer-open")) {
      (sidebar.querySelector('[aria-current="page"]') || sidebar.querySelector("nav a")).focus();
    }
  });
  backdrop.addEventListener("click", closeDrawer);
  mobile.addEventListener("change", () => {
    shell.classList.remove("drawer-open");
    syncMenu();
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && shell.classList.contains("drawer-open")) {
      closeDrawer();
    }
  });
  syncMenu();
}

for (const control of document.querySelectorAll(".period-control select")) {
  control.addEventListener("change", () => control.form.requestSubmit());
}

document.querySelector("#print-report")?.addEventListener("click", () => window.print());

for (const chart of document.querySelectorAll("canvas.chart")) {
  const labels = chart.dataset.labels.split(",");
  const loans = chart.dataset.loans.split(",").map(Number);
  const returns = chart.dataset.returns.split(",").map(Number);
  const max = Math.max(4, ...loans, ...returns);
  const tick = Math.ceil(max / 4);
  const context = chart.getContext("2d");

  function drawChart() {
    const { width, height } = chart.getBoundingClientRect();
    if (!width || !height || !context) return;

    const scale = window.devicePixelRatio || 1;
    chart.width = Math.round(width * scale);
    chart.height = Math.round(height * scale);
    context.scale(scale, scale);
    context.font = '12px "Segoe UI", sans-serif';

    const left = Math.max(30, context.measureText(String(tick * 4)).width + 12);
    const right = width - 7;
    const top = 17;
    const bottom = height - 26;
    const plotHeight = bottom - top;
    const groupWidth = (right - left) / labels.length;
    const barWidth = Math.min(23, groupWidth * .31);

    context.textAlign = "right";
    context.textBaseline = "middle";
    for (let index = 0; index <= 4; index++) {
      const y = bottom - plotHeight * index / 4;
      context.strokeStyle = index === 0 ? "#a9bddd" : "#d9e4f7";
      context.beginPath();
      context.moveTo(left, y);
      context.lineTo(right, y);
      context.stroke();
      context.fillStyle = "#263b60";
      context.fillText(String(tick * index), left - 8, y);
    }

    context.textAlign = "center";
    for (let index = 0; index < labels.length; index++) {
      const center = left + groupWidth * (index + .5);
      const bars = [
        { x: center - barWidth - 1, value: loans[index], color: "#1665ef" },
        { x: center + 1, value: returns[index], color: "#8abbf8" }
      ];
      for (const bar of bars) {
        const barHeight = plotHeight * bar.value / (tick * 4);
        if (barHeight > 0) {
          context.fillStyle = bar.color;
          context.beginPath();
          context.roundRect(bar.x, bottom - barHeight, barWidth, barHeight, [3, 3, 0, 0]);
          context.fill();
        }
      }
      context.fillStyle = "#122747";
      context.fillText(labels[index], center, bottom + 14);
    }
  }

  new ResizeObserver(drawChart).observe(chart);
  drawChart();
}