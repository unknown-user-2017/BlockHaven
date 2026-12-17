(function () {
  // Создаём чат
  const chatHTML = `
    <div class="side-chat">
      <div class="chat-header">
        Приватный чат · <b>BlockHaven</b><br>
        <span style="font-size:11px;color:#666">Архив 2017</span>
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

  // Архивные сообщения
  const archive = [
    { name: "Daniel_77", time: "12.03.2017 22:14", text: "Сервер пустой сегодня." },
    { name: "xX_Shadow_Xx", time: "12.03.2017 22:31", text: "Я видел кого-то у портала." },
    { name: "Daniel_77", time: "12.03.2017 22:33", text: "Кого?" },
    { name: "xX_Shadow_Xx", time: "12.03.2017 22:35", text: "Не знаю. Он просто стоял." },
    { name: "SYSTEM", time: "13.03.2017 01:02", text: "Игрок Unknown подключился", system: true },
    { name: "Unknown", time: "13.03.2017 01:04", text: "Вы всё ещё здесь?", unknown: true },
    { name: "Daniel_77", time: "13.03.2017 01:06", text: "Кто ты?" },
    { name: "Unknown", time: "13.03.2017 01:08", text: "Просто человек, который тоже иногда заходит сюда.", unknown: true },
    { name: "SYSTEM", time: "14.08.2017 03:41", text: "Сервер деактивирован", system: true },
    { name: "Unknown", time: "14.08.2017 03:42", text: "Я ещё здесь.", unknown: true }
  ];

  function addMessage(msg) {
    const div = document.createElement("div");
    div.className = "chat-msg" + (msg.system ? " system" : "") + (msg.unknown ? " unknown" : "");
    div.innerHTML = `
      <span class="name">${msg.name}</span>
      <span class="time">${msg.time}</span><br>
      ${msg.text}
    `;
    messagesEl.appendChild(div);
    messagesEl.scrollTop = messagesEl.scrollHeight;
  }

  // Загружаем старые сообщения
  archive.forEach(addMessage);

  // ===== Ответы игрока =====
  const replies = {
    "кто ты": "Имя не имеет значения.",
    "кто ты?": "Имя не имеет значения.",
    "как тебя зовут": "Можешь звать меня как угодно.",
    "что ты здесь делаешь": "То же, что и ты. Смотрю.",
    "ты здесь": "Да.",
    "привет": "Я знал, что ты напишешь.",
    "пока": "Ты ещё вернёшься.",
    "правда": "Ты уже близко.",
    "майкл": "Он ушёл сам.",
    "дэниел": "Он до сих пор ждёт.",
    "default": "..."
  };

  inputEl.addEventListener("keydown", function(e) {
    if (e.key === "Enter" && inputEl.value.trim() !== "") {
      const text = inputEl.value.trim();
      addMessage({
        name: "Вы",
        time: new Date().toLocaleString("ru-RU"),
        text: text
      });
      inputEl.value = "";

      // Unknown отвечает
      setTimeout(() => {
        typingEl.textContent = "Unknown печатает...";
        setTimeout(() => {
          typingEl.textContent = "";
          const lower = text.toLowerCase();
          let answer = replies.default;
          for (let key in replies) {
            if (lower.includes(key)) {
              answer = replies[key];
              break;
            }
          }
          addMessage({
            name: "Unknown",
            time: new Date().toLocaleString("ru-RU"),
            text: answer,
            unknown: true
          });
        }, 1500 + Math.random() * 1500);
      }, 600);
    }
  });

  // ===== Unknown иногда сам пишет =====
  function unknownVisit() {
    const phrases = [
      "Ты всё ещё читаешь?",
      "Я вижу тебя.",
      "Не стоило сюда возвращаться.",
      "Он ушёл. Я остался.",
      "Ты ищешь правду?"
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
    }, 1800 + Math.random() * 1200);
  }

  // Первый раз через 12 секунд, потом периодически
  setTimeout(unknownVisit, 12000);
  setInterval(unknownVisit, 50000 + Math.random() * 30000);

})();
