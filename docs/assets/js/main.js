/* ============================================================
   BM Keyboard — landing page script
   ============================================================ */

/* ------------------------------------------------------------
   ▸▸ لينك التحميل: غيّر السطر اللي تحت بس.
   كل أزرار التحميل في الصفحة بتاخد اللينك من هنا.
   ------------------------------------------------------------ */
const DOWNLOAD_URL = "https://github.com/BMCodz/bm-keyboard-store";

(function () {
  "use strict";

  /* ---- 1. لينك التحميل على كل الأزرار ---- */
  document.querySelectorAll("[data-download]").forEach(function (a) {
    a.setAttribute("href", DOWNLOAD_URL);
    a.setAttribute("rel", "noopener");
  });

  /* ---- 2. الوضع الليلي / النهاري ---- */
  var root = document.documentElement;
  var toggle = document.getElementById("theme-toggle");
  var stored = null;
  try { stored = localStorage.getItem("bmk-theme"); } catch (e) {}

  function applyTheme(theme) {
    root.setAttribute("data-theme", theme);
    if (toggle) {
      toggle.setAttribute("aria-pressed", theme === "dark" ? "true" : "false");
      toggle.setAttribute("aria-label", theme === "dark" ? "الوضع النهاري" : "الوضع الليلي");
    }
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute("content", theme === "dark" ? "#000000" : "#ffffff");
  }

  if (stored === "dark" || stored === "light") {
    applyTheme(stored);
  } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches) {
    applyTheme("dark");
  } else {
    applyTheme("light");
  }

  if (toggle) {
    toggle.addEventListener("click", function () {
      var next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
      applyTheme(next);
      try { localStorage.setItem("bmk-theme", next); } catch (e) {}
    });
  }

  /* ---- 3. لو سكرينة ناقصة، نعرض مكانها بدل ما تبان مكسورة ---- */
  document.querySelectorAll(".shot img").forEach(function (img) {
    function fail() {
      var shot = img.closest(".shot");
      if (shot) shot.classList.add("shot--missing");
    }
    img.addEventListener("error", fail);
    if (img.complete && img.naturalWidth === 0) fail();
  });

  /* ---- 4. السنة في الفوتر ---- */
  var year = document.getElementById("year");
  if (year) year.textContent = String(new Date().getFullYear());

  /* ---- 5. ظهور هادي للأقسام وانت بتنزل ---- */
  var items = document.querySelectorAll(".ai-block, .shot, .card, .pcard, .ccard, .sec-head");
  if ("IntersectionObserver" in window && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
    items.forEach(function (el) { el.classList.add("reveal"); });
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add("is-in");
          io.unobserve(entry.target);
        }
      });
    }, { rootMargin: "0px 0px -8% 0px", threshold: 0.08 });
    items.forEach(function (el) { io.observe(el); });
  }
})();
