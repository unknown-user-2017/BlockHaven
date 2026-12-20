/* BlockHaven: общие мелочи для всех страниц (аватарки, меню, закрытые файлы) */
(function () {
  "use strict";

  // ===== Подсветка текущего раздела в меню =====
  const page = (location.pathname.split("/").pop() || "index.html").toLowerCase();
  document.querySelectorAll(".main-nav a").forEach(a => {
    if ((a.getAttribute("href") || "").toLowerCase() === page) a.classList.add("active");
  });


  // ===== Язык сайта (RU / EN) =====
  const LANG_KEY = "blockhaven_lang";

  function lang() {
    return document.documentElement.getAttribute("data-lang") === "en" ? "en" : "ru";
  }

  function applyLang(l) {
    const root = document.documentElement;
    root.setAttribute("data-lang", l);
    root.lang = l;
    const title = document.querySelector("title");
    if (title && title.dataset[l]) document.title = title.dataset[l];
    document.querySelectorAll("[data-ph-" + l + "]").forEach(el => {
      el.placeholder = el.getAttribute("data-ph-" + l);
      el.setAttribute("aria-label", el.placeholder);
    });
    document.querySelectorAll("[data-set-lang]").forEach(b => {
      b.classList.toggle("active", b.getAttribute("data-set-lang") === l);
    });
    document.dispatchEvent(new CustomEvent("blockhaven:lang", { detail: l }));
  }

  document.querySelectorAll("[data-set-lang]").forEach(b => {
    b.addEventListener("click", () => {
      const l = b.getAttribute("data-set-lang");
      try { localStorage.setItem(LANG_KEY, l); } catch (e) { /* нет доступа */ }
      applyLang(l);
    });
  });
  window.BlockHavenLang = lang;
  applyLang(lang());

  // ===== Пиксельные аватарки 8×8 =====
  function hash(str) {
    let h = 2166136261;
    for (let i = 0; i < str.length; i++) {
      h ^= str.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return h >>> 0;
  }

  function rng(seed) {
    return function () {
      seed = (seed + 0x6D2B79F5) | 0;
      let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
      t ^= t + Math.imul(t ^ (t >>> 7), 61 | t);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  const SKIN = ["#c69c7b", "#b58a68", "#d8b294", "#8d6448", "#a87b5c", "#e0c0a2"];
  const HAIR = ["#2b1e14", "#4a3020", "#16120f", "#6b4a2a", "#3a3a3a", "#7a5a30", "#1d2a3a"];
  const SHIRT = ["#2f5f8a", "#5a2f2f", "#2f5a3a", "#5a4a2f", "#3a2f5a", "#2f4a5a"];

  function drawPlayer(ctx, name) {
    const r = rng(hash(name));
    const pick = arr => arr[Math.floor(r() * arr.length)];
    const skin = pick(SKIN), hair = pick(HAIR), shirt = pick(SHIRT);
    const eye = r() > 0.5 ? "#3a5a8a" : "#3a2a1a";
    const shade = (x, y) => (r() - 0.5) * 18 + (y > 5 ? -10 : 0);

    for (let y = 0; y < 8; y++) {
      for (let x = 0; x < 8; x++) {
        let c = skin;
        if (y < 2 || (y < 4 && (x === 0 || x === 7))) c = hair;
        if (y === 7) c = shirt;
        ctx.fillStyle = tint(c, shade(x, y));
        ctx.fillRect(x, y, 1, 1);
      }
    }
    // глаза и рот
    ctx.fillStyle = "#fff"; ctx.fillRect(1, 4, 1, 1); ctx.fillRect(6, 4, 1, 1);
    ctx.fillStyle = eye;    ctx.fillRect(2, 4, 1, 1); ctx.fillRect(5, 4, 1, 1);
    ctx.fillStyle = tint(skin, -45); ctx.fillRect(3, 6, 2, 1);
  }

  function drawSystem(ctx) {
    ctx.fillStyle = "#1b1f22"; ctx.fillRect(0, 0, 8, 8);
    ctx.fillStyle = "#3a4248"; ctx.fillRect(1, 1, 6, 6);
    ctx.fillStyle = "#0b0d0e"; ctx.fillRect(2, 2, 4, 4);
    ctx.fillStyle = "#5f9f5a"; ctx.fillRect(2, 3, 1, 1); ctx.fillRect(3, 3, 2, 1);
  }

  // Unknown: вместо лица — помехи
  function drawUnknown(ctx) {
    for (let y = 0; y < 8; y++) {
      for (let x = 0; x < 8; x++) {
        const v = Math.floor(Math.random() * 40);
        ctx.fillStyle = `rgb(${v},${v},${v})`;
        ctx.fillRect(x, y, 1, 1);
      }
    }
  }

  function tint(hex, amount) {
    const n = parseInt(hex.slice(1), 16);
    const ch = s => Math.max(0, Math.min(255, ((n >> s) & 255) + Math.round(amount)));
    return `rgb(${ch(16)},${ch(8)},${ch(0)})`;
  }

  const unknownAvatars = [];

  /** Аватарка по нику. Пустой ник или Unknown — помехи вместо лица. */
  function makeAvatar(name) {
    const canvas = document.createElement("canvas");
    canvas.width = 8;
    canvas.height = 8;
    canvas.className = "avatar";
    canvas.setAttribute("aria-hidden", "true");
    const ctx = canvas.getContext("2d");
    const key = name.trim().toLowerCase();
    if (key === "system") {
      drawSystem(ctx);
    } else if (!key || key === "unknown" || key === "unknown source") {
      drawUnknown(ctx);
      unknownAvatars.push(ctx);
    } else {
      drawPlayer(ctx, name.trim());
    }
    return canvas;
  }

  document.querySelectorAll(".post").forEach(post => {
    const userEl = post.querySelector(".username");
    if (!userEl) return;
    const author = userEl.textContent.split("→")[0].trim();
    const key = author.toLowerCase();
    if (key === "system") userEl.classList.add("is-system");
    if (key === "unknown" || key === "unknown source") userEl.classList.add("is-unknown");
    post.prepend(makeAvatar(author));
  });

  // любые другие места: <span data-avatar="Ник"></span>
  document.querySelectorAll("[data-avatar]").forEach(el => {
    el.appendChild(makeAvatar(el.getAttribute("data-avatar")));
  });

  // Помехи у Unknown иногда «оживают»
  if (unknownAvatars.length && !matchMedia("(prefers-reduced-motion: reduce)").matches) {
    (function burst() {
      let frames = 6 + Math.floor(Math.random() * 6);
      const tick = setInterval(() => {
        unknownAvatars.forEach(drawUnknown);
        if (--frames <= 0) clearInterval(tick);
      }, 70);
      setTimeout(burst, 2500 + Math.random() * 4000);
    })();
  }

  // ===== Галерея: скриншот на весь экран с комментариями =====
  const shots = document.querySelectorAll(".shot");
  if (shots.length) {
    const box = document.createElement("div");
    box.className = "lightbox";
    box.hidden = true;
    box.innerHTML = '<button class="lightbox-close" type="button" aria-label="Close">✕</button><div class="lightbox-inner"></div>';
    document.body.appendChild(box);
    const inner = box.querySelector(".lightbox-inner");

    function close() {
      box.hidden = true;
      inner.textContent = "";
      document.body.classList.remove("no-scroll");
    }

    shots.forEach(shot => {
      shot.addEventListener("keydown", e => {
        if (e.key === "Enter" || e.key === " ") { e.preventDefault(); shot.click(); }
      });
      shot.addEventListener("click", () => {
        const img = document.createElement("img");
        img.src = shot.getAttribute("data-full");
        img.alt = shot.querySelector("img").alt;
        inner.textContent = "";
        inner.appendChild(img);
        const info = shot.querySelector(".shot-info").cloneNode(true);
        const comments = shot.querySelector(".shot-comments");
        if (comments) {
          const c = comments.cloneNode(true);
          c.hidden = false;
          info.appendChild(c);
        }
        inner.appendChild(info);
        // копия холста пустая — перерисовываем аватарки
        const from = [...shot.querySelectorAll(".shot-info canvas, .shot-comments canvas")];
        [...info.querySelectorAll("canvas")].forEach((c, i) => {
          if (from[i]) c.getContext("2d").drawImage(from[i], 0, 0);
        });
        box.hidden = false;
        document.body.classList.add("no-scroll");
      });
    });
    box.addEventListener("click", e => {
      if (e.target === box || e.target.classList.contains("lightbox-close")) close();
    });
    document.addEventListener("keydown", e => {
      if (e.key === "Escape" && !box.hidden) close();
    });
  }

  // ===== Форум: старые темы не открываются =====
  document.querySelectorAll(".thread.gone").forEach(row => {
    row.addEventListener("click", e => {
      e.preventDefault();
      const note = row.querySelector(".thread-gone");
      if (note) note.hidden = false;
    });
  });

  // ===== Закрытые файлы (restricted.html) =====
  // Текст зашифрован: пароль нельзя подсмотреть в коде страницы.
  const VAULT = [
    {
      s: "aiAGtb6jBzz00tppFD3QYQ==",
      i: "nsLCtpBlu8STC9yp",
      d: "t8sZ3UliLdMfjP7ilVGVgB94i6VdeTRR/KqzzD9i4ZCRAgnMKb7oVR0NYp9f/zh0iXwkiD7JhovqQZeg8/DX+di0o5RorFG37tIWvCgRqB6onvsvQR4YDevTy1ohC0nWOEpCLRI5yVGs+JToCCqeuTvS+8bpQlfDsrbwMGZyFrNCB5/3zfvGRIRM2z/1fjFfZ8clpejkg7LxXiHAGRklTFUiv5oVJdY+F6MGWFG/r5NJxGDCLN6oV3UEH/GiOXCzhmWUlbmjpPjWN2zoPoz0yqeIISDB7a/66AlBpdHmSvnLy73qyP3jnTbnFLW5DGIQi6PJZCmeGsxSVmE0R9YbMZw5B9OOd5hUI2UAnR0lEgXF+48Ht3Bz7cOo3BWk0LYSo/XCIHupNe0OU4U0X5seNvUrCnGwwggW/9GW5sqEo45JjQnYfQXXF4VvxtOcyebwngoOmhxDsokGJyfoyInY8ZM2iFSnuGHgxbSmLGxa0JIHXN78BRoxQp/GkdmrTeuYoNUwV7RCVGXZ3wTf8XF5XrLsogfNWSA6d97pSWuritIWT9sAMbMR"
    },
    {
      s: "DWy4Oa+GV8hH6dIz3lZuhw==",
      i: "xMf0LyORC62DcTQ/",
      d: "Ph1pZ4/tkQBdriMrh56K+renW2/KofmnssIE5/Ou0XIg6CNdDHYAeQuc7BLZ2SW/E0MueAWQ6QnBoX3O0Kof3glrwWpPBP4PWoCYHC1EQik9B+CYdMarpAk8kb4VnY7Q9e5kc4YGKdRJflTXPr1RD9dWTe6FujEIKglsHmkBVjAhKwMnS0mAeL2lMG+tJ6VU31+8JJSLdfBgtjPs/8MJwuxn4gsnsXcZoi8M5kxEm9l/X+3E9yWZn24fgeHd3Yjkfo6VjVlzxQuuRGGCyRELuBgD3O2S3+2hgj7P8P4XhoJS9pl527kJXcygTg7m0g0BGTVQB0Aq/m1PWWiCbqc4ZmL+lBYY769mBM63x5dgLgMZr2rOi3b8hcRBqF96jSIsiHLlwe7xZeb2ff+0lMe9dF2Pr0RDWkNG1x0TwU3H8mivwhpTtaC1qwY4mfUMitvF0P6z+07h0Co5AoIRUkBbXPpVnl/Jj13LXulC3aUKoI85eZoYVOSQql6CqRyTphdRYtiIViechgGACykd7JFGwj36BLu/Ftk/hmcw3t9ghgPrNE4614p/"
    }
  ];

  const form = document.getElementById("loginForm");
  if (form) {
    const input = document.getElementById("pass");
    const button = form.querySelector("button");
    const result = document.getElementById("result");
    let attempts = 0;

    form.addEventListener("submit", async e => {
      e.preventDefault();
      const pass = normalize(input.value);
      if (!pass) return;
      button.disabled = true;
      result.className = "";
      result.textContent = lang() === "en" ? "Checking..." : "Проверка...";

      const secret = await unlock(pass);
      button.disabled = false;

      if (secret) {
        result.className = "ok";
        result.textContent = lang() === "en" ? "Access granted." : "Доступ разрешён.";
        // текст на обоих языках: показывается выбранный
        [["ru", secret.title, secret.text], ["en", secret.title_en || secret.title, secret.text_en || secret.text]]
          .forEach(([l, head, body]) => {
            const box = document.createElement("div");
            box.className = "secret";
            box.setAttribute("data-l", l);
            const title = document.createElement("b");
            title.textContent = head;
            box.append(title, document.createElement("br"), body);
            result.after(box);
          });
        form.remove();
        try { localStorage.setItem("blockhaven_unlocked", "1"); } catch (err) { /* нет доступа */ }
      } else {
        attempts++;
        const en = lang() === "en";
        result.textContent = attempts >= 3
          ? (en ? "Wrong password. He sees you trying." : "Неверный пароль. Он видит, что ты пытаешься.")
          : (en ? "Wrong password." : "Неверный пароль.");
        form.classList.remove("shake");
        void form.offsetWidth;
        form.classList.add("shake");
        input.select();
      }
    });
  }

  function normalize(s) {
    return String(s).normalize("NFC").trim().toUpperCase().replace(/Ё/g, "Е").replace(/\s+/g, "");
  }

  async function unlock(pass) {
    if (!window.crypto || !crypto.subtle) return null;
    const bytes = b64 => Uint8Array.from(atob(b64), ch => ch.charCodeAt(0));
    const base = await crypto.subtle.importKey("raw", new TextEncoder().encode(pass), "PBKDF2", false, ["deriveKey"]);
    for (const entry of VAULT) {
      try {
        const key = await crypto.subtle.deriveKey(
          { name: "PBKDF2", salt: bytes(entry.s), iterations: 150000, hash: "SHA-256" },
          base, { name: "AES-GCM", length: 256 }, false, ["decrypt"]);
        const plain = await crypto.subtle.decrypt({ name: "AES-GCM", iv: bytes(entry.i) }, key, bytes(entry.d));
        return JSON.parse(new TextDecoder().decode(plain));
      } catch (e) {
        // не тот пароль для этой записи — пробуем следующую
      }
    }
    return null;
  }
})();
