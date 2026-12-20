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
  // Два слоя: одна запись открывает «последнее сообщение Майкла»,
  // другая — настоящий файл Майкла. Какой пароль к какой — в коде не видно.
  const VAULT = [
    {
      s: "kx9DUmqMtYy2euKykoT3bw==",
      i: "N63/9WYQIOxywYCJ",
      d: "QpJ0rTJcVN6FdKZfEZ/IIUdVusPoJk7YgEhJTfHajXv1HYvyBJEzxBwjkTKirhL2RbaXasGYQVCzh/Jfe5F3KelSeiikuzo8UtWBaU/Q2Q/LSFdY6oeVEx9Cz8h4yAg64H/V2GSOFxlC1R4s6PSmdMjwiAnd4zRTBbCUF2YQ6pG18W1taclj9NLbhEumPqyaQZtSV4cjqg/vgKY4V3b/aBOa3fiiQP0kvgwTmGBoxJ4BDnZ2npFNcEG/0aOcnCQHDvgTPCW51w+msleZ42NnKmk5h/MT3hfZBYNIicMz/gMbC2RPdvwnA8xAmtHwt1TnBlbmoQP//+FkKHD7VZdLMq47lZ5OlihAaXJEGb/UwDQNt4HZL6/a2L1PHv7MGxPhumXv7fPf1uVEL1WQ1JAltKkshG5EvEUAYDmO24l4bK/XMAVsKti7NEZ3D6DXRuojQR4ebKcw2H5+YjE2rCBn3x8POPFTH0KIPCwqyOTtStepJT9sGfTVNpftWzOsoJZsuaU2329ecabE4tc9PU/DUz8uDtYu88Vlo02FKfV+2ToAG2hhbZKCQcQwJtfdw1OFT/JkxMfhYavtcO41Fn5cIAzSLEjnOy++whvtnzrMy8BpRKK1F4H07Z7UxVWPecJxcTjBvTlAWMPG5+UuEHsIAXl2oMG23flrgcEvpRsqX0XmG8f0oLCZwomYpnAbPFEGe+pikb5wI6M8W9UQAdflFZTP2tSeMeFka+AgLwb6QFe4R1mNfGLHXd7qXgr9yrp4Xc7bpu4uTOOyjoj6XtddLmi9OKp1x+vs/8tp8VGn6/0RWoSMfHyOj82fWx3idH4yOUQyWxbju/cu4E64howowTB2MCKsG41NMtWIc+MfWpin056s1gB8mCPaDITjs8UzPc2AMpSGjpXGL4VescKH1jBV79rWwYFA3BZLRfbm2CvYlbPhVXBOkkLPj8mVq8bZJ4Yk+m/5929CiMrVitRDALm+TQh2m++vU+Gp1bQc9EKUmw70y3nOb8qW18FXCiF5/9CqqWv9oong10/iHffKhRjspzbLLDZUykkJlQsRJ//wVoMZ2YCLYBDGFq7U8+izxzRgInIXYYfh0/zwtafIEBkovkJyE188pVOuQYKZk2QhTYbea4koxMJB/AxVh02nyP9coswx45F+qj+SGGT9RKTNdnKEtO1bE51V1fIxj7tmohZPulc1/HZChEmgMW34Cas7YEdFYPmAGmEiDkLppEm3Ez5WHSzG4DflkJ0afO5a5WY6MUwBBGgc7YkjEiOnn/gOH+coU4i30Vo7aKr+bS84A+FxJyegl7DQYjRnZUKcPSImGUQe5+fN+aV/LOm3nzk4Gi9S6A=="
    },
    {
      s: "EM421Wd7A1ZFE+ej3nMJhg==",
      i: "FXtd2tKZg8eC61q4",
      d: "avA8kKkto+JRm2HMey54VKPcouh4StnnYxvim7s7pCtq4POT+nvdeIgGWEnQrb7WJob7jLA4cuCt1QRzJ97hAPVT+8hIRup3osh3vAEG95VxyKLgubMkclk5XdaPzsW+iW1xWEMl+KKZJCJWSPeentmfOJ9ETWfPy2OYFMgyjjZnWixSZVzzOdaTJkCVMLCG0jGx8g616nCRn1UNl70Ape5qabLw4NNJ/yZAD4tXWt0kdqI8Qvwly+C1am+OVwTB+ml5cpfgdeBhwKAC0Xr7We42cJuYszm1S2L0foJ7YSxD2Qs5eeFf/l0AJA+lXaTHqpnpoVOoe8RjB/47F8o02x9/9lpBDG2/52QQWE5bMYnSgdFDyzXoUmBOiaPF1gJdzu37dvEAqfZtx0Y5EJAktIYLgAXF5JA5caPxLRAW+sbDRhw/aGqLAyvFQOz01NhArQcxxhO1u7vU+svXXHzut1nC7jbP64hYohXa9jKVrFeM70seetUNWE5E8zAmt4tdu+v2lbG26+WLAjpCGJaiSfLkv7dDCUrOCq9vkjaj+fDi6nshSpPU95DT7eU9OhcfttfIQQHXNcRvuO4TBFaaVq1u1G1r9dGdAUTnuENkw68ambOIxMx70QafgOdY8iQ1F3P80YKJtN0Ggrz9x+9YzRpwfIHOWdP/hTft+bowZbOHZNPH5gLZ5P571JtKyYqzd3Nfs+c6XDpDzq/nWXlypo4uno8tx7Blfbq69Br2JFmhHJKLWgJwcxFfftcFG9i37cFRwIHSsmo6Y3XgLzZS29CGgrl6vqi6Tm7g0TbGe/3PFuXWv3UHTMtCeZ6KFsngPwpbxpEBIOam/RK7zgEcXMJfzqLaxHeD2/mIlVvuZWO07+9MJPHQm6jXIHkOade9lQCKJ1cEEtm8aKbY8ZQqJtYe1NT5H9XwRfCoqxfKRR99fVjf45sTJMRLodhmwiFYkg7Le76JYGhV5jCRbZrEYw4KpfaGPttgjaucgi9yuJ7JFsAb+xh6jLsEgiL3gNXYh88cTsHohG3a1he5aYHXCJKFYheqzg9jyVzmSlce6A4qg1Ix1GXEpXFtW02NhrPaC8LuykreYR5+Q1r2tmsEzNjh8NrMVILSQbtPlW3jYXkCmJd630zQZic0cDp/zsbx6Ay9Aq5PdLQYPsTFpUMc31nuUCb0gnN0y5vUozXzAZrxUV8LBtoh46TcM2hcAe2CjjA9U1r8ng+ab+Nm0ild3n0mWmBmHqIU3HjBahqSD/MkE5Dzdrx7IGSCdzU9qVWSvS+v9GoY8XQfsZ4YqoGT0dKcU0OvLzydI+3YTM4M+BCzjNmMuFkk/I37nHcK5R2H1Cl77jzvNg=="
    },
    {
      s: "sbSxasVDOlGByTIaQwtScA==",
      i: "7OVwemq2IUz7Eubv",
      d: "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"
    },
    {
      s: "yP98pIudtZRt+cTGqrRRng==",
      i: "SqqDqEvT9rH4B1a5",
      d: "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"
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
        // прошлый открытый файл убираем: форма остаётся, можно ввести другой пароль
        document.querySelectorAll(".secret").forEach(el => el.remove());
        const kind = secret.kind || "forgery";
        // текст на обоих языках: показывается выбранный
        [["en", secret.title_en || secret.title, secret.text_en || secret.text], ["ru", secret.title, secret.text]]
          .forEach(([l, head, body]) => {
            const box = document.createElement("div");
            box.className = "secret secret-" + kind;
            box.setAttribute("data-l", l);
            const title = document.createElement("b");
            title.textContent = head;
            const text = document.createElement("div");
            text.className = "secret-text";
            text.textContent = body;
            box.append(title, text);
            form.closest(".locked-box").after(box);
          });
        input.value = "";
        try {
          const prev = localStorage.getItem("blockhaven_unlocked");
          localStorage.setItem("blockhaven_unlocked", kind === "michael" || prev === "2" ? "2" : "1");
        } catch (err) { /* нет доступа */ }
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
