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
  // Фразы Unknown: unknown-replies.js (русский) и unknown-replies-en.js (английский)
  const EMPTY = { topics: [], generic: {}, visits: {} };
  const REPLIES = {
    ru: window.UNKNOWN_REPLIES || EMPTY,
    en: window.UNKNOWN_REPLIES_EN || window.UNKNOWN_REPLIES || EMPTY
  };

  // Надписи чата на двух языках
  const UI = {
    ru: {
      chat: "Приватный чат", sub: "Архив 2017 · Сообщения сохраняются",
      online: "Unknown: в сети", offline: "Unknown: не в сети",
      placeholder: "Написать сообщение...", send: "Отправить", close: "Закрыть чат", toggle: "Чат",
      typing: "Unknown печатает...", you: "Вы",
      connected: "Игрок Unknown подключился", disconnected: "Игрок Unknown отключился",
      deactivated: "Сервер деактивирован"
    },
    en: {
      chat: "Private chat", sub: "Archive 2017 · Messages are saved",
      online: "Unknown: online", offline: "Unknown: offline",
      placeholder: "Write a message...", send: "Send", close: "Close chat", toggle: "Chat",
      typing: "Unknown is typing...", you: "You",
      connected: "Player Unknown joined", disconnected: "Player Unknown left",
      deactivated: "Server deactivated"
    }
  };

  // Старые сообщения архивного чата (2016–2017). id не менять: по ним чат запоминается у посетителей
  const ARCHIVE = [
    { id: "ny1", name: "Panda_Mia", time: "31.12.2016 23:58", ru: "С наступающим!!!", en: "Happy New Year!!!" },
    { id: "ny2", name: "Redstone_Rick", time: "31.12.2016 23:59", ru: "14 человек онлайн, рекорд", en: "14 people online, new record" },
    { id: "ny3", name: "BoneMask", time: "01.01.2017 00:00", ru: "Все в таверну!", en: "Everyone to the tavern!" },
    { id: "pvp1", name: "Artem_2005", time: "08.02.2017 20:15", ru: "gg, турнир мой", en: "gg, the tournament is mine" },
    { id: "pvp2", name: "Panda_Mia", time: "08.02.2017 20:16", ru: "реванш в субботу", en: "rematch on Saturday" },
    { id: "note1", name: "SnowyOwl", time: "10.03.2017 19:40", ru: "кто оставил бумажку в джунглях?", en: "who left a piece of paper in the jungle?" },
    { id: "note2", name: "Kira_Bunny", time: "10.03.2017 19:44", ru: "не я", en: "not me" },
    { id: "rab1", name: "CrazyCreeper", time: "11.03.2017 21:03", ru: "у меня кролики пропали", en: "my rabbits are gone" },
    { id: "a0", name: "Daniel_77", time: "12.03.2017 22:14", ru: "Сервер пустой сегодня.", en: "The server is empty today." },
    { id: "a1", name: "xX_Shadow_Xx", time: "12.03.2017 22:31", ru: "Я видел кого-то у портала.", en: "I saw someone by the portal." },
    { id: "a2", name: "StillHere", time: "12.03.2017 22:40", ru: "Конкурс на лучшую постройку до пятницы.", en: "Best build contest until Friday." },
    { id: "a3", name: "PixelFox", time: "12.03.2017 23:01", ru: "Кто идёт в Энд?", en: "Who's going to the End?" },
    { id: "a4", name: "NoName_77", time: "13.03.2017 00:12", ru: "Не ходите одни.", en: "Don't go alone." },
    { id: "a5", name: "SYSTEM", time: "13.03.2017 01:02", sys: "connected" },
    { id: "a6", name: "Unknown", time: "13.03.2017 01:04", ru: "Вы всё ещё здесь.", en: "Are you still here.", unknown: true },
    { id: "a7", name: "Daniel_77", time: "13.03.2017 01:06", ru: "Кто ты?", en: "Who are you?" },
    { id: "a8", name: "Unknown", time: "13.03.2017 01:08", ru: "Просто человек, который тоже иногда заходит сюда.", en: "Just a person who sometimes comes here too.", unknown: true },
    { id: "a9", name: "SYSTEM", time: "14.08.2017 03:41", sys: "deactivated" },
    { id: "a10", name: "Unknown", time: "14.08.2017 03:42", ru: "Я ещё здесь.", en: "I'm still here.", unknown: true }
  ];
  // в прошлой версии сообщения архива хранились по номеру 0–10
  const archiveById = id => ARCHIVE.find(a => a.id === (typeof id === "number" ? "a" + id : id));
  // =====================================================

  const CHAT_KEY = "blockhaven_chat";
  const STATE_KEY = "blockhaven_unknown";
  const USED_KEY = "blockhaven_used";
  localStorage.removeItem("blockhaven_debug");   // осталось от старой версии сайта

  // ?reset=1 — чат и Unknown начинаются заново (для проверки)
  if (new URLSearchParams(location.search).get("reset") === "1") {
    [CHAT_KEY, STATE_KEY, USED_KEY, "blockhaven_unlocked"].forEach(k => localStorage.removeItem(k));
  }

  function lang() {
    return window.BlockHavenLang ? window.BlockHavenLang() :
      (document.documentElement.getAttribute("data-lang") === "en" ? "en" : "ru");
  }
  function ui(key) { return UI[lang()][key]; }
  function R() { return REPLIES[lang()]; }

  // ===== Разметка =====
  const chat = document.createElement("aside");
  chat.className = "side-chat";
  chat.innerHTML = `
    <div class="chat-header">
      <button class="chat-close" type="button">✕</button>
      <div class="chat-title"><span class="t-chat"></span> · <b>BlockHaven</b></div>
      <div class="chat-sub"></div>
      <div class="chat-status" id="unknownStatus"><span class="dot"></span><span class="label"></span></div>
    </div>
    <div class="chat-messages" id="chatMessages" aria-live="polite"></div>
    <div class="chat-input-area">
      <form class="chat-form" id="chatForm" autocomplete="off">
        <input type="text" id="chatInput" maxlength="300">
        <button type="submit">➤</button>
      </form>
      <div class="typing" id="typingIndicator"></div>
    </div>
  `;
  document.body.appendChild(chat);
  document.body.classList.add("has-chat");

  const toggle = document.createElement("button");
  toggle.type = "button";
  toggle.className = "chat-toggle";
  toggle.innerHTML = `<span class="t-toggle"></span><span class="badge">1</span>`;
  document.body.appendChild(toggle);

  const messagesEl = document.getElementById("chatMessages");
  const typingEl = document.getElementById("typingIndicator");
  const inputEl = document.getElementById("chatInput");
  const formEl = document.getElementById("chatForm");
  const statusEl = document.getElementById("unknownStatus");
  const closeEl = chat.querySelector(".chat-close");
  const sendEl = formEl.querySelector("button");

  function applyUi() {
    chat.setAttribute("aria-label", ui("chat"));
    chat.querySelector(".t-chat").textContent = ui("chat");
    chat.querySelector(".chat-sub").textContent = ui("sub");
    closeEl.setAttribute("aria-label", ui("close"));
    sendEl.setAttribute("aria-label", ui("send"));
    inputEl.placeholder = ui("placeholder");
    inputEl.setAttribute("aria-label", ui("placeholder"));
    toggle.querySelector(".t-toggle").textContent = ui("toggle");
    if (typingEl.textContent) typingEl.textContent = ui("typing");
  }
  applyUi();

  // На телефоне чат открывается кнопкой
  toggle.addEventListener("click", () => {
    document.body.classList.add("chat-open");
    toggle.classList.remove("unread");
    messagesEl.scrollTop = messagesEl.scrollHeight;
    inputEl.focus();
  });
  closeEl.addEventListener("click", () => {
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
  // { onlineUntil: время ухода (мс), gone: ушёл навсегда, lastTopic, lastText, asked }
  let state = readJson(STATE_KEY, {});
  if (!state || typeof state !== "object") state = {};
  let used = readJson(USED_KEY, {});
  if (!used || typeof used !== "object") used = {};

  function saveState() {
    save(STATE_KEY, state);
  }

  function now() {
    return new Date().toLocaleString(lang() === "en" ? "en-GB" : "ru-RU", {
      day: "2-digit", month: "2-digit", year: "numeric", hour: "2-digit", minute: "2-digit"
    }).replace(",", "").replace(/\//g, ".");
  }

  /** Сообщения архива и системные пишутся на текущем языке сайта. */
  function view(msg) {
    const a = msg.arch != null ? archiveById(msg.arch) : null;
    if (a) {
      return { name: a.name, time: a.time, text: a.sys ? UI[lang()][a.sys] : a[lang()], system: !!a.sys, unknown: !!a.unknown };
    }
    return {
      name: msg.you ? ui("you") : msg.name,
      time: msg.time,
      text: msg.sys ? UI[lang()][msg.sys] : msg.text,
      system: !!msg.system || !!msg.sys,
      unknown: !!msg.unknown,
      you: !!msg.you
    };
  }

  /** Почерк Unknown: никаких «?» и «!», только точки. */
  function voice(s) {
    return s.replace(/[?!]+\.?/g, ".");
  }

  function render(msg) {
    const v = view(msg);
    const div = document.createElement("div");
    div.className = "chat-msg" + (v.system ? " system" : "") + (v.unknown ? " unknown" : "") + (v.you ? " you" : "");

    // textContent, а не innerHTML: текст из чата не может стать кодом на странице
    const name = document.createElement("span");
    name.className = "name";
    name.textContent = v.name;
    const time = document.createElement("span");
    time.className = "time";
    time.textContent = v.time;
    const text = document.createElement("span");
    text.className = "text";
    text.textContent = v.unknown ? voice(String(v.text)) : String(v.text);
    div.append(name, time, text);

    messagesEl.appendChild(div);
    messagesEl.scrollTop = messagesEl.scrollHeight;
  }

  function addMessage(msg) {
    render(msg);
    chatHistory.push(msg);
    if (chatHistory.length > 80) chatHistory.shift();   // храним последние 80
    save(CHAT_KEY, chatHistory);
    if (msg.unknown && !chatVisible()) toggle.classList.add("unread");
  }

  function renderAll() {
    messagesEl.textContent = "";
    chatHistory.forEach(render);
  }

  // Новый посетитель видит старый архивный чат
  if (chatHistory.length === 0) {
    chatHistory = ARCHIVE.map(a => ({ arch: a.id }));
    save(CHAT_KEY, chatHistory);
  }
  renderAll();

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
    statusEl.querySelector(".label").textContent = online ? ui("online") : ui("offline");
    // «Онлайн: 0» в шапке превращается в 1, пока он здесь
    document.querySelectorAll("[data-online]").forEach(el => {
      el.textContent = online ? "1" : "0";
      el.classList.toggle("on", online);
    });
    // безымянная строка в списке игроков
    document.querySelectorAll("[data-unknown-seen]").forEach(el => {
      el.textContent = online ? (lang() === "en" ? "now" : "сейчас") : "??.??.????";
      el.classList.toggle("on", online);
    });
  }

  function connect() {
    const minutes = CONFIG.onlineMinMinutes +
      Math.random() * (CONFIG.onlineMaxMinutes - CONFIG.onlineMinMinutes);
    state.onlineUntil = Date.now() + minutes * 60 * 1000;
    saveState();
    addMessage({ name: "SYSTEM", time: now(), sys: "connected" });
    startOnline();
  }

  function startOnline() {
    setStatus(true);
    const left = Math.max(0, state.onlineUntil - Date.now());
    // иногда прощается за несколько секунд до ухода
    if (left > 12000 && Math.random() < 0.5) {
      timers.push(setTimeout(() => say(() => pick("farewell", R().farewell), true), left - 7000));
    }
    timers.push(setTimeout(goOffline, left));
    timers.push(setTimeout(firstVisit, CONFIG.firstVisitMs));
    scheduleVisit();
  }

  function goOffline() {
    if (state.gone) return;
    state.gone = true;
    saveState();
    timers.forEach(clearTimeout);
    typingEl.textContent = "";
    setStatus(false);
    addMessage({ name: "SYSTEM", time: now(), sys: "disconnected" });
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

  // Переключили язык — перерисовываем чат
  document.addEventListener("blockhaven:lang", () => {
    applyUi();
    renderAll();
    setStatus(isOnline());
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
    key = lang() + ":" + key;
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
      .replace(/['’`]/g, "")                                // don't → dont
      .replace(/\){2,}|\(\(+/g, " хаха ")                   // ))) — смех
      .replace(/(\d)[.:\/](\d)/g, "$1.$2")                  // 14.03, 03:41
      .replace(/[^\p{L}\p{N}.\s]/gu, " ")
      .replace(/\.(?!\d)|(?<!\d)\./g, " ")                  // точки оставляем только в датах
      .replace(/\s+/g, " ").trim();
  }

  function tokensOf(norm) {
    return norm.split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  }

  function matches(key, norm, tokens) {
    const k = key.replace(/['’`]/g, "").toLowerCase();
    if (k[0] === "^") return tokens.some(t => t.startsWith(k.slice(1)));
    if (k[0] === "=") return tokens.includes(k.slice(1));
    if (k[0] === "!") return tokens.join(" ") === k.slice(1);
    return (" " + norm + " ").includes(k);
  }

  function findIn(set, norm, tokens) {
    for (const topic of set.topics) {
      if (topic.onlyShort && tokens.length > 3) continue;
      if (topic.keys.some(k => matches(k, norm, tokens))) return topic;
    }
    return null;
  }

  /** Ищем тему сначала по словам выбранного языка, потом второго; отвечаем всегда на выбранном. */
  function findTopic(norm, tokens) {
    const mine = R();
    const other = lang() === "en" ? REPLIES.ru : REPLIES.en;
    const found = findIn(mine, norm, tokens) || findIn(other, norm, tokens);
    if (!found) return null;
    return mine.topics.find(t => t.id === found.id) || found;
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

  // слова-вопросы: где угодно в сообщении / только в начале (английские is, do, can...)
  const Q_ANY = ["кто", "что", "где", "когда", "зачем", "почему", "как", "какой", "какая", "сколько", "чей", "ли",
                 "куда", "откуда", "who", "what", "where", "when", "why", "how", "which", "whose"];
  const Q_START = ["is", "are", "do", "does", "did", "can", "will", "would", "could", "have", "was", "were"];

  function isQuestion(text, tokens) {
    return text.includes("?") || Q_START.includes(tokens[0]) || tokens.some(t => Q_ANY.includes(t));
  }

  function isNight() {
    const h = new Date().getHours();
    return h >= 0 && h < 5;
  }

  /** Главная функция: что ответит Unknown на сообщение посетителя. */
  function getReply(text) {
    const set = R();
    const norm = normalize(text);
    const tokens = tokensOf(norm);
    const last = state.lastText;
    state.lastText = norm;
    state.asked = (state.asked || 0) + 1;

    // Его стёртое имя. Назвать имя — позвать его. Он отвечает и уходит навсегда.
    if (/(^|[^a-zа-я])(tenant|тенант)/.test(norm)) {
      state.nameSpoken = true;
      return lang() === "en" ? "You know my name." : "Ты знаешь моё имя.";
    }

    // то же сообщение второй раз подряд
    if (last && last === norm && norm.length > 1) return pick("repeat", set.repeat);

    if (isDecodedNote(norm)) {
      state.lastTopic = "cipher";
      return pick("decoded", set.decoded);
    }
    if (isCaesar(text)) return shift(pick("caesar", set.caesar), 3);

    // только знаки, без слов
    if (!tokens.length) return pick("short", set.generic.short);

    const topic = findTopic(norm, tokens);
    if (topic) {
      state.lastTopic = topic.id;
      const unlocked = localStorage.getItem("blockhaven_unlocked");
      const aboutFiles = topic.id === "michael" || topic.id === "truth" || topic.id === "password";
      if (unlocked === "2" && aboutFiles && Math.random() < 0.7) {
        // посетитель прочитал настоящий файл Майкла
        return pick("afterMichael", lang() === "en"
          ? ["You read what Michael wrote. He confessed himself.", "Now you know my name. Don't write it.", "Michael told everything. Almost everything."]
          : ["Ты прочитал, что написал Майкл. Он ведь сам признался.", "Теперь ты знаешь моё имя. Не пиши его.", "Майкл всё рассказал. Почти всё."]);
      }
      if (unlocked && aboutFiles && Math.random() < 0.6) {
        return pick("afterUnlock", set.afterUnlock);
      }
      return pick("topic:" + topic.id, topic.replies);
    }

    // переспросил: «почему?», «и?», «в смысле», "why?"
    const prev = set.topics.find(t => t.id === state.lastTopic);
    const joined = tokens.join(" ");
    const followWords = (REPLIES.ru.followupWords || []).concat(REPLIES.en.followupWords || []);
    if (prev && prev.followups && tokens.length <= 3 &&
        followWords.some(w => joined === w || joined.startsWith(w + " ") || tokens[0] === w)) {
      return pick("follow:" + prev.id, prev.followups);
    }

    // на русской версии английский текст — особые ответы
    if (lang() === "ru" && isEnglish(text) && set.english) return pick("english", set.english);

    state.lastTopic = null;
    if (tokens.length <= 1 && norm.length <= 3) return pick("short", set.generic.short);
    if (isNight() && Math.random() < 0.3) return pick("night", set.generic.night);
    if (state.asked >= 8 && Math.random() < 0.35) return pick("late", set.generic.late);
    return isQuestion(text, tokens)
      ? pick("question", set.generic.question)
      : pick("statement", set.generic.statement);
  }

  // ===== Отправка сообщения =====
  formEl.addEventListener("submit", async e => {
    e.preventDefault();
    const text = inputEl.value.trim().slice(0, 300);
    if (!text) return;
    addMessage({ name: "", time: now(), text: text, you: true });
    inputEl.value = "";

    // Ушёл — больше не отвечает. Никогда.
    if (!isOnline() || busy) return;
    busy = true;

    const reply = getReply(text) || "...";
    saveState();
    await sleep(400 + Math.random() * 600);
    if (isOnline()) typingEl.textContent = ui("typing");
    // чем длиннее ответ, тем дольше «печатает»
    const typing = Math.min(CONFIG.typingMaxMs, CONFIG.typingMinMs + reply.length * 25) + Math.random() * 600;
    await sleep(typing);

    typingEl.textContent = "";
    busy = false;
    if (!isOnline()) return;          // пока «печатал», успел уйти
    addMessage({ name: "Unknown", time: now(), text: reply, unknown: true });
    if (state.nameSpoken) setTimeout(goOffline, 2500);
  });

  function sleep(ms) {
    return new Promise(resolve => setTimeout(resolve, ms));
  }

  /** Unknown пишет сам. Фраза выбирается в момент отправки — на том языке, что выбран тогда. */
  function say(getText, force) {
    if (!isOnline() || (busy && !force)) return;
    busy = true;
    typingEl.textContent = ui("typing");
    timers.push(setTimeout(() => {
      typingEl.textContent = "";
      busy = false;
      const text = getText();
      if (!text || !isOnline()) return;
      addMessage({ name: "Unknown", time: now(), text: text, unknown: true });
    }, 1500 + Math.random() * 1200));
  }

  // ===== Первое, что он пишет: слово для игры =====
  // Мод не видит, что игрок был на сайте (сайт ничего не отправляет). Поэтому Unknown даёт слово:
  // игрок пишет его в чат Minecraft, и Мартин в игре понимает, что игрок «был там».
  function firstVisit() {
    const code = R().code;
    if (state.codeGiven || !code || !code.length) { randomVisit(); return; }
    state.codeGiven = true;
    saveState();
    code.forEach((line, i) => timers.push(setTimeout(() => say(() => line, true), i * 5000)));
  }

  // ===== Unknown иногда пишет сам (только пока в сети) =====
  function randomVisit() {
    say(() => {
      const page = (location.pathname.split("/").pop() || "index.html").toLowerCase();
      const visits = R().visits || {};
      return visits[page] && Math.random() < 0.5
        ? pick("visit:" + page, visits[page])
        : pick("visit:any", visits.any);
    }, false);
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
