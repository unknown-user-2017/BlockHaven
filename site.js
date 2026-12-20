/* BlockHaven: общие мелочи для всех страниц (аватарки, меню, закрытые файлы) */
(function () {
  "use strict";

  // ===== Подсветка текущего раздела в меню =====
  const page = (location.pathname.split("/").pop() || "index.html").toLowerCase();
  document.querySelectorAll(".main-nav a").forEach(a => {
    if ((a.getAttribute("href") || "").toLowerCase() === page) a.classList.add("active");
  });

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

  document.querySelectorAll(".post").forEach(post => {
    const userEl = post.querySelector(".username");
    if (!userEl) return;
    const author = userEl.textContent.split("→")[0].trim();
    const key = author.toLowerCase();

    const canvas = document.createElement("canvas");
    canvas.width = 8;
    canvas.height = 8;
    canvas.className = "avatar";
    canvas.setAttribute("aria-hidden", "true");
    const ctx = canvas.getContext("2d");

    if (key === "system") {
      drawSystem(ctx);
      userEl.classList.add("is-system");
    } else if (key === "unknown" || key === "unknown source") {
      drawUnknown(ctx);
      unknownAvatars.push(ctx);
      userEl.classList.add("is-unknown");
    } else {
      drawPlayer(ctx, author);
    }
    post.prepend(canvas);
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

  // ===== Закрытые файлы (restricted.html) =====
  // Текст зашифрован: пароль нельзя подсмотреть в коде страницы.
  const VAULT = [
    {
      s: "NrFbL/swIhVtaF87T8AFPQ==",
      i: "kNdxx1sfa+UsQPD4",
      d: "30WLQoHN4Gr6O7ypYyPNv4VDu241uGK1JxCDw9jJsEt6M+NSn7fDVE7VWNhBsLEelBEMM09ceLsgf7tgpNFeTAV9khUzLGSd72DcpXkgEB19XpkpPx+OJc+q9/CojSpzc5AB1IG1/4dFrxWeiUhznznjVfoCmJ+69kRSPMd35Z/NHQGS4jb0NoHTznEfMPxEkRkc6ZWeXf0/eXt67Fs1Cshq0qTQDiyBpzA9bOg8d0Dyvm1flvYt+DKJw7uNVucbpDTEZ43iNTkCmqYfO4sKuV6Rhi1XdpyMruTv95jAIoybi6k6xIGq/Nk7TyfNGkc37Ev7yDWuM0l9SYV+V0buPmrWK2ZryDMt"
    },
    {
      s: "qmMGZnUqPHxrOr3OmiXc3A==",
      i: "LIFsI2DoBTBCQ4y5",
      d: "uglxUGxn8Y9THl2NScc4bwATGj6XxDxYG27WZwfHA0nW8V7MJahthZZk7AiwioazfqiERC9WI6pj4lU9CeJwUe6LFJKC+TE7nu6IBNm316NMkWFCTd03L69AL+Ou1gd0UxggD7JljDOGYYsVA55t+cOZTuvBwnEJrFe/YHLVXuFK8nqudB6138bK9G8CmAUZoCIMKqeT2faVbxkLyKyCs3fRNaJ3uVSg6DlJ+gw/2syDIcD2F1kBye1vy+oj03vCexe7n8ZjV69KJQBHk8PCYoImIpPjXIYHzVilMt4amXAk/7vNnxFZ+HjR2QO1Usagv2wpNhQiM4QMruG5u2CAaLXoT81yDMR2"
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
      result.textContent = "Проверка...";

      const secret = await unlock(pass);
      button.disabled = false;

      if (secret) {
        result.className = "ok";
        result.textContent = "Доступ разрешён.";
        const box = document.createElement("div");
        box.className = "secret";
        const title = document.createElement("b");
        title.textContent = secret.title;
        box.append(title, document.createElement("br"), secret.text);
        result.after(box);
        form.remove();
        try { localStorage.setItem("blockhaven_unlocked", "1"); } catch (err) { /* нет доступа */ }
      } else {
        attempts++;
        result.textContent = attempts >= 3
          ? "Неверный пароль. Он видит, что ты пытаешься."
          : "Неверный пароль.";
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
