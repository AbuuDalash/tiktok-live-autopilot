"use strict";

const STORAGE_KEY = "saudi-live-autopilot-web-v1";
const RIYADH_OFFSET_MS = 3 * 60 * 60 * 1000;
const MISSED_SCHEDULE_GRACE_MS = 10 * 60 * 1000;

const slides = [
  {
    category: "تحدي الثقافة السعودية",
    question: "ما هي أكبر منطقة إدارية في المملكة العربية السعودية من حيث المساحة؟",
    options: ["1) المنطقة الشرقية", "2) منطقة الرياض", "3) منطقة مكة المكرمة"],
    cta: "اكتب رقم الإجابة بالتعليقات وكبّس الشاشة!"
  },
  {
    category: "تصويت الجمهور المباشر",
    question: "وش أفضل وقت بالنسبة لك لمتابعة البثوث المباشرة؟",
    options: ["1) بعد العشاء 9 مساءً", "2) منتصف الليل 12 ص", "3) الفجر"],
    cta: "شاركنا رأيك بالتعليقات ولا تنسى المتابعة!"
  },
  {
    category: "تحدي الذكاء السريع",
    question: "ما هو الشيء الذي يمشي بلا أرجل ويدخل الأذن بلا استئذان؟",
    options: ["1) الصوت", "2) الضوء", "3) الهواء"],
    cta: "أول إجابة صحيحة نثبت اسمه — ادعم البث باللايك والهدايا!"
  },
  {
    category: "سوالف وتحدي الرياض",
    question: "أي تطبيق مجاني تستخدمه يومياً وما تستغني عنه؟",
    options: ["1) تطبيقات المونتاج", "2) تطبيقات الذكاء الاصطناعي", "3) تطبيقات الإنتاجية"],
    cta: "اكتب اسم تطبيقك المفضل بالتعليقات عشان نشرحه!"
  },
  {
    category: "تحدي المعرفة الخليجية",
    question: "كم عدد مناطق المملكة العربية السعودية الإدارية؟",
    options: ["1) 10 مناطق", "2) 13 منطقة", "3) 16 منطقة"],
    cta: "جاوب بسرعة بالتعليقات وخلي اسمك يطلع في البث!"
  }
];

const tutorialSlides = [
  {
    category: "شرح تطبيق مجاني — CapCut",
    question: "كيف تبدأ مونتاج سريع واحترافي في CapCut؟",
    options: ["1) افتح مشروعًا جديدًا وأضف المقاطع", "2) استخدم القص والانتقالات والنصوص", "3) صدّر بالجودة المناسبة لتيك توك"],
    cta: "اكتب اسم تطبيق تريد شرحه في البث القادم!"
  },
  {
    category: "شرح تطبيق مجاني — Canva",
    question: "كيف تصمم غلاف بث أو منشور جذاب في Canva؟",
    options: ["1) اختر قالبًا مناسبًا", "2) غيّر النص والألوان والصور", "3) حمّل التصميم بصيغة PNG أو MP4"],
    cta: "شاركنا نوع التصاميم التي تريد شرحها!"
  },
  {
    category: "شرح أدوات ذكاء اصطناعي",
    question: "كيف تستخدم أدوات الذكاء الاصطناعي لكتابة أفكار محتوى يومي؟",
    options: ["1) اكتب وصفًا واضحًا لجمهورك", "2) اطلب 10 أفكار قصيرة باللهجة السعودية", "3) اختر فكرة وجرّبها مباشرة"],
    cta: "اسأل بالتعليقات عن أي أداة ذكاء اصطناعي تريد تجربتها!"
  },
  {
    category: "شرح تطبيقات الإنتاجية",
    question: "ما أسهل طريقة لتنظيم مهامك اليومية من الجوال؟",
    options: ["1) سجل المهام فورًا", "2) رتبها بثلاث أولويات فقط", "3) راجع إنجازك آخر اليوم"],
    cta: "قل لنا هل تريد شرح Notion أم Microsoft To Do أم Google Keep!"
  }
];

const offlineSaudiTitles = [
  "سوالف وتحدي أسئلة الرياض الليلة — حياكم",
  "أقوى تطبيقات مجانية لجوالك اليوم مع شرح مباشر",
  "تحدي الثقافة السعودية السريع — شاركنا بالتعليقات",
  "تجربة أدوات ذكاء اصطناعي مجانية على الهواء مباشرة",
  "سهرة خليجية: أسئلة وتصويت مباشر والهدف مفتوح",
  "شرح تطبيقات مفيدة توفر وقتك كل يوم — لايف",
  "تحدي الألغاز السعودي — مين يجاوب أسرع؟",
  "أفضل برامج مجانية تستاهل التحميل اليوم",
  "بث تفاعلي مباشر: تصويت الجمهور وتحدي النقاط",
  "جولة مباشرة في تطبيقات جديدة ومفيدة للجميع"
];

const defaultState = {
  settings: {
    llmApiKey: "",
    llmBaseUrl: "https://api.openai.com/v1",
    llmModel: "gpt-4o-mini",
    contentMode: "AUTO",
    ttsSpeechRate: 1,
    streamDurationMinutes: 180,
    endVarianceMinutes: 20,
    scheduleStartHour: 21,
    scheduleEndHour: 2,
    telegramBotToken: "",
    telegramChatId: "",
    dailyAutoScheduleEnabled: false,
    muted: false
  },
  runtime: {
    running: false,
    title: "",
    mode: "",
    openingLine: "",
    startedAt: 0,
    endAt: 0,
    nextScheduledAt: 0,
    slideIndex: 0,
    countdown: 30,
    goalProgress: 35
  },
  titleHistory: [],
  logs: []
};

const state = loadState();
let deferredInstallPrompt = null;
let wakeLock = null;

const el = (id) => document.getElementById(id);

function loadState() {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || "null");
    if (!saved) return structuredClone(defaultState);
    return {
      settings: { ...defaultState.settings, ...(saved.settings || {}) },
      runtime: { ...defaultState.runtime, ...(saved.runtime || {}) },
      titleHistory: Array.isArray(saved.titleHistory) ? saved.titleHistory : [],
      logs: Array.isArray(saved.logs) ? saved.logs : []
    };
  } catch {
    return structuredClone(defaultState);
  }
}

function saveState() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
}

function addLog(message, level = "INFO") {
  state.logs.unshift({ ts: Date.now(), level, message });
  state.logs = state.logs.slice(0, 120);
  saveState();
  renderLogs();
}

function formatClock(ms) {
  return new Intl.DateTimeFormat("ar-SA", {
    hour: "2-digit",
    minute: "2-digit",
    timeZone: "Asia/Riyadh"
  }).format(new Date(ms));
}

function formatDateTime(ms) {
  return new Intl.DateTimeFormat("ar-SA", {
    weekday: "short",
    hour: "2-digit",
    minute: "2-digit",
    timeZone: "Asia/Riyadh"
  }).format(new Date(ms));
}

function formatDuration(ms) {
  const totalMinutes = Math.max(0, Math.floor(ms / 60000));
  const hours = Math.floor(totalMinutes / 60).toString().padStart(2, "0");
  const minutes = (totalMinutes % 60).toString().padStart(2, "0");
  return `${hours}:${minutes}`;
}

function clampInt(value, fallback, min, max) {
  const parsed = Number.parseInt(value, 10);
  if (Number.isNaN(parsed)) return fallback;
  return Math.min(max, Math.max(min, parsed));
}

function switchPage(pageId) {
  document.querySelectorAll(".page").forEach((page) => page.classList.toggle("active", page.id === pageId));
  document.querySelectorAll(".bottom-nav button").forEach((button) => {
    button.classList.toggle("active", button.dataset.page === pageId);
  });
  if (pageId === "stagePage") requestWakeLock();
}

function renderDashboard() {
  const runtime = state.runtime;
  const settings = state.settings;
  el("liveStatus").textContent = runtime.running ? "مباشر الآن" : "متوقف";
  el("statusRing").classList.toggle("running", runtime.running);
  el("activeTitle").textContent = runtime.title || "اضغط «ابدأ الآن» لاختيار عنوان سعودي جديد وتشغيل المسرح.";
  el("runtimeMeta").textContent = runtime.running
    ? `بدأ ${formatClock(runtime.startedAt)} — النمط: ${modeLabel(runtime.mode)} — النهاية المتوقعة ${formatClock(runtime.endAt)}`
    : "لا توجد جلسة نشطة.";
  el("startButton").disabled = runtime.running;
  el("stopButton").disabled = !runtime.running;
  el("autoScheduleToggle").checked = settings.dailyAutoScheduleEnabled;
  el("scheduleSummary").textContent = `نافذة الذروة ${settings.scheduleStartHour}:00–${settings.scheduleEndHour}:00 بتوقيت الرياض مع عشوائية ±25 دقيقة`;
  el("nextSchedule").textContent = settings.dailyAutoScheduleEnabled && runtime.nextScheduledAt
    ? `التشغيل التالي: ${formatDateTime(runtime.nextScheduledAt)}`
    : "";
  el("goalMetric").textContent = `${runtime.goalProgress}%`;
  el("elapsedMetric").textContent = runtime.running ? formatDuration(Date.now() - runtime.startedAt) : "00:00";
  el("voiceMetric").textContent = settings.muted ? "مكتوم" : speakSupported() ? "جاهز" : "غير مدعوم";
}

function getActiveSlides() {
  return state.runtime.mode === "APP_TUTORIALS" ? tutorialSlides : slides;
}

function renderStage() {
  const runtime = state.runtime;
  const activeSlides = getActiveSlides();
  const slide = activeSlides[runtime.slideIndex % activeSlides.length];
  el("stageTitle").textContent = runtime.title || "تحدي البث المباشر السعودي";
  el("countdown").textContent = runtime.countdown;
  el("questionCategory").textContent = slide.category;
  el("questionText").textContent = slide.question;
  el("questionCta").textContent = slide.cta;
  el("questionOptions").innerHTML = slide.options.map((option) => `<div class="option">${escapeHtml(option)}</div>`).join("");
  el("goalProgressText").textContent = `${runtime.goalProgress}%`;
  el("goalProgressBar").style.width = `${runtime.goalProgress}%`;
  el("muteButton").textContent = state.settings.muted ? "تشغيل الصوت" : "كتم الصوت";
}

function renderSettings() {
  const settings = state.settings;
  el("apiKeyInput").value = settings.llmApiKey;
  el("baseUrlInput").value = settings.llmBaseUrl;
  el("modelInput").value = settings.llmModel;
  el("contentModeInput").value = settings.contentMode;
  el("ttsRateInput").value = settings.ttsSpeechRate;
  el("ttsRateValue").textContent = `${Number(settings.ttsSpeechRate).toFixed(2)}x`;
  el("durationInput").value = settings.streamDurationMinutes;
  el("varianceInput").value = settings.endVarianceMinutes;
  el("startHourInput").value = settings.scheduleStartHour;
  el("endHourInput").value = settings.scheduleEndHour;
  el("telegramTokenInput").value = settings.telegramBotToken;
  el("telegramChatInput").value = settings.telegramChatId;
}

function renderLogs() {
  const logsList = el("logsList");
  if (!state.logs.length) {
    logsList.innerHTML = `<p class="muted">لا توجد سجلات بعد.</p>`;
    return;
  }
  logsList.innerHTML = state.logs.map((item) => `
    <div class="log-item">
      <time>${formatDateTime(item.ts)} — ${escapeHtml(item.level)}</time>
      <div>${escapeHtml(item.message)}</div>
    </div>
  `).join("");
}

function renderAll() {
  renderDashboard();
  renderStage();
  renderLogs();
}

function modeLabel(mode) {
  return {
    AUTO: "تلقائي",
    LIVE_STAGE: "مسرح البث",
    APP_TUTORIALS: "شرح التطبيقات"
  }[mode] || "تلقائي";
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#039;");
}

function pickOfflineTitle() {
  const recent = state.titleHistory.slice(0, 15);
  const fresh = offlineSaudiTitles.filter((title) => !recent.includes(title));
  const pool = fresh.length ? fresh : offlineSaudiTitles.filter((title) => title !== recent[0]);
  return pool[Math.floor(Math.random() * pool.length)] || offlineSaudiTitles[0];
}

async function createPlan() {
  const recentTitles = state.titleHistory.slice(0, 15);
  let parsed = null;

  if (state.settings.llmApiKey.trim()) {
    try {
      parsed = await requestAiPlan(recentTitles);
      addLog("تم استلام خطة محتوى من نموذج الذكاء الاصطناعي.");
    } catch (error) {
      addLog(`تعذر الاتصال بنموذج الذكاء الاصطناعي، تم استخدام الخطة المحلية: ${error.message}`, "WARN");
    }
  }

  const requestedMode = state.settings.contentMode;
  const mode = requestedMode === "AUTO"
    ? (parsed?.mode === "APP_TUTORIALS" ? "APP_TUTORIALS" : "LIVE_STAGE")
    : requestedMode;
  const aiTitle = typeof parsed?.title === "string" ? parsed.title.trim().slice(0, 40) : "";
  const title = aiTitle && !recentTitles.includes(aiTitle) ? aiTitle : pickOfflineTitle();

  state.titleHistory.unshift(title);
  state.titleHistory = state.titleHistory.slice(0, 40);

  return {
    title,
    mode,
    openingLine: typeof parsed?.opening_line === "string" && parsed.opening_line.trim()
      ? parsed.opening_line.trim()
      : "يا هلا والله بحبايبنا في البث، لا تنسون اللايك والمتابعة وخلونا نبدأ!"
  };
}

async function requestAiPlan(recentTitles) {
  const baseUrl = state.settings.llmBaseUrl.trim().replace(/\/+$/, "") || "https://api.openai.com/v1";
  const response = await fetch(`${baseUrl}/chat/completions`, {
    method: "POST",
    headers: {
      "Authorization": `Bearer ${state.settings.llmApiKey.trim()}`,
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      model: state.settings.llmModel.trim() || "gpt-4o-mini",
      messages: [
        {
          role: "system",
          content: "You are a Saudi Arabic TikTok Live content strategist. Respond ONLY with valid JSON: {\"title\":\"...\",\"mode\":\"APP_TUTORIALS or LIVE_STAGE\",\"opening_line\":\"short Saudi Arabic greeting\"}. Title must be natural Saudi Arabic, engaging, <= 32 characters, and not repeated."
        },
        {
          role: "user",
          content: `Requested mode: ${state.settings.contentMode}. Recent titles to avoid: ${recentTitles.join(" | ")}`
        }
      ],
      temperature: 0.8
    })
  });

  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  const data = await response.json();
  const text = data?.choices?.[0]?.message?.content || "";
  return JSON.parse(extractJson(text));
}

function extractJson(text) {
  const start = text.indexOf("{");
  const end = text.lastIndexOf("}");
  return start >= 0 && end > start ? text.slice(start, end + 1) : text;
}

async function startLive(source = "manual") {
  if (state.runtime.running) return;
  el("startButton").disabled = true;
  addLog(source === "schedule" ? "بدأ التشغيل المجدول تلقائيًا." : "طلب المستخدم بدء البث.");

  try {
    const plan = await createPlan();
    const variance = Math.floor(Math.random() * (state.settings.endVarianceMinutes + 1));
    const durationMinutes = state.settings.streamDurationMinutes + variance;
    state.runtime.running = true;
    state.runtime.title = plan.title;
    state.runtime.mode = plan.mode;
    state.runtime.openingLine = plan.openingLine;
    state.runtime.startedAt = Date.now();
    state.runtime.endAt = Date.now() + durationMinutes * 60000;
    state.runtime.slideIndex = 0;
    state.runtime.countdown = 30;
    state.runtime.goalProgress = 35;
    saveState();
    addLog(`تم بدء البث بعنوان: ${plan.title}`);
    speak(`${plan.openingLine} عنوان بثنا اليوم: ${plan.title}`);
    notify("بدأ البث المباشر", plan.title);
    sendTelegram(`بدأ البث المباشر: ${plan.title}`);
    switchPage("stagePage");
  } finally {
    renderAll();
  }
}

function stopLive(reason = "أوقف المستخدم البث.") {
  if (!state.runtime.running) return;
  state.runtime.running = false;
  if (state.settings.dailyAutoScheduleEnabled) {
    state.runtime.nextScheduledAt = computeNextSchedule();
  }
  saveState();
  speechStop();
  addLog(reason);
  notify("توقف البث", state.runtime.title || "انتهت الجلسة");
  sendTelegram(`توقف البث: ${state.runtime.title || "انتهت الجلسة"}`);
  renderAll();
}

function computeNextSchedule(skipCurrentDay = false) {
  const now = Date.now();
  const randomOffsetMinutes = Math.floor(Math.random() * 51) - 25;
  const riyadhNow = new Date(now + RIYADH_OFFSET_MS);
  let candidate = Date.UTC(
    riyadhNow.getUTCFullYear(),
    riyadhNow.getUTCMonth(),
    riyadhNow.getUTCDate(),
    state.settings.scheduleStartHour,
    randomOffsetMinutes,
    0
  ) - RIYADH_OFFSET_MS;
  if (skipCurrentDay) candidate += 24 * 60 * 60 * 1000;
  while (candidate <= now) candidate += 24 * 60 * 60 * 1000;
  return candidate;
}

function tick() {
  const runtime = state.runtime;
  const now = Date.now();

  if (state.settings.dailyAutoScheduleEnabled && !runtime.running && runtime.nextScheduledAt && now >= runtime.nextScheduledAt) {
    if (now - runtime.nextScheduledAt <= MISSED_SCHEDULE_GRACE_MS) {
      runtime.nextScheduledAt = computeNextSchedule();
      saveState();
      startLive("schedule");
    } else {
      runtime.nextScheduledAt = computeNextSchedule(true);
      saveState();
      addLog("تم تخطي موعد مجدول فات أثناء إغلاق الصفحة، وحُدد موعد اليوم التالي.");
    }
  }

  if (runtime.running) {
    if (runtime.endAt && now >= runtime.endAt) {
      stopLive("انتهت مدة البث المخططة تلقائيًا.");
      return;
    }
    runtime.countdown -= 1;
    if (runtime.countdown <= 0) nextSlide(false);
    if (runtime.countdown % 10 === 0) saveState();
  }

  renderDashboard();
  renderStage();
}

function nextSlide(announce = true) {
  const runtime = state.runtime;
  runtime.slideIndex = (runtime.slideIndex + 1) % getActiveSlides().length;
  runtime.countdown = 30;
  runtime.goalProgress = Math.max(20, (runtime.goalProgress + 7) % 95);
  saveState();
  renderStage();
  if (announce) speakCurrentSlide();
}

function speakSupported() {
  return "speechSynthesis" in window && "SpeechSynthesisUtterance" in window;
}

function speak(text) {
  if (state.settings.muted || !speakSupported()) return;
  window.speechSynthesis.cancel();
  const utterance = new SpeechSynthesisUtterance(text);
  utterance.lang = "ar-SA";
  utterance.rate = Number(state.settings.ttsSpeechRate) || 1;
  const voices = window.speechSynthesis.getVoices();
  const arabicVoice = voices.find((voice) => voice.lang.toLowerCase().startsWith("ar"));
  if (arabicVoice) utterance.voice = arabicVoice;
  window.speechSynthesis.speak(utterance);
}

function speakCurrentSlide() {
  const activeSlides = getActiveSlides();
  const slide = activeSlides[state.runtime.slideIndex % activeSlides.length];
  speak(`${slide.category}. ${slide.question}. الخيارات: ${slide.options.join("، ")}. ${slide.cta}`);
}

function speechStop() {
  if (speakSupported()) window.speechSynthesis.cancel();
}

async function notify(title, body) {
  if (!("Notification" in window) || Notification.permission !== "granted") return;
  try {
    if (navigator.serviceWorker?.ready) {
      const registration = await navigator.serviceWorker.ready;
      registration.showNotification(title, { body, dir: "rtl", lang: "ar" });
    } else {
      new Notification(title, { body, dir: "rtl", lang: "ar" });
    }
  } catch {
    new Notification(title, { body, dir: "rtl", lang: "ar" });
  }
}

async function sendTelegram(message) {
  const token = state.settings.telegramBotToken.trim();
  const chatId = state.settings.telegramChatId.trim();
  if (!token || !chatId) return;
  try {
    const response = await fetch(`https://api.telegram.org/bot${token}/sendMessage`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ chat_id: chatId, text: message })
    });
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    addLog("تم إرسال تنبيه تيليجرام.");
  } catch (error) {
    addLog(`فشل إرسال تنبيه تيليجرام: ${error.message}`, "WARN");
  }
}

async function requestWakeLock() {
  if (!("wakeLock" in navigator)) return;
  try {
    wakeLock = await navigator.wakeLock.request("screen");
    wakeLock.addEventListener("release", () => { wakeLock = null; });
  } catch {
    wakeLock = null;
  }
}

async function toggleNotifications() {
  if (!("Notification" in window)) {
    addLog("المتصفح لا يدعم الإشعارات.", "WARN");
    return;
  }
  const permission = await Notification.requestPermission();
  addLog(permission === "granted" ? "تم تفعيل إشعارات المتصفح." : "لم يتم تفعيل إشعارات المتصفح.", permission === "granted" ? "INFO" : "WARN");
}

function saveSettings(event) {
  event.preventDefault();
  state.settings.llmApiKey = el("apiKeyInput").value.trim();
  state.settings.llmBaseUrl = el("baseUrlInput").value.trim() || "https://api.openai.com/v1";
  state.settings.llmModel = el("modelInput").value.trim() || "gpt-4o-mini";
  state.settings.contentMode = el("contentModeInput").value;
  state.settings.ttsSpeechRate = Number(el("ttsRateInput").value) || 1;
  state.settings.streamDurationMinutes = clampInt(el("durationInput").value, 180, 15, 480);
  state.settings.endVarianceMinutes = clampInt(el("varianceInput").value, 20, 0, 60);
  state.settings.scheduleStartHour = clampInt(el("startHourInput").value, 21, 0, 23);
  state.settings.scheduleEndHour = clampInt(el("endHourInput").value, 2, 0, 23);
  state.settings.telegramBotToken = el("telegramTokenInput").value.trim();
  state.settings.telegramChatId = el("telegramChatInput").value.trim();
  saveState();
  el("settingsSaved").classList.remove("hidden");
  setTimeout(() => el("settingsSaved").classList.add("hidden"), 2200);
  addLog("تم حفظ إعدادات الويب.");
  renderDashboard();
}

function setupEvents() {
  document.querySelectorAll(".bottom-nav button").forEach((button) => {
    button.addEventListener("click", () => switchPage(button.dataset.page));
  });

  el("startButton").addEventListener("click", () => startLive("manual"));
  el("stopButton").addEventListener("click", () => stopLive());
  el("stageButton").addEventListener("click", () => switchPage("stagePage"));
  el("newTitleButton").addEventListener("click", async () => {
    const plan = await createPlan();
    state.runtime.title = plan.title;
    state.runtime.mode = plan.mode;
    saveState();
    addLog(`تم توليد عنوان جديد: ${plan.title}`);
    renderDashboard();
    renderStage();
  });
  el("autoScheduleToggle").addEventListener("change", (event) => {
    state.settings.dailyAutoScheduleEnabled = event.target.checked;
    state.runtime.nextScheduledAt = event.target.checked ? computeNextSchedule() : 0;
    saveState();
    addLog(event.target.checked ? "تم تفعيل الجدولة اليومية." : "تم إيقاف الجدولة اليومية.");
    renderDashboard();
  });
  el("notificationButton").addEventListener("click", toggleNotifications);
  el("speakButton").addEventListener("click", speakCurrentSlide);
  el("nextQuestionButton").addEventListener("click", () => nextSlide(true));
  el("muteButton").addEventListener("click", () => {
    state.settings.muted = !state.settings.muted;
    if (state.settings.muted) speechStop();
    saveState();
    renderDashboard();
    renderStage();
  });
  el("fullscreenButton").addEventListener("click", async () => {
    try {
      if (!document.fullscreenElement) await el("stageSurface").requestFullscreen();
      else await document.exitFullscreen();
    } catch (error) {
      addLog(`تعذر تبديل ملء الشاشة: ${error.message}`, "WARN");
    }
  });
  el("settingsForm").addEventListener("submit", saveSettings);
  el("ttsRateInput").addEventListener("input", () => {
    el("ttsRateValue").textContent = `${Number(el("ttsRateInput").value).toFixed(2)}x`;
  });
  el("clearLogsButton").addEventListener("click", () => {
    state.logs = [];
    saveState();
    renderLogs();
  });

  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    deferredInstallPrompt = event;
    el("installButton").classList.remove("hidden");
  });
  el("installButton").addEventListener("click", async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    el("installButton").classList.add("hidden");
  });

  document.addEventListener("visibilitychange", () => {
    if (!document.hidden && document.querySelector("#stagePage.active")) requestWakeLock();
  });
}

async function registerServiceWorker() {
  if (!("serviceWorker" in navigator)) return;
  try {
    await navigator.serviceWorker.register("sw.js");
  } catch {
    // Static hosting or file previews may not allow service workers.
  }
}

function recoverInterruptedSession() {
  if (!state.runtime.running) return;
  if (state.runtime.endAt && Date.now() >= state.runtime.endAt) {
    state.runtime.running = false;
    addLog("انتهت الجلسة أثناء إغلاق الصفحة، تم إيقافها تلقائيًا.");
    saveState();
    return;
  }
  addLog("تمت استعادة جلسة بث كانت تعمل قبل إعادة فتح الصفحة.");
}

setupEvents();
renderSettings();
renderAll();
recoverInterruptedSession();
registerServiceWorker();
setInterval(tick, 1000);
addLog("تم فتح نسخة الويب.");
