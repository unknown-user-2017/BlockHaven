(function () {
  "use strict";

  // ===================== НАСТРОЙКИ =====================
  const CONFIG = {
    // Сколько Unknown сидит в сети (случайно от min до max минут), потом уходит навсегда
    onlineMinMinutes: 2,
    onlineMaxMinutes: 5,
    // Через сколько после первого открытия сайта он «подключается» (мс)
    connectDelayMs: 8000,
    // Unknown иногда пишет сам (пока он в сети)
    firstVisitMs: 20000,
    visitEveryMinMs: 50000,
    visitEveryMaxMs: 90000,
    // Сколько он «печатает» ответ (мс)
    typingMinMs: 1300,
    typingMaxMs: 3200
  };
  // Все фразы Unknown лежат в файле unknown-replies.js
  const R = window.UNKNOWN_REPLIES || { topics: [], generic: {}, visits: {} };
  // =====================================================

  const CHAT_KEY = "blockhaven_chat";
  const STATE_KEY = "blockhaven_unknown";
  const USED_KEY = "blockhaven_used";
  localStorage.removeItem("blockhaven_debug");   // осталось от старой версии сайта

  // ?reset=1 — чат и Unknown начинаются заново (для проверки)
  if (new URLSearchParams(location.search).get("reset") === "1") {
    [CHAT_KEY, STATE_KEY, USED_KEY, "blockhaven_unlocked"].forEach(k => localStorage.removeItem(k));
  }

  // ===== Разметка =====
  const chat = document.createElement("aside");
  chat.className = "side-chat";
  chat.setAttribute("aria-label", "Приватный чат");
  chat.innerHTML = `
    <div class="chat-header">
      <button class="chat-close" type="button" aria-label="Закрыть чат">✕</button>
      <div class="chat-title">Приватный чат · <b>BlockHaven</b></div>
      <div class="chat-sub">Архив 2017 · Сообщения сохраняются</div>
      <div class="chat-status" id="unknownStatus"><span class="dot"></span><span class="label">Unknown: не в сети</span></div>
    </div>
    <div class="chat-messages" id="chatMessages" aria-live="polite"></div>
    <div class="chat-input-area">
      <form class="chat-form" id="chatForm" autocomplete="off">
        <input type="text" id="chatInput" placeholder="Написать сообщение..." maxlength="300" aria-label="Сообщение">
        <button type="submit" aria-label="Отправить">➤</button>
      </form>
      <div class="typing" id="typingIndicator"></div>
    </div>
  `;
  document.body.appendChild(chat);
  document.body.classList.add("has-chat");

  const toggle = document.createElement("button");
  toggle.type = "button";
  toggle.className = "chat-toggle";
  toggle.innerHTML = `Чат<span class="badge">1</span>`;
  document.body.appendChild(toggle);

  const messagesEl = document.getElementById("chatMessages");
  const typingEl = document.getElementById("typingIndicator");
  const inputEl = document.getElementById("chatInput");
  const formEl = document.getElementById("chatForm");
  const statusEl = document.getElementById("unknownStatus");

  // На телефоне чат открывается кнопкой
  toggle.addEventListener("click", () => {
    document.body.classList.add("chat-open");
    toggle.classList.remove("unread");
    messagesEl.scrollTop = messagesEl.scrollHeight;
    inputEl.focus();
  });
  chat.querySelector(".chat-close").addEventListener("click", () => {
    document.body.classList.remove("chat-open");
  });

  function chatVisible() {
    return getComputedStyle(toggle).display === "none" || document.body.classList.contains("chat-open");
  }

  // ===== Сохранённые данные =====
  function readJson(key, fallback) {
    try {
      const v = JSON.parse(localStorage.getItem(key));
      return v == null ? fallback : v;
    } catch (e) {
      return fallback;
    }
  }

  function save(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch (e) {
      // приватный режим / нет места — просто не сохраняем
    }
  }

  let chatHistory = readJson(CHAT_KEY, []);
  if (!Array.isArray(chatHistory)) chatHistory = [];
  // { onlineUntil: время ухода (мс), gone: ушёл навсегда, lastTopic, asked: сколько написал посетитель }
  let state = readJson(STATE_KEY, {});
  if (!state || typeof state !== "object") state = {};
  let used = readJson(USED_KEY, {});
  if (!used || typeof used !== "object") used = {};

  function saveState() {
    save(STATE_KEY, state);
  }

  function now() {
    return new Date().toLocaleString("ru-RU", {
      day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit"
    }).replace(",", "");
  }

  function addMessage(msg, store = true) {
    const div = document.createElement("div");
    div.className = "chat-msg" +
      (msg.system ? " system" : "") +
      (msg.unknown ? " unknown" : "") +
      (msg.you ? " you" : "");

    // textContent, а не innerHTML: текст из чата не может стать кодом на странице
    const name = document.createElement("span");
    name.className = "name";
    name.textContent = msg.name;
    const time = document.createElement("span");
    time.className = "time";
    time.textContent = msg.time;
    const text = document.createElement("span");
    text.className = "text";
    text.textContent = String(msg.text);
    div.append(name, time, text);

    messagesEl.appendChild(div);
    messagesEl.scrollTop = messagesEl.scrollHeight;

    if (store) {
      chatHistory.push(msg);
      if (chatHistory.length > 80) chatHistory.shift();   // храним последние 80
      save(CHAT_KEY, chatHistory);
      if (msg.unknown && !chatVisible()) toggle.classList.add("unread");
    }
  }

  // Если есть сохранённые — показываем их, иначе архив
  if (chatHistory.length > 0) {
    chatHistory.forEach(msg => addMessage(msg, false));
  } else {
    [
      { name: "Daniel_77", time: "12.03.2017 22:14", text: "Сервер пустой сегодня." },
      { name: "xX_Shadow_Xx", time: "12.03.2017 22:31", text: "Я видел кого-то у портала." },
      { name: "StillHere", time: "12.03.2017 22:40", text: "Конкурс на лучшую постройку до пятницы." },
      { name: "PixelFox", time: "12.03.2017 23:01", text: "Кто идёт в Энд?" },
      { name: "NoName_77", time: "13.03.2017 00:12", text: "Не ходите одни." },
      { name: "SYSTEM", time: "13.03.2017 01:02", text: "Игрок Unknown подключился", system: true },
      { name: "Unknown", time: "13.03.2017 01:04", text: "Вы всё ещё здесь?", unknown: true },
      { name: "Daniel_77", time: "13.03.2017 01:06", text: "Кто ты?" },
      { name: "Unknown", time: "13.03.2017 01:08", text: "Просто человек, который тоже иногда заходит сюда.", unknown: true },
      { name: "SYSTEM", time: "14.08.2017 03:41", text: "Сервер деактивирован", system: true },
      { name: "Unknown", time: "14.08.2017 03:42", text: "Я ещё здесь.", unknown: true }
    ].forEach(msg => addMessage(msg, true));
    toggle.classList.remove("unread");
  }

  // ===================================================================
  //  В сети / не в сети
  // ===================================================================

  const timers = [];
  let busy = false;

  function isOnline() {
    return !state.gone && !!state.onlineUntil && Date.now() < state.onlineUntil;
  }

  function setStatus(online) {
    statusEl.classList.toggle("online", online);
    statusEl.querySelector(".label").textContent = online ? "Unknown: в сети" : "Unknown: не в сети";
    // «Онлайн: 0» в шапке превращается в 1, пока он здесь
    document.querySelectorAll("[data-online]").forEach(el => {
      el.textContent = online ? "1" : "0";
      el.classList.toggle("on", online);
    });
  }

  function connect() {
    const minutes = CONFIG.onlineMinMinutes +
      Math.random() * (CONFIG.onlineMaxMinutes - CONFIG.onlineMinMinutes);
    state.onlineUntil = Date.now() + minutes * 60 * 1000;
    saveState();
    addMessage({ name: "SYSTEM", time: now(), text: "Игрок Unknown подключился", system: true });
    startOnline();
  }

  function startOnline() {
    setStatus(true);
    const left = Math.max(0, state.onlineUntil - Date.now());
    // иногда прощается за несколько секунд до ухода
    if (left > 12000 && Math.random() < 0.5) {
      timers.push(setTimeout(() => say(pick("farewell", R.farewell), true), left - 7000));
    }
    timers.push(setTimeout(goOffline, left));
    timers.push(setTimeout(randomVisit, CONFIG.firstVisitMs));
    scheduleVisit();
  }

  function goOffline() {
    if (state.gone) return;
    state.gone = true;
    saveState();
    timers.forEach(clearTimeout);
    typingEl.textContent = "";
    setStatus(false);
    addMessage({ name: "SYSTEM", time: now(), text: "Игрок Unknown отключился", system: true });
    if (chatVisible()) {
      chat.classList.add("glitch");
      setTimeout(() => chat.classList.remove("glitch"), 1300);
    }
  }

  // Другая вкладка сайта могла увидеть, что он ушёл
  window.addEventListener("storage", e => {
    if (e.key !== STATE_KEY) return;
    const fresh = readJson(STATE_KEY, {});
    if (fresh && fresh.gone && !state.gone) {
      state = fresh;
      timers.forEach(clearTimeout);
      typingEl.textContent = "";
      setStatus(false);
    }
  });

  // При загрузке страницы
  if (state.gone) {
    setStatus(false);
  } else if (state.onlineUntil) {
    if (Date.now() < state.onlineUntil) startOnline();
    else goOffline();                         // время вышло, пока сайт был закрыт
  } else {
    setStatus(false);
    setTimeout(() => {
      const fresh = readJson(STATE_KEY, {}) || {};   // вдруг подключился в другой вкладке
      if (fresh.onlineUntil || fresh.gone) {
        state = fresh;
        if (isOnline()) startOnline(); else setStatus(false);
      } else {
        connect();
      }
    }, CONFIG.connectDelayMs);
  }

  // ===================================================================
  //  Ответы
  // ===================================================================

  /** Случайная фраза из списка, без повторов, пока список не кончится. */
  function pick(key, list) {
    if (!list || !list.length) return null;
    let seen = Array.isArray(used[key]) ? used[key].filter(i => i < list.length) : [];
    if (seen.length >= list.length) seen = [];
    const free = list.map((_, i) => i).filter(i => !seen.includes(i));
    const i = free[Math.floor(Math.random() * free.length)];
    seen.push(i);
    used[key] = seen;
    save(USED_KEY, used);
    return list[i];
  }

  function normalize(text) {
    return String(text).toLowerCase().replace(/ё/g, "е")
      .replace(/\){2,}|\(\(+/g, " хаха ")                // ))) — смех
      .replace(/(\d)[.:\/](\d)/g, "$1.$2")                 // 14.03, 03:41
      .replace(/[^\p{L}\p{N}.\s]/gu, " ")
      .replace(/\.(?!\d)|(?<!\d)\./g, " ")                // точки оставляем только в датах
      .replace(/\s+/g, " ").trim();
  }

  function tokensOf(norm) {
    return norm.split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  }

  function matches(key, norm, tokens) {
    if (key[0] === "^") return tokens.some(t => t.startsWith(key.slice(1)));
    if (key[0] === "=") return tokens.includes(key.slice(1));
    if (key[0] === "!") return tokensOf(norm).join(" ") === key.slice(1);
    return (" " + norm + " ").includes(key);
  }

  function findTopic(norm, tokens) {
    for (const topic of R.topics) {
      if (topic.onlyShort && tokens.length > 3) continue;
      if (topic.keys.some(k => matches(k, norm, tokens))) return topic;
    }
    return null;
  }

  // ===== Шифр Цезаря =====
  function shift(text, n) {
    return text.replace(/[a-z]/gi, ch => {
      const base = ch <= "Z" ? 65 : 97;
      return String.fromCharCode((ch.charCodeAt(0) - base + n + 26) % 26 + base);
    });
  }

  const ENGLISH_WORDS = ["the", "is", "not", "of", "us", "you", "who", "are", "i", "a", "and", "where", "what",
                         "nobody", "stays", "here", "last", "player", "one", "see", "me", "help", "am", "it"];

  function englishScore(text) {
    const words = text.toLowerCase().split(/[^a-z]+/).filter(Boolean);
    if (!words.length) return 0;
    return words.filter(w => ENGLISH_WORDS.includes(w)).length / words.length;
  }

  /** Сообщение написано шифром со сдвигом 3? */
  function isCaesar(text) {
    if (/[а-яё]/i.test(text) || !/[a-z]{2,}/i.test(text)) return false;
    return englishScore(shift(text, -3)) >= 0.34 && englishScore(text) < 0.2;
  }

  function isDecodedNote(norm) {
    return /last player is not one of us|nobody stays here|последний игрок не (один )?из нас|никто здесь не остается|никто не остается здесь/.test(norm);
  }

  function isEnglish(text) {
    return !/[а-яё]/i.test(text) && /[a-z]{2,}/i.test(text);
  }

  function isQuestion(text, tokens) {
    const qWords = ["кто", "что", "где", "когда", "зачем", "почему", "как", "какой", "какая", "сколько", "чей", "ли", "куда", "откуда"];
    return text.includes("?") || tokens.some(t => qWords.includes(t));
  }

  function isNight() {
    const h = new Date().getHours();
    return h >= 0 && h < 5;
  }

  /** Главная функция: что ответит Unknown на сообщение посетителя. */
  function getReply(text) {
    const norm = normalize(text);
    const tokens = tokensOf(norm);
    const last = state.lastText;
    state.lastText = norm;
    state.asked = (state.asked || 0) + 1;

    // то же сообщение второй раз подряд
    if (last && last === norm && norm.length > 1) return pick("repeat", R.repeat);

    if (isDecodedNote(norm)) {
      state.lastTopic = "cipher";
      return pick("decoded", R.decoded);
    }
    if (isCaesar(text)) return shift(pick("caesar", R.caesar), 3);

    // только знаки, без слов
    if (!tokens.length) return pick("short", R.generic.short);

    const topic = findTopic(norm, tokens);
    if (topic) {
      state.lastTopic = topic.id;
      const unlocked = localStorage.getItem("blockhaven_unlocked") === "1";
      if (unlocked && (topic.id === "michael" || topic.id === "truth" || topic.id === "password") && Math.random() < 0.6) {
        return pick("afterUnlock", R.afterUnlock);
      }
      return pick("topic:" + topic.id, topic.replies);
    }

    // переспросил: «почему?», «и?», «в смысле»
    const prev = R.topics.find(t => t.id === state.lastTopic);
    const joined = tokens.join(" ");
    if (prev && prev.followups && tokens.length <= 3 &&
        (R.followupWords || []).some(w => joined === w || joined.startsWith(w + " ") || tokens[0] === w)) {
      return pick("follow:" + prev.id, prev.followups);
    }

    if (isEnglish(text)) return pick("english", R.english);

    state.lastTopic = null;
    if (tokens.length <= 1 && norm.length <= 3) return pick("short", R.generic.short);
    if (isNight() && Math.random() < 0.3) return pick("night", R.generic.night);
    if (state.asked >= 8 && Math.random() < 0.35) return pick("late", R.generic.late);
    return isQuestion(text, tokens)
      ? pick("question", R.generic.question)
      : pick("statement", R.generic.statement);
  }

  // ===== Отправка сообщения =====
  formEl.addEventListener("submit", async e => {
    e.preventDefault();
    const text = inputEl.value.trim().slice(0, 300);
    if (!text) return;
    addMessage({ name: "Вы", time: now(), text: text, you: true });
    inputEl.value = "";

    // Ушёл — больше не отвечает. Никогда.
    if (!isOnline() || busy) return;
    busy = true;

    const reply = getReply(text) || "...";
    saveState();
    await sleep(400 + Math.random() * 600);
    if (isOnline()) typingEl.textContent = "Unknown печатает...";
    // чем длиннее ответ, тем дольше «печатает»
    const typing = Math.min(CONFIG.typingMaxMs, CONFIG.typingMinMs + reply.length * 25) + Math.random() * 600;
    await sleep(typing);

    typingEl.textContent = "";
    busy = false;
    if (!isOnline()) return;          // пока «печатал», успел уйти
    addMessage({ name: "Unknown", time: now(), text: reply, unknown: true });
  });

  function sleep(ms) {
    return new Promise(resolve => setTimeout(resolve, ms));
  }

  /** Unknown пишет сам. */
  function say(text, force) {
    if (!text || !isOnline() || (busy && !force)) return;
    busy = true;
    typingEl.textContent = "Unknown печатает...";
    timers.push(setTimeout(() => {
      typingEl.textContent = "";
      busy = false;
      if (!isOnline()) return;
      addMessage({ name: "Unknown", time: now(), text: text, unknown: true });
    }, 1500 + Math.random() * 1200));
  }

  // ===== Unknown иногда пишет сам (только пока в сети) =====
  function randomVisit() {
    const page = (location.pathname.split("/").pop() || "index.html").toLowerCase();
    const forPage = (R.visits || {})[page];
    const text = forPage && Math.random() < 0.5
      ? pick("visit:" + page, forPage)
      : pick("visit:any", (R.visits || {}).any);
    say(text, false);
  }

  function scheduleVisit() {
    const delay = CONFIG.visitEveryMinMs + Math.random() * (CONFIG.visitEveryMaxMs - CONFIG.visitEveryMinMs);
    timers.push(setTimeout(() => {
      randomVisit();
      if (isOnline()) scheduleVisit();
    }, delay));
  }

  // для проверки в консоли браузера: UnknownTest("где майкл?")
  window.UnknownTest = getReply;
})();
