(function () {
  "use strict";

  /* ---------- mobile menu ---------- */
  var menuBtn = document.getElementById("menuBtn");
  var navLinks = document.getElementById("navLinks");
  if (menuBtn && navLinks) {
    menuBtn.addEventListener("click", function () {
      var open = navLinks.classList.toggle("open");
      menuBtn.setAttribute("aria-expanded", open ? "true" : "false");
      menuBtn.textContent = open ? "✕" : "☰";
    });
    navLinks.querySelectorAll("a").forEach(function (a) {
      a.addEventListener("click", function () {
        navLinks.classList.remove("open");
        menuBtn.setAttribute("aria-expanded", "false");
        menuBtn.textContent = "☰";
      });
    });
  }

  /* ---------- marquee pills (duplicated for a seamless loop) ---------- */
  var track = document.getElementById("marqueeTrack");
  if (track) {
    var words = [
      "Derivatives & integrals", "Circuit editor", "Programmer mode", "Live preview",
      "Loan schedules", "Fourier analysis", "Currency converter", "Exact arithmetic",
      "ODE solver", "Body fat %", "Graphing", "Tip & split", "AI photo solver",
      "Backup & restore", "Searchable history", "7 languages"
    ];
    var html = "";
    for (var r = 0; r < 2; r++) {
      words.forEach(function (w) { html += '<span class="pill">' + w + "</span>"; });
    }
    track.innerHTML = html;
  }

  /* ---------- gallery switcher ---------- */
  var slides = [
    { img: "screenshots/01-calculator.png", alt: "CalcSuite everyday calculator with live preview", label: "Calculator", title: "Everyday calculator", text: "Live preview as you type, memory keys, history and copy at a tap — with the floating dock switching between Calculator, Tools and Settings." },
    { img: "screenshots/02-scientific-calculator.png", alt: "Scientific calculator layer with trigonometric functions", label: "Scientific", title: "Scientific layer", text: "One fx tap slides open trig, logs, powers, roots and factorials — with DEG/RAD/GRAD, a 2nd flip layer, Ans and shared functions throughout." },
    { img: "screenshots/03-calculus-graph.png", alt: "Function graphing tool plotting sin(x) with view controls", label: "Graphing", title: "Function graphing", text: "Plot f(x), overlay f′, and shade the area under the curve between limits. Drag to pan, pinch to zoom about the point you touch." },
    { img: "screenshots/08-circuit-editor.png", alt: "Electrical circuit editor with components and wiring", label: "Circuits", title: "Circuit editor", text: "Place parts from the shelf, rotate in 45° steps, wire with automatic obstacle-aware routing — the app solves the circuit and reports every part." },
    { img: "screenshots/10-explanation-accordion.png", alt: "Explanation accordion with definition, formula and steps", label: "Explanations", title: "Explanations that teach", text: "Definition, formula, conditions, method, step-by-step work, interpretation and limitations — built from your actual numbers, never boilerplate." },
    { img: "screenshots/12-finance-tool.png", alt: "Sales tax calculator with worked steps", label: "Finance", title: "Finance tools", text: "Loans with full amortisation schedules and extra payments, compound interest, tax, tips and bill splits — worked out loud, step by step." },
    { img: "screenshots/13-converters.png", alt: "Unit converter tool with explanation", label: "Converters", title: "23 converter families", text: "Length to currency rates, energy to data sizes — every conversion with the same honest explanation format, and exact arithmetic where it counts." },
    { img: "screenshots/04-preferences.png", alt: "Preferences page with theme, accent, font and language settings", label: "Preferences", title: "Make it yours", text: "Four themes including true-black Amoled, preset or custom accents, 63 fonts and 7 languages — all applied instantly, icon and all." }
  ];
  var galleryFrame = document.getElementById("galleryFrame");
  var galleryImg = document.getElementById("galleryImg");
  var galleryTitle = document.getElementById("galleryTitle");
  var galleryText = document.getElementById("galleryText");
  var galleryBtns = document.getElementById("galleryBtns");
  var current = 0;
  var userChose = false;
  var timer = null;

  function show(i) {
    current = ((i % slides.length) + slides.length) % slides.length;
    var s = slides[current];
    if (galleryFrame) galleryFrame.classList.add("switching");
    window.setTimeout(function () {
      if (galleryImg) { galleryImg.src = s.img; galleryImg.alt = s.alt; }
      if (galleryTitle) galleryTitle.textContent = s.title;
      if (galleryText) galleryText.textContent = s.text;
      if (galleryBtns) {
        galleryBtns.querySelectorAll(".gbtn").forEach(function (b, j) {
          b.setAttribute("aria-pressed", j === current ? "true" : "false");
        });
      }
      if (galleryFrame) galleryFrame.classList.remove("switching");
    }, galleryFrame ? 180 : 0);
  }

  if (galleryBtns && galleryImg) {
    slides.forEach(function (s, i) {
      var b = document.createElement("button");
      b.type = "button";
      b.className = "gbtn";
      b.textContent = s.label;
      b.setAttribute("aria-pressed", i === 0 ? "true" : "false");
      b.addEventListener("click", function () {
        userChose = true;
        if (timer) { window.clearInterval(timer); timer = null; }
        show(i);
      });
      galleryBtns.appendChild(b);
    });
    var reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (!reduced) {
      timer = window.setInterval(function () {
        if (!userChose && !document.hidden) show(current + 1);
      }, 6500);
    }
  }

  /* ---------- scroll reveal ---------- */
  var revealEls = document.querySelectorAll(".reveal");
  if ("IntersectionObserver" in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); }
      });
    }, { threshold: 0.12 });
    revealEls.forEach(function (el) { io.observe(el); });
  } else {
    revealEls.forEach(function (el) { el.classList.add("in"); });
  }

  /* ---------- docs sidebar current section ---------- */
  var sideLinks = document.querySelectorAll(".docs-side a");
  if (sideLinks.length && "IntersectionObserver" in window) {
    var byId = {};
    sideLinks.forEach(function (a) { byId[a.getAttribute("href").slice(1)] = a; });
    var so = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) {
          sideLinks.forEach(function (a) { a.classList.remove("active"); });
          var link = byId[e.target.id];
          if (link) link.classList.add("active");
        }
      });
    }, { rootMargin: "-30% 0px -60% 0px" });
    document.querySelectorAll(".docs-body section[id]").forEach(function (s) { so.observe(s); });
  }
})();