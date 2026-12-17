// Боковой чат + эффект «сайт когда-то жил»
(function () {
  const chatHTML = `
    <div class="side-chat">
      <div class="chat-header">
        Приватный чат · <b>BlockHaven</b><br>
        <span style="font-size:11px;color:#666">Архив 2017 · Только чтение</span>
      </div>
      <div class="chat-messages" id="chatMessages"></div>
      <div class="chat-input-area">
        <input type="text" placeholder="Чат закрыт..." disabled>
        <div class="typing" id="typingIndicator"></div>
      </div>
    </div>
  `;

  document.body.insertAdjacentHTML("beforeend", chatHTML);

  const messagesEl = document.getElementById("chatMessages");
  const typingEl = document.getElementById("typingIndicator");

  // Старые сообщения (2017)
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

  // Загружаем архив
  archive.forEach(addMessage);

  // Иногда появляется Unknown и «печатает»
  function unknownVisit() {
    const phrases = [
      "Ты читаешь архив?",
      "Я вижу, что ты здесь.",
      "Не стоило возвращаться.",
      "Он ушёл. Я остался.",
      "Ты ищешь правду?"
    ];

    setTimeout(() => {
      typingEl.textContent = "Unknown печатает...";
      setTimeout(() => {
        typingEl.textContent = "";
        addMessage({
          name: "Unknown",
          time: new Date().toLocaleString("ru-RU"),
          text: phrases[Math.floor(Math.random() * phrases.length)],
          unknown: true
        });
      }, 2200 + Math.random() * 1800);
    }, 15000 + Math.random() * 25000);
  }

  // Запускаем случайные появления
  setTimeout(unknownVisit, 8000);
  setInterval(unknownVisit, 45000 + Math.random() * 30000);

  // Лёгкое «дыхание» онлайн-статуса на всех страницах
  const onlineEls = document.querySelectorAll(".status-bar span");
  setInterval(() => {
    onlineEls.forEach(el => {
      if (el.textContent.includes("Онлайн")) {
        const n = Math.random() > 0.82 ? 1 : 0;
        el.innerHTML = `Онлайн: <b>${n}</b>`;
        el.style.color = n ? "#8a6d3b" : "";
      }
    });
  }, 12000);
})();
