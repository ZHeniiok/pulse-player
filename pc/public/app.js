const I18N = {
  en: {
    music: "Music", favorites: "Favorites", downloads: "Downloads", sync: "Sync",
    myMusic: "My Music", favTracks: "Favorite Tracks", searchPlaceholder: "Search track or artist...",
    findOrDownload: "Find or download track",
    sourcesHint: "Enter track name (shows 5 results with duration) or paste Spotify • SoundCloud • YouTube Music link",
    queryPlaceholder: "Track name or link...", searchBtn: "Search",
    searchResults: "Search Results", clear: "Clear", queue: "Download Queue",
    syncTitle: "Phone Sync", syncHeading: "Connect Pulse Player on your phone",
    serverAddr: "PC Server Address", yourAccount: "Your Account", tracksCount: "Tracks in Library",
    copy: "Copy", serverActive: "Server active", nowPlaying: "NOW PLAYING",
    selectTrack: "Select a track", emptyQueue: "Download queue is empty",
    emptyFav: "No favorite tracks yet", emptyLib: "Library is empty — download a track or sync with your phone!",
    login: "Sign In", create: "Register", password: "Password", download: "Download"
  },
  ru: {
    music: "Музыка", favorites: "Избранное", downloads: "Загрузки", sync: "Синхронизация",
    myMusic: "Моя музыка", favTracks: "Избранные треки", searchPlaceholder: "Поиск трека или исполнителя...",
    findOrDownload: "Найти или скачать трек",
    sourcesHint: "Введи название трека (покажет 5 вариантов с длительностью) или вставь ссылку Spotify • SoundCloud • YouTube Music",
    queryPlaceholder: "Название трека или ссылка...", searchBtn: "Найти",
    searchResults: "Результаты поиска", clear: "Очистить", queue: "Очередь загрузок",
    syncTitle: "Синхронизация с телефоном", syncHeading: "Подключи Pulse Player на телефоне",
    serverAddr: "Адрес сервера ПК", yourAccount: "Твой аккаунт", tracksCount: "Треков в библиотеке",
    copy: "Копировать", serverActive: "Сервер активен", nowPlaying: "СЕЙЧАС ИГРАЕТ",
    selectTrack: "Выбери трек", emptyQueue: "Очередь загрузок пуста",
    emptyFav: "Пока нет избранных треков", emptyLib: "Библиотека пуста — скачай трек или синхронизируйся с телефоном!",
    login: "Войти", create: "Создать", password: "Пароль", download: "Скачать"
  },
  es: {
    music: "Música", favorites: "Favoritos", downloads: "Descargas", sync: "Sincronización",
    myMusic: "Mi Música", favTracks: "Canciones favoritas", searchPlaceholder: "Buscar canción o artista...",
    findOrDownload: "Buscar o descargar",
    sourcesHint: "Escribe el nombre (5 resultados con duración) o pega un enlace de Spotify • SoundCloud • YouTube Music",
    queryPlaceholder: "Nombre de canción o enlace...", searchBtn: "Buscar",
    searchResults: "Resultados", clear: "Limpiar", queue: "Cola de descargas",
    syncTitle: "Sincronizar con teléfono", syncHeading: "Conecta Pulse Player en tu teléfono",
    serverAddr: "Dirección del PC", yourAccount: "Tu cuenta", tracksCount: "Pistas en biblioteca",
    copy: "Copiar", serverActive: "Servidor activo", nowPlaying: "REPRODUCIENDO",
    selectTrack: "Elige una canción", emptyQueue: "Cola de descargas vacía",
    emptyFav: "Sin favoritos aún", emptyLib: "Biblioteca vacía — descarga un tema o sincroniza tu teléfono!",
    login: "Entrar", create: "Crear", password: "Clave", download: "Descargar"
  },
  de: {
    music: "Musik", favorites: "Favoriten", downloads: "Downloads", sync: "Sync",
    myMusic: "Meine Musik", favTracks: "Lieblingstitel", searchPlaceholder: "Titel oder Künstler suchen...",
    findOrDownload: "Titel suchen oder laden",
    sourcesHint: "Titelname eingeben (5 Treffer mit Dauer) oder Spotify • SoundCloud • YouTube Music Link einfügen",
    queryPlaceholder: "Titelname oder Link...", searchBtn: "Suchen",
    searchResults: "Suchergebnisse", clear: "Leeren", queue: "Download-Warteschlange",
    syncTitle: "Handy-Synchronisierung", syncHeading: "Pulse Player auf dem Handy verbinden",
    serverAddr: "PC-Serveradresse", yourAccount: "Dein Konto", tracksCount: "Titel in Bibliothek",
    copy: "Kopieren", serverActive: "Server aktiv", nowPlaying: "AKTUELLER TITEL",
    selectTrack: "Titel auswählen", emptyQueue: "Warteschlange ist leer",
    emptyFav: "Noch keine Favoriten", emptyLib: "Bibliothek ist leer — lade einen Titel oder synchronisiere!",
    login: "Anmelden", create: "Neu", password: "Passwort", download: "Laden"
  },
  fr: {
    music: "Musique", favorites: "Favoris", downloads: "Téléchargements", sync: "Synchro",
    myMusic: "Ma Musique", favTracks: "Titres favoris", searchPlaceholder: "Rechercher un titre ou artiste...",
    findOrDownload: "Chercher ou télécharger",
    sourcesHint: "Entrez un titre (5 résultats avec durée) ou collez un lien Spotify • SoundCloud • YouTube Music",
    queryPlaceholder: "Nom du titre ou lien...", searchBtn: "Chercher",
    searchResults: "Résultats", clear: "Effacer", queue: "File de téléchargement",
    syncTitle: "Synchro téléphone", syncHeading: "Connectez Pulse Player sur votre téléphone",
    serverAddr: "Adresse du PC", yourAccount: "Votre compte", tracksCount: "Titres en bibliothèque",
    copy: "Copier", serverActive: "Serveur actif", nowPlaying: "EN LECTURE",
    selectTrack: "Choisir un titre", emptyQueue: "File de téléchargement vide",
    emptyFav: "Aucun favori pour l'instant", emptyLib: "Bibliothèque vide — téléchargez un titre ou synchronisez !",
    login: "Connexion", create: "Créer", password: "Mot de passe", download: "Télécharger"
  }
};

const state = {
  lang: localStorage.getItem("pulse_lang") || "en",
  token: localStorage.getItem("pulse_token") || "",
  username: localStorage.getItem("pulse_username") || "",
  authMode: "login",
  view: "music",
  tracks: [],
  downloads: [],
  search: "",
  currentTrackId: null,
  shuffle: false,
  repeat: "off", // off | all | one
  syncInfo: null,
};

const ICONS = {
  play: `<svg viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>`,
  pause: `<svg viewBox="0 0 24 24" fill="currentColor"><path d="M6 19h4V5H6v14zm8-14v14h4V5h-4z"/></svg>`,
  heartOutline: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z"/></svg>`,
  heartFilled: `<svg viewBox="0 0 24 24" fill="currentColor"><path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z"/></svg>`,
  trash: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="3 6 5 6 21 6"/><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/><path d="M10 11v6"/><path d="M14 11v6"/><path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"/></svg>`,
  repeat: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="17 1 21 5 17 9"/><path d="M3 11V9a4 4 0 0 1 4-4h14"/><polyline points="7 23 3 19 7 15"/><path d="M21 13v2a4 4 0 0 1-4 4H3"/></svg>`,
  repeatOne: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="17 1 21 5 17 9"/><path d="M3 11V9a4 4 0 0 1 4-4h14"/><polyline points="7 23 3 19 7 15"/><path d="M21 13v2a4 4 0 0 1-4 4H3"/><text x="12" y="15" text-anchor="middle" font-size="8" font-weight="bold" fill="currentColor" stroke="none">1</text></svg>`,
  musicNote: `<svg class="art-placeholder" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>`,
  download: `<svg class="art-placeholder" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>`,
};

// Initialize static icon buttons
document.getElementById("btn-play").innerHTML = ICONS.play;
document.getElementById("np-play").innerHTML = ICONS.play;
document.getElementById("bar-fav").innerHTML = ICONS.heartOutline;
document.getElementById("np-fav").innerHTML = ICONS.heartOutline;
document.getElementById("btn-repeat").innerHTML = ICONS.repeat;
document.getElementById("np-repeat").innerHTML = ICONS.repeat;
document.getElementById("np-art").innerHTML = ICONS.musicNote;

function t(key) {
  return (I18N[state.lang] || I18N.en)[key] || I18N.en[key] || key;
}

function applyLanguage() {
  const sel = document.getElementById("lang-select");
  if (sel) sel.value = state.lang;
  const navMap = { music: t("music"), favorites: t("favorites"), downloads: t("downloads"), sync: t("sync") };
  document.querySelectorAll(".nav-item").forEach((btn) => {
    const v = btn.dataset.view;
    const spans = btn.querySelectorAll("span");
    if (spans[1] && navMap[v]) spans[1].textContent = navMap[v];
  });
  document.getElementById("music-heading").textContent = state.view === "favorites" ? t("favTracks") : t("myMusic");
  document.getElementById("search-input").placeholder = t("searchPlaceholder");
  document.querySelector("#view-downloads .view-header h2").textContent = t("downloads");
  document.querySelector(".download-box h3").textContent = t("findOrDownload");
  document.querySelector(".download-box .muted").textContent = t("sourcesHint");
  document.getElementById("download-url").placeholder = t("queryPlaceholder");
  document.getElementById("btn-download").textContent = t("searchBtn");
  document.getElementById("btn-clear-search").textContent = t("clear");
  document.querySelector("#view-sync .view-header h2").textContent = t("syncTitle");
  document.querySelector(".sync-card h3").textContent = t("syncHeading");
  document.getElementById("btn-copy-url").textContent = t("copy");
  document.querySelector(".np-label span").textContent = t("nowPlaying");
  document.getElementById("tab-login").textContent = t("login");
  document.getElementById("tab-register").textContent = t("create");
  document.getElementById("tab-reset").textContent = t("password");
  if (!getCurrentTrack()) {
    document.getElementById("bar-title").textContent = t("selectTrack");
  }
  renderTracks();
  renderDownloads();
}

document.getElementById("lang-select").onchange = (e) => {
  state.lang = e.target.value;
  localStorage.setItem("pulse_lang", state.lang);
  applyLanguage();
};

const audio = document.getElementById("audio-el");
audio.volume = 0.85;

// Titlebar controls (native Electron frameless window)
if (!window.pulseWindow) {
  document.querySelector(".titlebar-controls")?.classList.add("hidden");
} else {
  document.getElementById("btn-min").onclick = () => window.pulseWindow.minimize();
  document.getElementById("btn-close").onclick = () => window.pulseWindow.close();
}

function showToast(msg) {
  const el = document.getElementById("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add("hidden"), 2800);
}

async function api(url, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (state.token) headers["Authorization"] = `Bearer ${state.token}`;
  if (opts.body && !(opts.body instanceof FormData)) {
    headers["Content-Type"] = "application/json";
  }
  const resp = await fetch(url, { ...opts, headers });
  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) throw new Error(data.error || `HTTP ${resp.status}`);
  return data;
}

function fmtTime(sec) {
  if (!Number.isFinite(sec) || sec <= 0) return "0:00";
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, "0")}`;
}

function sourceColor(src) {
  if (src === "SPOTIFY") return "#1db954";
  if (src === "SOUNDCLOUD") return "#ff5500";
  if (src === "YOUTUBE_MUSIC") return "#ff2e4c";
  return "#38bdf8";
}

function artUrl(track) {
  if (!track || !track.hasArtwork) return null;
  return `/api/tracks/${track.id}/artwork?token=${encodeURIComponent(state.token)}`;
}

// Prevent F11 fullscreen
window.addEventListener("keydown", (e) => {
  if (e.key === "F11") e.preventDefault();
});

// ---- Auth ----
function setAuthMode(mode) {
  state.authMode = mode;
  document.getElementById("tab-login").classList.toggle("active", mode === "login");
  document.getElementById("tab-register").classList.toggle("active", mode === "register");
  document.getElementById("tab-reset").classList.toggle("active", mode === "reset");
  const passInput = document.getElementById("auth-password");
  const submitBtn = document.getElementById("auth-submit");
  if (mode === "login") {
    passInput.placeholder = "Пароль";
    submitBtn.textContent = "Увійти";
  } else if (mode === "register") {
    passInput.placeholder = "Придумай пароль (мін. 4 символи)";
    submitBtn.textContent = "Створити акаунт";
  } else {
    passInput.placeholder = "Новий пароль (мін. 4 символи)";
    submitBtn.textContent = "Змінити пароль і увійти";
  }
  document.getElementById("auth-error").classList.add("hidden");
}

async function loadSavedAccounts() {
  try {
    const res = await fetch("/api/auth/accounts").then((r) => r.json());
    const box = document.getElementById("saved-accounts");
    const list = res.accounts || [];
    if (!list.length) {
      box.classList.add("hidden");
      return;
    }
    box.innerHTML = "";
    list.forEach((name) => {
      const chip = document.createElement("button");
      chip.type = "button";
      chip.className = "acc-chip";
      chip.textContent = "@" + name;
      chip.onclick = () => {
        document.getElementById("auth-username").value = name;
        document.getElementById("auth-password").focus();
      };
      box.appendChild(chip);
    });
    box.classList.remove("hidden");
  } catch {}
}

function openAuthOverlay(mode = "login", allowCancel = false) {
  setAuthMode(mode);
  loadSavedAccounts();
  document.getElementById("auth-password").value = "";
  document.getElementById("auth-cancel").classList.toggle("hidden", !allowCancel);
  document.getElementById("auth-overlay").classList.remove("hidden");
}

document.getElementById("tab-login").onclick = () => setAuthMode("login");
document.getElementById("tab-register").onclick = () => setAuthMode("register");
document.getElementById("tab-reset").onclick = () => setAuthMode("reset");
document.getElementById("auth-cancel").onclick = () => {
  document.getElementById("auth-overlay").classList.add("hidden");
};
document.getElementById("btn-switch-acc").onclick = () => {
  document.getElementById("auth-username").value = state.username || "";
  openAuthOverlay("login", Boolean(state.token));
};

document.getElementById("auth-form").onsubmit = async (e) => {
  e.preventDefault();
  const username = document.getElementById("auth-username").value.trim();
  const password = document.getElementById("auth-password").value;
  const errEl = document.getElementById("auth-error");
  errEl.classList.add("hidden");
  try {
    let res;
    if (state.authMode === "reset") {
      res = await api("/api/auth/change-password", {
        method: "POST",
        body: JSON.stringify({ username, newPassword: password, rememberPc: true }),
      });
    } else {
      const endpoint = state.authMode === "login" ? "/api/auth/login" : "/api/auth/register";
      res = await api(endpoint, {
        method: "POST",
        body: JSON.stringify({ username, password, rememberPc: true }),
      });
    }
    state.token = res.token;
    state.username = res.username;
    localStorage.setItem("pulse_token", res.token);
    localStorage.setItem("pulse_username", res.username);
    document.getElementById("auth-overlay").classList.add("hidden");
    updateAccountUI();
    await refreshAll();
    showToast(
      state.authMode === "reset"
        ? `Пароль для ${res.username} змінено!`
        : `Вітаємо, ${res.username}!`
    );
  } catch (err) {
    errEl.textContent = err.message;
    errEl.classList.remove("hidden");
  }
};

document.getElementById("btn-logout").onclick = async () => {
  state.token = "";
  state.username = "";
  localStorage.removeItem("pulse_token");
  localStorage.removeItem("pulse_username");
  try { await fetch("/api/auth/pc-logout", { method: "POST" }); } catch {}
  audio.pause();
  openAuthOverlay("login", false);
};

function updateAccountUI() {
  document.getElementById("account-name").textContent = state.username || "Гість";
  document.getElementById("account-avatar").textContent = (state.username || "U")[0].toUpperCase();
  document.getElementById("sync-username").textContent = state.username || "—";
}

// ---- Navigation ----
document.querySelectorAll(".nav-item").forEach((btn) => {
  btn.onclick = () => {
    const v = btn.dataset.view;
    state.view = v;
    document.querySelectorAll(".nav-item").forEach((b) => b.classList.toggle("active", b === btn));
    document.getElementById("view-music").classList.toggle("active", v === "music" || v === "favorites");
    document.getElementById("view-downloads").classList.toggle("active", v === "downloads");
    document.getElementById("view-sync").classList.toggle("active", v === "sync");
    document.getElementById("music-heading").textContent = v === "favorites" ? "Улюблені треки" : "Моя музика";
    renderTracks();
  };
});

document.getElementById("search-input").oninput = (e) => {
  state.search = e.target.value.trim().toLowerCase();
  renderTracks();
};

// ---- Tracks Rendering ----
function getFilteredTracks() {
  return state.tracks.filter((t) => {
    if (state.view === "favorites" && !t.isFavorite) return false;
    if (state.search) {
      return (
        t.title.toLowerCase().includes(state.search) ||
        t.artist.toLowerCase().includes(state.search)
      );
    }
    return true;
  });
}

function renderTracks() {
  const listEl = document.getElementById("track-list");
  document.getElementById("nav-count-music").textContent = state.tracks.length;
  document.getElementById("sync-track-count").textContent = state.tracks.length;

  const list = getFilteredTracks();
  if (!list.length) {
    listEl.innerHTML = `<div class="empty-state">
      ${state.view === "favorites" ? "Поки немає улюблених треків" : "Бібліотека порожня — завантаж трек або синхронізуйся з телефоном!"}
    </div>`;
    return;
  }

  listEl.innerHTML = "";
  list.forEach((track) => {
    const row = document.createElement("div");
    row.className = "track-row" + (track.id === state.currentTrackId ? " playing" : "");
    const cover = artUrl(track);
    row.innerHTML = `
      <div class="art-thumb">${cover ? `<img src="${cover}" alt="" />` : ICONS.musicNote}</div>
      <div class="track-info">
        <div class="track-title">${escapeHtml(track.title)}</div>
        <div class="track-sub">
          <span class="source-dot" style="background:${sourceColor(track.source)}"></span>
          <span>${escapeHtml(track.artist)} • ${fmtTime((track.durationMs || 0) / 1000)}</span>
        </div>
      </div>
      <div class="track-actions">
        <button class="icon-btn ${track.isFavorite ? "fav-active" : ""}" data-act="fav" title="Улюблене">${track.isFavorite ? ICONS.heartFilled : ICONS.heartOutline}</button>
        <button class="icon-btn" data-act="del" title="Видалити">${ICONS.trash}</button>
      </div>
    `;
    row.onclick = (e) => {
      const act = e.target.closest("button")?.dataset?.act;
      if (act === "fav") {
        toggleFavorite(track.id);
      } else if (act === "del") {
        deleteTrack(track.id);
      } else {
        playTrack(track);
      }
    };
    listEl.appendChild(row);
  });
}

function escapeHtml(str) {
  return String(str || "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

async function toggleFavorite(id) {
  try {
    const res = await api(`/api/tracks/${id}/favorite`, { method: "PATCH" });
    const t = state.tracks.find((x) => x.id === id);
    if (t) t.isFavorite = res.isFavorite;
    renderTracks();
    updatePlayerUI();
  } catch (err) {
    showToast(err.message);
  }
}

async function deleteTrack(id) {
  try {
    await api(`/api/tracks/${id}`, { method: "DELETE" });
    state.tracks = state.tracks.filter((x) => x.id !== id);
    renderTracks();
    showToast("Трек видалено");
  } catch (err) {
    showToast(err.message);
  }
}

// ---- Playback & Windows Media Session (SMTC) ----
function playTrack(track) {
  state.currentTrackId = track.id;
  audio.src = `/api/tracks/${track.id}/audio?token=${encodeURIComponent(state.token)}`;
  audio.play().catch(() => {});
  renderTracks();
  updatePlayerUI();
  updateMediaSession(track);
}

function updateMediaSession(track) {
  if (!("mediaSession" in navigator) || !track) return;
  const cover = artUrl(track);
  navigator.mediaSession.metadata = new MediaMetadata({
    title: track.title,
    artist: track.artist,
    album: "Pulse Player",
    artwork: cover ? [{ src: cover, sizes: "512x512", type: "image/jpeg" }] : [],
  });
  navigator.mediaSession.setActionHandler("play", () => audio.play());
  navigator.mediaSession.setActionHandler("pause", () => audio.pause());
  navigator.mediaSession.setActionHandler("previoustrack", () => skipPrev());
  navigator.mediaSession.setActionHandler("nexttrack", () => skipNext());
}

function getCurrentTrack() {
  return state.tracks.find((t) => t.id === state.currentTrackId) || null;
}

function updatePlayerUI() {
  const track = getCurrentTrack();
  const playing = !audio.paused && !!track;
  const playIcon = playing ? ICONS.pause : ICONS.play;
  document.getElementById("btn-play").innerHTML = playIcon;
  document.getElementById("np-play").innerHTML = playIcon;
  document.getElementById("np-art-wrap").classList.toggle("paused", !playing);

  if (!track) return;
  const cover = artUrl(track);
  document.getElementById("bar-title").textContent = track.title;
  document.getElementById("bar-artist").textContent = track.artist;
  document.getElementById("bar-art").innerHTML = cover ? `<img src="${cover}" alt="" />` : ICONS.musicNote;
  document.getElementById("bar-fav").innerHTML = track.isFavorite ? ICONS.heartFilled : ICONS.heartOutline;
  document.getElementById("bar-fav").classList.toggle("fav-active", track.isFavorite);

  document.getElementById("np-title").textContent = track.title;
  document.getElementById("np-artist").textContent = track.artist;
  document.getElementById("np-source").textContent = track.source;
  document.getElementById("np-art").innerHTML = cover ? `<img src="${cover}" alt="" />` : ICONS.musicNote;
  document.getElementById("np-backdrop").style.backgroundImage = cover ? `url('${cover}')` : "none";
  document.getElementById("np-fav").innerHTML = track.isFavorite ? ICONS.heartFilled : ICONS.heartOutline;
  document.getElementById("np-fav").classList.toggle("fav-active", track.isFavorite);
}

function togglePlay() {
  if (!getCurrentTrack()) {
    const first = getFilteredTracks()[0] || state.tracks[0];
    if (first) playTrack(first);
    return;
  }
  if (audio.paused) audio.play();
  else audio.pause();
}

function skipNext() {
  const list = getFilteredTracks();
  if (!list.length) return;
  if (state.shuffle) {
    const next = list[Math.floor(Math.random() * list.length)];
    playTrack(next);
    return;
  }
  const idx = list.findIndex((t) => t.id === state.currentTrackId);
  const next = list[(idx + 1) % list.length];
  if (next) playTrack(next);
}

function skipPrev() {
  if (audio.currentTime > 3) {
    audio.currentTime = 0;
    return;
  }
  const list = getFilteredTracks();
  if (!list.length) return;
  const idx = list.findIndex((t) => t.id === state.currentTrackId);
  const prev = list[(idx - 1 + list.length) % list.length];
  if (prev) playTrack(prev);
}

function toggleShuffle() {
  state.shuffle = !state.shuffle;
  document.getElementById("btn-shuffle").classList.toggle("active", state.shuffle);
  document.getElementById("np-shuffle").classList.toggle("active", state.shuffle);
}

function cycleRepeat() {
  state.repeat = state.repeat === "off" ? "all" : state.repeat === "all" ? "one" : "off";
  const icon = state.repeat === "one" ? ICONS.repeatOne : ICONS.repeat;
  const active = state.repeat !== "off";
  ["btn-repeat", "np-repeat"].forEach((id) => {
    const el = document.getElementById(id);
    el.innerHTML = icon;
    el.classList.toggle("active", active);
  });
}

audio.onplay = updatePlayerUI;
audio.onpause = updatePlayerUI;
audio.onended = () => {
  if (state.repeat === "one") {
    audio.currentTime = 0;
    audio.play();
  } else {
    skipNext();
  }
};
audio.ontimeupdate = () => {
  const dur = audio.duration || 0;
  const cur = audio.currentTime || 0;
  const val = dur > 0 ? Math.round((cur / dur) * 1000) : 0;
  document.getElementById("seek-slider").value = val;
  document.getElementById("np-slider").value = val;
  document.getElementById("time-current").textContent = fmtTime(cur);
  document.getElementById("time-total").textContent = fmtTime(dur);
  document.getElementById("np-current").textContent = fmtTime(cur);
  document.getElementById("np-total").textContent = fmtTime(dur);
};

["seek-slider", "np-slider"].forEach((id) => {
  document.getElementById(id).oninput = (e) => {
    if (audio.duration) {
      audio.currentTime = (Number(e.target.value) / 1000) * audio.duration;
    }
  };
});

document.getElementById("volume-slider").oninput = (e) => {
  audio.volume = Number(e.target.value) / 100;
};

document.getElementById("btn-play").onclick = togglePlay;
document.getElementById("np-play").onclick = togglePlay;
document.getElementById("btn-next").onclick = skipNext;
document.getElementById("np-next").onclick = skipNext;
document.getElementById("btn-prev").onclick = skipPrev;
document.getElementById("np-prev").onclick = skipPrev;
document.getElementById("btn-shuffle").onclick = toggleShuffle;
document.getElementById("np-shuffle").onclick = toggleShuffle;
document.getElementById("btn-repeat").onclick = cycleRepeat;
document.getElementById("np-repeat").onclick = cycleRepeat;
document.getElementById("bar-fav").onclick = (e) => {
  e.stopPropagation();
  const t = getCurrentTrack();
  if (t) toggleFavorite(t.id);
};
document.getElementById("np-fav").onclick = () => {
  const t = getCurrentTrack();
  if (t) toggleFavorite(t.id);
};

// Full-screen Now Playing toggle
function openNowPlaying() {
  if (!getCurrentTrack()) return;
  document.getElementById("now-playing").classList.remove("hidden");
}
document.getElementById("player-track-click").onclick = openNowPlaying;
document.getElementById("btn-expand").onclick = openNowPlaying;
document.getElementById("np-close").onclick = () => {
  document.getElementById("now-playing").classList.add("hidden");
};

// ---- Downloads & Multi-Result Search ----
function renderSearchResults(results, loading = false) {
  const wrap = document.getElementById("search-results-wrap");
  const listEl = document.getElementById("search-results-list");
  if (loading) {
    wrap.classList.remove("hidden");
    listEl.innerHTML = `<div class="empty-state" style="padding:24px">Пошук варіантів...</div>`;
    return;
  }
  if (!results || !results.length) {
    wrap.classList.add("hidden");
    listEl.innerHTML = "";
    return;
  }
  wrap.classList.remove("hidden");
  listEl.innerHTML = "";
  results.forEach((item) => {
    const row = document.createElement("div");
    row.className = "track-row";
    row.innerHTML = `
      <div class="art-thumb">${item.artworkUrl ? `<img src="${item.artworkUrl}" alt="" />` : ICONS.musicNote}</div>
      <div class="track-info">
        <div class="track-title">${escapeHtml(item.title)}</div>
        <div class="track-sub">
          <span>${escapeHtml(item.artist)} • ${fmtTime((item.durationMs || 0) / 1000)}</span>
        </div>
      </div>
      <button class="btn-gradient" style="padding:8px 14px;font-size:12px">Завантажити</button>
    `;
    row.querySelector("button").onclick = async (e) => {
      e.stopPropagation();
      try {
        await api("/api/download", { method: "POST", body: JSON.stringify({ url: item.url }) });
        showToast(`Завантаження: ${item.title}`);
        pollDownloads();
      } catch (err) {
        showToast(err.message);
      }
    };
    listEl.appendChild(row);
  });
}

document.getElementById("btn-clear-search").onclick = () => renderSearchResults([]);

async function submitDownloadInput() {
  const input = document.getElementById("download-url");
  const val = input.value.trim();
  if (!val) return showToast("Введи назву треку або встав посилання");

  // If URL -> download directly; if text -> search 5 variants
  if (/https?:\/\//i.test(val)) {
    try {
      await api("/api/download", { method: "POST", body: JSON.stringify({ url: val }) });
      input.value = "";
      showToast("Додано в чергу завантажень!");
      pollDownloads();
    } catch (err) {
      showToast(err.message);
    }
  } else {
    renderSearchResults([], true);
    try {
      const res = await api(`/api/search?q=${encodeURIComponent(val)}`);
      if (!res.results?.length) {
        renderSearchResults([]);
        showToast("Нічого не знайдено за цим запитом");
      } else {
        renderSearchResults(res.results);
      }
    } catch (err) {
      renderSearchResults([]);
      showToast(err.message);
    }
  }
}

document.getElementById("btn-download").onclick = submitDownloadInput;
document.getElementById("download-url").onkeydown = (e) => {
  if (e.key === "Enter") submitDownloadInput();
};

function renderDownloads() {
  const el = document.getElementById("downloads-list");
  const active = state.downloads.filter((d) => ["QUEUED", "RESOLVING", "DOWNLOADING"].includes(d.state)).length;
  const badge = document.getElementById("nav-count-downloads");
  badge.textContent = active;
  badge.classList.toggle("hidden", active === 0);

  if (!state.downloads.length) {
    el.innerHTML = `<div class="empty-state">Черга завантажень порожня</div>`;
    return;
  }

  el.innerHTML = "";
  state.downloads.forEach((d) => {
    const card = document.createElement("div");
    card.className = "dl-card";
    card.innerHTML = `
      <div class="dl-top">
        <div class="art-thumb">${d.artworkUrl ? `<img src="${d.artworkUrl}" alt="" />` : ICONS.download}</div>
        <div class="track-info">
          <div class="track-title">${escapeHtml(d.title)}</div>
          <div class="track-sub">${escapeHtml(d.errorMessage || d.statusText)}</div>
        </div>
      </div>
      <div class="dl-bar"><div class="dl-bar-fill" style="width:${Math.round((d.progress || 0) * 100)}%"></div></div>
    `;
    el.appendChild(card);
  });
}

// ---- Sync Info & Polling ----
document.getElementById("btn-copy-url").onclick = () => {
  const url = document.getElementById("sync-url").textContent;
  navigator.clipboard.writeText(url);
  showToast("Адресу сервера скопійовано!");
};

async function refreshTracks() {
  if (!state.token) return;
  try {
    const res = await api("/api/tracks");
    state.tracks = res.tracks || [];
    renderTracks();
  } catch {}
}

async function pollDownloads() {
  if (!state.token) return;
  try {
    const prevCount = state.downloads.length;
    const res = await api("/api/downloads");
    state.downloads = res.downloads || [];
    renderDownloads();
    if (prevCount !== state.downloads.length || state.downloads.some((d) => d.state === "COMPLETED")) {
      refreshTracks();
    }
  } catch {}
}

async function refreshAll() {
  try {
    const info = await fetch("/api/sync/info").then((r) => r.json());
    state.syncInfo = info;
    document.getElementById("sync-url").textContent = info.primaryUrl;
  } catch {}
  await refreshTracks();
  await pollDownloads();
}

// Init (restores session from localStorage OR persistent server pc_session.json)
(async function init() {
  if (!state.token) {
    try {
      const saved = await fetch("/api/auth/pc-session").then((r) => r.json());
      if (saved?.session?.token) {
        state.token = saved.session.token;
        state.username = saved.session.username;
        localStorage.setItem("pulse_token", state.token);
        localStorage.setItem("pulse_username", state.username);
      }
    } catch {}
  }

  if (state.token) {
    try {
      const me = await api("/api/auth/me");
      state.username = me.username;
      updateAccountUI();
      await refreshAll();
    } catch {
      state.token = "";
      openAuthOverlay("login", false);
    }
  } else {
    openAuthOverlay("login", false);
  }

  applyLanguage();
  setInterval(() => {
    if (state.token) {
      pollDownloads();
      refreshTracks();
    }
  }, 2500);
})();
