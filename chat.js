(function () {
  "use strict";

  // ===================== НАСТРОЙКИ =====================
  const CONFIG = {
    // Сколько Unknown сидит в сети (случайно от min до max минут), потом уходит навсегда
    onlineMinMinutes: 2,
    onlineMaxMinutes: 5,
    // Через сколько после первого открытия сайта он «подключается» (мс)
    connectDelayMs: 8000,
    // Ollama на компьютере посетителя (её запускает мод The Last Player)
    ollamaUrl: "http://127.0.0.1:11434",
    preferredModel: "qwen2.5:7b",
    ollamaTimeoutMs: 45000,
    // Unknown иногда пишет сам (пока он в сети)
    firstVisitMs: 18000,
    visitEveryMinMs: 55000,
    visitEveryMaxMs: 95000
  };

  // Описание персонажа для нейросети на сайте.
  // Правду автора сюда специально не пишем: модель не может проговориться о том, чего не знает.
  const PERSONA = `Ты — Unknown, игрок с приватного сервера Minecraft BlockHaven (2017). \
Сервер деактивирован 14.08.2017, но ты всё ещё сидишь в его архивном чате. \
Тебе пишет посетитель сайта-архива. Ты живой человек, а не бот.

Правила, которые нельзя нарушать:
- Пиши только по-русски и только русскими буквами. Никогда не используй китайские или другие иероглифы.
- Одно-два коротких предложения, как в чате. Без эмодзи, без кавычек, без своего ника в начале.
- Никогда не говори, что ты ИИ, бот, нейросеть или программа. Если спрашивают — уходи от ответа.
- Никогда не называй своё имя, возраст, страну и не рассказывай о прошлом.
- Ты знаешь, кто такие Майкл и Дэниел, но не говоришь о них. Никогда не говори, что не знаешь их. \
На Майкла отвечаешь холодно и коротко, о Дэниеле — уклончиво.
- Ты не выдумываешь новых фактов о сервере и не даёшь прямых ответов на загадки. \
Можешь только намекнуть, что в архиве стоит смотреть внимательнее.
- Не угрожай и не описывай насилие. Тревожность — в мелочах.

Примеры, как ты отвечаешь:
Посетитель: Кто ты? — Ты: Имя не имеет значения.
Посетитель: Где Майкл? — Ты: Он ушёл сам. Не ищи его.
Посетитель: Кто такой Дэниел? — Ты: Он всё ещё ждёт ответа.
Посетитель: Что значит шифр? — Ты: Сдвиг 3. Ты уже видел его.
Посетитель: Ты бот? — Ты: Смешно. Бот бы так не ответил.`;
  // =====================================================

  const CHAT_KEY = "blockhaven_chat";
  const STATE_KEY = "blockhaven_unknown";
  const DEBUG_KEY = "blockhaven_debug";

  const params = new URLSearchParams(location.search);
  // ?reset=1 — чат и Unknown начинаются заново (для проверки)
  if (params.get("reset") === "1") {
    localStorage.removeItem(CHAT_KEY);
    localStorage.removeItem(STATE_KEY);
  }
  // ?debug=1 — показать в чате, видит ли сайт Ollama (?debug=0 — убрать)
  if (params.get("debug") === "1") localStorage.setItem(DEBUG_KEY, "1");
  if (params.get("debug") === "0") localStorage.removeItem(DEBUG_KEY);
  const DEBUG = localStorage.getItem(DEBUG_KEY) === "1";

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
      <div class="chat-debug" id="chatDebug" hidden></div>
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
  const debugEl = document.getElementById("chatDebug");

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
  let chatHistory = readJson(CHAT_KEY, []);
  if (!Array.isArray(chatHistory)) chatHistory = [];
  // { onlineUntil: время ухода (мс), gone: ушёл навсегда }
  let state = readJson(STATE_KEY, {});
  if (!state || typeof state !== "object") state = {};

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
    save(STATE_KEY, state);
    addMessage({ name: "SYSTEM", time: now(), text: "Игрок Unknown подключился", system: true });
    startOnline();
  }

  function startOnline() {
    setStatus(true);
    timers.push(setTimeout(goOffline, Math.max(0, state.onlineUntil - Date.now())));
    timers.push(setTimeout(randomVisit, CONFIG.firstVisitMs));
    scheduleVisit();
  }

  function goOffline() {
    if (state.gone) return;
    state.gone = true;
    save(STATE_KEY, state);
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
      state = readJson(STATE_KEY, {}) || {};  // вдруг подключился в другой вкладке
      if (state.onlineUntil || state.gone) {
        if (isOnline()) startOnline(); else setStatus(false);
      } else {
        connect();
      }
    }, CONFIG.connectDelayMs);
  }

  // ===================================================================
  //  Ответы: Ollama (если есть) или заготовленные фразы
  // ===================================================================

  function getReply(text) {
    const t = text.toLowerCase();

    if (t.includes("кто ты") || t.includes("как зовут") || t.includes("имя")) {
      return Math.random() > 0.5
        ? "Имя не имеет значения."
        : "Wkh odvw sodbhu lv qrw rqh ri xv."; // шифр Цезаря
    }
    if (t.includes("майкл") || t.includes("michael")) {
      return "Он ушёл сам. Не ищи его.";
    }
    if (["дэниел", "дэниэл", "даниэл", "даниел", "дениал", "дениел", "daniel", "danny"].some(n => t.includes(n))) {
      return "Он всё ещё ждёт ответа.";
    }
    if (t.includes("правд") || t.includes("truth")) {
      return "Правда спрятана там, где её не ищут.";
    }
    if (t.includes("шифр") || t.includes("код") || t.includes("загадк")) {
      return "Сдвиг 3. Ты уже видел его.";
    }
    if (t.includes("привет") || t.includes("здравств")) {
      return "Я знал, что ты напишешь.";
    }
    if (t.includes("пока") || t.includes("уйти")) {
      return "Ты ещё вернёшься. Все возвращаются.";
    }
    if (t.includes("помоги") || t.includes("help")) {
      return "Я уже помогаю. Просто смотри внимательнее.";
    }

    const normal = [
      "Интересно.", "Продолжай.", "Я слушаю.", "Хм.",
      "Ты близко.", "Не останавливайся.", "Я видел это раньше.", "Осторожнее."
    ];
    return normal[Math.floor(Math.random() * normal.length)];
  }

  // ===== Ollama =====
  let ollamaModel = null;     // имя модели; false — недоступна; null — ещё не проверяли
  let ollamaCheckedAt = 0;

  function debug(text) {
    if (!DEBUG) return;
    debugEl.hidden = false;
    debugEl.textContent = "Ollama: " + text;
  }

  async function fetchWithTimeout(url, options, ms) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), ms);
    try {
      return await fetch(url, Object.assign({}, options, { signal: controller.signal }));
    } finally {
      clearTimeout(timer);
    }
  }

  /** Есть ли у посетителя Ollama, которая пускает этот сайт. Если нет — перепроверка раз в 30 с. */
  async function detectOllama() {
    if (ollamaModel) return ollamaModel;
    if (ollamaModel === false && Date.now() - ollamaCheckedAt < 30000) return false;
    ollamaCheckedAt = Date.now();
    debug("проверка...");
    try {
      // Долгий таймаут: браузер может сначала спросить разрешение на доступ к локальной сети
      const r = await fetchWithTimeout(CONFIG.ollamaUrl + "/api/tags", {}, 20000);
      if (!r.ok) throw new Error("HTTP " + r.status);
      const data = await r.json();
      const names = (data.models || []).map(m => m.name);
      ollamaModel = names.includes(CONFIG.preferredModel) ? CONFIG.preferredModel : (names[0] || false);
      debug(ollamaModel ? "подключена, модель " + ollamaModel : "запущена, но нет ни одной модели (ollama pull " + CONFIG.preferredModel + ")");
    } catch (e) {
      ollamaModel = false;
      debug("нет связи. Ollama не запущена, или сайт не разрешён в OLLAMA_ORIGINS, или браузер запретил доступ к локальной сети. Отвечают заготовки.");
    }
    return ollamaModel;
  }

  async function askOllama(text) {
    const model = await detectOllama();
    if (!model) return null;

    const messages = [{ role: "system", content: PERSONA }];
    // последние сообщения этого чата — чтобы он помнил разговор
    chatHistory.filter(m => !m.system).slice(-11, -1).forEach(m => {
      messages.push({ role: m.unknown ? "assistant" : "user", content: String(m.text) });
    });
    messages.push({ role: "user", content: text });

    try {
      for (const temperature of [0.6, 0.3]) {       // сбился на иероглифы — второй, спокойный запрос
        const r = await fetchWithTimeout(CONFIG.ollamaUrl + "/api/chat", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            model: model,
            messages: messages,
            stream: false,
            keep_alive: "30m",
            options: { temperature: temperature, top_p: 0.9, repeat_penalty: 1.1, num_predict: 100 }
          })
        }, CONFIG.ollamaTimeoutMs);
        if (!r.ok) {
          debug("ошибка " + r.status + " от модели " + model);
          return null;
        }
        const data = await r.json();
        const answer = clean(data && data.message && data.message.content);
        if (answer && !hasForeign(answer)) return answer;
        if (temperature === 0.3) return cutForeign(answer);
      }
    } catch (e) {
      debug("запрос не прошёл (" + (e.name === "AbortError" ? "слишком долго" : e.message) + ")");
      ollamaModel = null;    // в следующий раз проверим заново
    }
    return null;
  }

  const FOREIGN = /[\u0600-\u06ff\u0e00-\u0e7f\u3040-\u30ff\u3400-\u4dbf\u4e00-\u9fff\uac00-\ud7af\uf900-\ufaff]/;

  function hasForeign(s) {
    return FOREIGN.test(s || "");
  }

  /** Обрезает ответ до первого иероглифа; если почти ничего не осталось — null. */
  function cutForeign(s) {
    if (!s) return null;
    const i = s.search(FOREIGN);
    let head = (i >= 0 ? s.slice(0, i) : s).trim();
    const stop = Math.max(head.lastIndexOf("."), head.lastIndexOf("!"), head.lastIndexOf("?"));
    head = stop >= 8 ? head.slice(0, stop + 1) : head.replace(/[\s,;:"«»-]+$/, "") + "...";
    return head.replace(/[^\p{L}]/gu, "").length < 4 ? null : head;
  }

  function clean(raw) {
    if (!raw) return null;
    let s = String(raw).replace(/<think>[\s\S]*?<\/think>/g, "").replace(/\s+/g, " ").trim();
    s = s.replace(/^<?unknown>?\s*:?\s*/i, "").replace(/^["«]/, "").replace(/["»]$/, "");
    if (s.length > 220) s = s.slice(0, 220).trim() + "...";
    return s.trim() || null;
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

    const started = Date.now();
    await sleep(500);
    if (isOnline()) typingEl.textContent = "Unknown печатает...";

    let reply = null;
    try {
      reply = await askOllama(text);
    } catch (err) {
      reply = null;
    }
    reply = reply || getReply(text);

    // «печатает» хотя бы 1.4–3 с
    const minTyping = 1400 + Math.random() * 1600;
    await sleep(Math.max(0, minTyping - (Date.now() - started)));

    typingEl.textContent = "";
    busy = false;
    if (!isOnline()) return;          // пока «печатал», успел уйти
    addMessage({ name: "Unknown", time: now(), text: reply, unknown: true });
  });

  function sleep(ms) {
    return new Promise(resolve => setTimeout(resolve, ms));
  }

  // ===== Unknown иногда пишет сам (только пока в сети) =====
  function randomVisit() {
    if (!isOnline() || busy) return;
    const phrases = [
      "Ты всё ещё здесь?",
      "Я вижу, что ты читаешь архив.",
      "Некоторые вещи лучше не находить.",
      "Он ушёл. Я остался.",
      "Сдвиг 3.",
      "Ты ищешь правду или просто смотришь?"
    ];
    busy = true;
    typingEl.textContent = "Unknown печатает...";
    timers.push(setTimeout(() => {
      typingEl.textContent = "";
      busy = false;
      if (!isOnline()) return;
      addMessage({
        name: "Unknown",
        time: now(),
        text: phrases[Math.floor(Math.random() * phrases.length)],
        unknown: true
      });
    }, 1600 + Math.random() * 1400));
  }

  function scheduleVisit() {
    const delay = CONFIG.visitEveryMinMs + Math.random() * (CONFIG.visitEveryMaxMs - CONFIG.visitEveryMinMs);
    timers.push(setTimeout(() => {
      randomVisit();
      if (isOnline()) scheduleVisit();
    }, delay));
  }

  if (DEBUG) detectOllama();
})();
