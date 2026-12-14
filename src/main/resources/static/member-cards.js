const membershipQr = document.querySelector("[data-membership-qr]");
const qrTools = window.ZXingBrowser;

if (membershipQr && qrTools) {
  const writer = new qrTools.BrowserQRCodeSvgWriter();
  writer.writeToDom(membershipQr, membershipQr.dataset.membershipQr, 240, 240);
}

const validationForm = document.querySelector("#card-validation-form");

if (validationForm) {
  const code = validationForm.elements.code;
  const start = document.querySelector("#start-card-camera");
  const stop = document.querySelector("#stop-card-camera");
  const preview = document.querySelector("#card-camera");
  const status = document.querySelector("#camera-status");
  let activeScan;

  if (window.matchMedia("(pointer: fine)").matches) {
    code.focus();
  }
  code.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.isComposing) {
      event.preventDefault();
      validationForm.requestSubmit();
    }
  });
  if (qrTools && navigator.mediaDevices?.getUserMedia) {
    start.hidden = false;
    start.addEventListener("click", startScanning);
    stop.addEventListener("click", () => {
      stopScanning();
      status.textContent = "Kamera dimatikan.";
      code.focus();
    });
    window.addEventListener("pagehide", stopScanning);
  } else {
    status.textContent = "Kamera tidak tersedia di browser ini. Gunakan scanner QR USB atau masukkan kode kartu.";
  }

  async function startScanning() {
    const scan = { controls: null };
    activeScan = scan;
    start.disabled = true;
    status.textContent = "Meminta akses kamera...";

    try {
      const reader = new qrTools.BrowserQRCodeReader();
      const controls = await reader.decodeFromConstraints(
        { audio: false, video: { facingMode: { ideal: "environment" } } },
        preview,
        (result, _error, controls) => {
          if (!result || activeScan !== scan) {
            return;
          }
          scan.controls = controls;
          stopScanning();
          code.value = result.getText();
          validationForm.requestSubmit();
        }
      );
      if (activeScan !== scan) {
        if (!scan.controls) {
          controls.stop();
        }
        return;
      }
      scan.controls = controls;
      preview.hidden = false;
      stop.hidden = false;
      status.textContent = "Arahkan kamera ke QR pada kartu anggota.";
    } catch (error) {
      if (activeScan === scan) {
        stopScanning();
        status.textContent = error.name === "NotAllowedError"
          ? "Izin kamera belum diberikan. Izinkan akses kamera atau masukkan kode kartu."
          : "Kamera tidak bisa dibuka. Gunakan scanner QR USB atau masukkan kode kartu.";
      }
    }
  }

  function stopScanning() {
    const scan = activeScan;
    activeScan = null;
    scan?.controls?.stop();
    start.disabled = false;
    stop.hidden = true;
    preview.hidden = true;
  }
}
