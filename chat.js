(function () {
  const chatHTML = `
    <div class="side-chat">
      <div class="chat-header">
        Приватный чат · <b>BlockHaven</b><br>
        <span style="font-size:11px;color:#666">Архив 2017 · Сообщения сохраняются</span>
      </div>
      <div class="chat-messages" id="chatMessages"></div>
      <div class="chat-input-area">
        <input type="text" id="chatInput" placeholder="Написать сообщение..." autocomplete="off">
        <div class="typing" id="typingIndicator"></div>
      </div>
    </div>
  `;
  document.body.insertAdjacentHTML("beforeend", chatHTML);

  const messagesEl = document.getElementById("chatMessages");
  const typingEl = document.getElementById("typingIndicator");
  const inputEl = document.getElementById("chatInput");

  // ===== Загрузка сохранённых сообщений =====
  let chatHistory = JSON.parse(localStorage.getItem("blockhaven_chat") || "[]");

  function saveChat() {
    localStorage.setItem("blockhaven_chat", JSON.stringify(chatHistory));
  }

  function addMessage(msg, save = true) {
    const div = document.createElement("div");
    div.className = "chat-msg" + 
      (msg.system ? " system" : "") + 
      (msg.unknown ? " unknown" : "") + 
      (msg.you ? " you" : "");
    
    div.innerHTML = `
      <span class="name">${msg.name}</span>
      <span class="time">${msg.time}</span><br>
      ${msg.text}
    `;
    messagesEl.appendChild(div);
    messagesEl.scrollTop = messagesEl.scrollHeight;

    if (save) {
      chatHistory.push(msg);
      // Храним только последние 80 сообщений
      if (chatHistory.length > 80) chatHistory.shift();
      saveChat();
    }
  }

  // Если есть сохранённые — показываем их, иначе архив
  if (chatHistory.length > 0) {
    chatHistory.forEach(msg => addMessage(msg, false));
  } else {
    const archive = [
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
    ];
    archive.forEach(msg => addMessage(msg));
  }

  // ===== Умные ответы Unknown =====
  function getReply(text) {
    const t = text.toLowerCase();

    // Шифры и загадки
    if (t.includes("кто ты") || t.includes("как зовут") || t.includes("имя")) {
      return Math.random() > 0.5 
        ? "Имя не имеет значения." 
        : "Wkh odvw sodbhu lv qrw rqh ri xv."; // шифр Цезаря
    }
    if (t.includes("майкл") || t.includes("michael")) {
      return "Он ушёл сам. Не ищи его.";
    }
    if (t.includes("дэниел") || t.includes("daniel")) {
      return "Он всё ещё ждёт ответа.";
    }
    if (t.includes("правда") || t.includes("truth")) {
      return "Правда спрятана там, где её не ищут.";
    }
    if (t.includes("шифр") || t.includes("код") || t.includes("загадка")) {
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

    // Обычные ответы
    const normal = [
      "Интересно.",
      "Продолжай.",
      "Я слушаю.",
      "Хм.",
      "Ты близко.",
      "Не останавливайся.",
      "Я видел это раньше.",
      "Осторожнее."
    ];
    return normal[Math.floor(Math.random() * normal.length)];
  }

  // Отправка сообщения игроком
  inputEl.addEventListener("keydown", function(e) {
    if (e.key === "Enter" && inputEl.value.trim() !== "") {
      const text = inputEl.value.trim();
      addMessage({
        name: "Вы",
        time: new Date().toLocaleString("ru-RU"),
        text: text,
        you: true
      });
      inputEl.value = "";

      // Unknown отвечает
      setTimeout(() => {
        typingEl.textContent = "Unknown печатает...";
        setTimeout(() => {
          typingEl.textContent = "";
          addMessage({
            name: "Unknown",
            time: new Date().toLocaleString("ru-RU"),
            text: getReply(text),
            unknown: true
          });
        }, 1400 + Math.random() * 1600);
      }, 500);
    }
  });

  // Unknown иногда пишет сам
  function randomVisit() {
    const phrases = [
      "Ты всё ещё здесь?",
      "Я вижу, что ты читаешь архив.",
      "Некоторые вещи лучше не находить.",
      "Он ушёл. Я остался.",
      "Сдвиг 3.",
      "Ты ищешь правду или просто смотришь?"
    ];
    typingEl.textContent = "Unknown печатает...";
    setTimeout(() => {
      typingEl.textContent = "";
      addMessage({
        name: "Unknown",
        time: new Date().toLocaleString("ru-RU"),
        text: phrases[Math.floor(Math.random() * phrases.length)],
        unknown: true
      });
    }, 1600 + Math.random() * 1400);
  }

  setTimeout(randomVisit, 18000);
  setInterval(randomVisit, 55000 + Math.random() * 40000);

})();
