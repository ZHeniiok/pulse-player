import express from "express";
import multer from "multer";
import ffmpegPath from "ffmpeg-static";
import crypto from "crypto";
import fs from "fs";
import path from "path";
import os from "os";
import { spawn } from "child_process";
import { fileURLToPath } from "url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export const PORT = 8787;
const DATA_DIR = path.join(__dirname, "data");
const ACCOUNTS_FILE = path.join(DATA_DIR, "accounts.json");
const PC_SESSION_FILE = path.join(DATA_DIR, "pc_session.json");
const USERS_DIR = path.join(DATA_DIR, "users");
const YTDLP_BIN = path.join(__dirname, "bin", "yt-dlp.exe");

fs.mkdirSync(USERS_DIR, { recursive: true });

// ---- Accounts & Tokens ----
function loadAccounts() {
  if (!fs.existsSync(ACCOUNTS_FILE)) return { users: {}, tokens: {} };
  try {
    return JSON.parse(fs.readFileSync(ACCOUNTS_FILE, "utf8"));
  } catch {
    return { users: {}, tokens: {} };
  }
}

function saveAccounts(db) {
  fs.writeFileSync(ACCOUNTS_FILE, JSON.stringify(db, null, 2), "utf8");
}

function savePcSession(token, username) {
  try {
    fs.writeFileSync(PC_SESSION_FILE, JSON.stringify({ token, username }, null, 2), "utf8");
  } catch {}
}

function loadPcSession() {
  if (!fs.existsSync(PC_SESSION_FILE)) return null;
  try {
    return JSON.parse(fs.readFileSync(PC_SESSION_FILE, "utf8"));
  } catch {
    return null;
  }
}

function clearPcSession() {
  try {
    if (fs.existsSync(PC_SESSION_FILE)) fs.unlinkSync(PC_SESSION_FILE);
  } catch {}
}

function hashPassword(password, salt = crypto.randomBytes(16).toString("hex")) {
  const derived = crypto.scryptSync(password, salt, 64).toString("hex");
  return `${salt}:${derived}`;
}

function verifyPassword(password, stored) {
  const [salt, key] = stored.split(":");
  if (!salt || !key) return false;
  const derived = crypto.scryptSync(password, salt, 64).toString("hex");
  return crypto.timingSafeEqual(Buffer.from(key, "hex"), Buffer.from(derived, "hex"));
}

function sanitizeUsername(raw) {
  return String(raw || "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_.-]/g, "");
}

function getUserPaths(username) {
  const base = path.join(USERS_DIR, username);
  const audioDir = path.join(base, "audio");
  const artworkDir = path.join(base, "artwork");
  const tracksFile = path.join(base, "tracks.json");
  fs.mkdirSync(audioDir, { recursive: true });
  fs.mkdirSync(artworkDir, { recursive: true });
  return { base, audioDir, artworkDir, tracksFile };
}

function loadTracks(username) {
  const { tracksFile, audioDir } = getUserPaths(username);
  if (!fs.existsSync(tracksFile)) return [];
  try {
    const list = JSON.parse(fs.readFileSync(tracksFile, "utf8"));
    return list
      .filter((t) => t.audioFile && fs.existsSync(path.join(audioDir, t.audioFile)))
      .sort((a, b) => (b.addedAt || 0) - (a.addedAt || 0));
  } catch {
    return [];
  }
}

function saveTracks(username, tracks) {
  const { tracksFile } = getUserPaths(username);
  fs.writeFileSync(tracksFile, JSON.stringify(tracks, null, 2), "utf8");
}

// ---- Network Helpers ----
function getLanIps() {
  const nets = os.networkInterfaces();
  const ips = [];
  for (const list of Object.values(nets)) {
    for (const net of list || []) {
      if (net.family === "IPv4" && !net.internal && !net.address.startsWith("169.254.")) {
        ips.push(net.address);
      }
    }
  }
  // Prefer standard Wi-Fi/LAN subnets first
  return ips.sort((a, b) => {
    const score = (ip) => (ip.startsWith("192.168.") ? 0 : ip.startsWith("10.") ? 1 : 2);
    return score(a) - score(b);
  });
}

// ---- Spotify & URL Helpers ----
const URL_REGEX = /https?:\/\/[^\s<>"]+/;

function extractUrl(input) {
  const m = String(input || "").trim().match(URL_REGEX);
  return m ? m[0].replace(/[.,)\]]+$/, "") : null;
}

function detectSource(url) {
  const lower = url.toLowerCase();
  if (lower.includes("spotify.com") || lower.includes("spotify.link")) return "SPOTIFY";
  if (lower.includes("soundcloud.com")) return "SOUNDCLOUD";
  return "YOUTUBE_MUSIC";
}

async function resolveSpotifyMetadata(rawUrl) {
  const headers = {
    "User-Agent":
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
  };
  let finalUrl = rawUrl;
  if (rawUrl.includes("spotify.link") || !rawUrl.includes("open.spotify.com/")) {
    try {
      const resp = await fetch(rawUrl, { headers, redirect: "follow" });
      finalUrl = resp.url || rawUrl;
    } catch {}
  }

  const idMatch = finalUrl.match(/open\.spotify\.com\/(?:intl-[a-zA-Z-]+\/)?track\/([a-zA-Z0-9]+)/);
  const trackId = idMatch ? idMatch[1] : null;

  if (trackId) {
    try {
      const resp = await fetch(`https://open.spotify.com/embed/track/${trackId}`, { headers });
      if (resp.ok) {
        const html = await resp.text();
        const m = html.match(/<script id="__NEXT_DATA__" type="application\/json">(.*?)<\/script>/s);
        if (m) {
          const data = JSON.parse(m[1]);
          const entity = data?.props?.pageProps?.state?.data?.entity;
          if (entity) {
            const title = entity.name || entity.title;
            const artists =
              (entity.artists || []).map((a) => a.name).filter(Boolean).join(", ") ||
              entity.subtitle ||
              "Unknown Artist";
            const images = entity.visualIdentity?.image || entity.coverArt?.sources || [];
            const bestImg = images.sort(
              (a, b) => (b.maxWidth || b.width || 0) - (a.maxWidth || a.width || 0)
            )[0];
            if (title) {
              return {
                title,
                artist: artists,
                artworkUrl: bestImg?.url || null,
                durationMs: Number(entity.duration || 0),
              };
            }
          }
        }
      }
    } catch {}
  }

  // Fallback oEmbed
  const oembedResp = await fetch(
    `https://open.spotify.com/oembed?url=${encodeURIComponent(finalUrl)}`,
    { headers }
  );
  if (oembedResp.ok) {
    const obj = await oembedResp.json();
    if (obj.title) {
      return {
        title: obj.title,
        artist: "Spotify",
        artworkUrl: obj.thumbnail_url || null,
        durationMs: 0,
      };
    }
  }
  throw new Error("Не вдалося отримати метадані треку зі Spotify");
}

function runProcess(bin, args, onLine) {
  return new Promise((resolve, reject) => {
    const child = spawn(bin, args, { windowsHide: true });
    let stdout = "";
    let stderr = "";
    child.stdout.on("data", (chunk) => {
      const text = chunk.toString();
      stdout += text;
      if (onLine) text.split(/\r?\n/).forEach((l) => l && onLine(l));
    });
    child.stderr.on("data", (chunk) => {
      const text = chunk.toString();
      stderr += text;
      if (onLine) text.split(/\r?\n/).forEach((l) => l && onLine(l));
    });
    child.on("error", reject);
    child.on("close", (code) => {
      if (code === 0) resolve({ stdout, stderr });
      else reject(new Error(stderr.trim() || `Process exited with code ${code}`));
    });
  });
}

// Per-user active downloads map
const userDownloads = new Map();

function getUserDownloads(username) {
  if (!userDownloads.has(username)) userDownloads.set(username, []);
  return userDownloads.get(username);
}

async function startDownload(username, rawInput) {
  const cleaned = String(rawInput || "").trim();
  if (!cleaned) throw new Error("Введи посилання або назву треку");

  const extractedUrl = extractUrl(cleaned);
  const isSearchQuery = !extractedUrl;
  const url = extractedUrl || cleaned;
  const source = isSearchQuery ? "YOUTUBE_MUSIC" : detectSource(url);

  const taskId = crypto.randomUUID();
  const list = getUserDownloads(username);
  const task = {
    id: taskId,
    url,
    source,
    title: isSearchQuery ? `Пошук: ${cleaned}` : "Отримання інформації...",
    artist: "",
    artworkUrl: null,
    progress: 0,
    statusText: isSearchQuery ? "Пошук треку..." : "Отримання метаданих...",
    state: "RESOLVING",
    errorMessage: null,
  };
  list.unshift(task);
  if (list.length > 20) list.pop();

  (async () => {
    try {
      const { audioDir, artworkDir } = getUserPaths(username);
      const trackId = crypto.randomUUID();
      let title = "";
      let artist = "";
      let artworkUrl = null;
      let durationMs = 0;
      let ytdlTarget = isSearchQuery ? `ytsearch1:${cleaned}` : url;

      if (!isSearchQuery && source === "SPOTIFY") {
        const meta = await resolveSpotifyMetadata(url);
        title = meta.title;
        artist = meta.artist;
        artworkUrl = meta.artworkUrl;
        durationMs = meta.durationMs || 0;
        const cleanQuery = `${artist} - ${title} audio`.replace(/"/g, "");
        ytdlTarget = `ytsearch1:${cleanQuery}`;
      } else {
        try {
          const { stdout } = await runProcess(YTDLP_BIN, [
            "--dump-single-json",
            "--no-playlist",
            "--no-warnings",
            ytdlTarget,
          ]);
          const parsed = JSON.parse(stdout);
          const info = Array.isArray(parsed.entries) && parsed.entries[0] ? parsed.entries[0] : parsed;
          title = info.title || (isSearchQuery ? cleaned : `Трек ${trackId.slice(0, 6)}`);
          artist = info.artist || info.uploader || info.channel || source;
          artworkUrl = info.thumbnail || null;
          durationMs = Math.round((info.duration || 0) * 1000);
          if (info.webpage_url) ytdlTarget = info.webpage_url;
        } catch {
          title = isSearchQuery ? cleaned : `Трек ${trackId.slice(0, 6)}`;
          artist = source;
        }
      }

      task.title = title;
      task.artist = artist;
      task.artworkUrl = artworkUrl;
      task.state = "DOWNLOADING";
      task.progress = 0.05;
      task.statusText = "Завантаження аудіо...";

      let artworkFile = null;
      if (artworkUrl) {
        try {
          const imgResp = await fetch(artworkUrl);
          if (imgResp.ok) {
            const buf = Buffer.from(await imgResp.arrayBuffer());
            artworkFile = `${trackId}.jpg`;
            fs.writeFileSync(path.join(artworkDir, artworkFile), buf);
          }
        } catch {}
      }

      const outputTemplate = path.join(audioDir, `${trackId}.%(ext)s`);
      const args = [
        "-f", "bestaudio/best",
        "-x",
        "--audio-format", "m4a",
        "--audio-quality", "0",
        "--no-playlist",
        "--no-mtime",
        "--newline",
        "--ffmpeg-location", ffmpegPath,
        "-o", outputTemplate,
        ytdlTarget,
      ];

      await runProcess(YTDLP_BIN, args, (line) => {
        const pctMatch = line.match(/(\d+(?:\.\d+)?)%/);
        if (pctMatch) {
          const p = parseFloat(pctMatch[1]);
          task.progress = Math.min(0.95, Math.max(0.05, p / 100));
          task.statusText = `Завантаження ${Math.round(p)}%`;
        } else if (line.includes("[ExtractAudio]") || line.toLowerCase().includes("ffmpeg")) {
          task.progress = 0.96;
          task.statusText = "Конвертація в M4A...";
        }
      });

      const savedFile = fs.readdirSync(audioDir).find((f) => f.startsWith(trackId));
      if (!savedFile) throw new Error("Аудіофайл не збережено");

      const track = {
        id: trackId,
        title,
        artist,
        source,
        audioFile: savedFile,
        artworkFile,
        durationMs,
        addedAt: Date.now(),
        isFavorite: false,
        originalUrl: url,
      };

      const existing = loadTracks(username);
      saveTracks(username, [track, ...existing]);

      task.progress = 1;
      task.state = "COMPLETED";
      task.statusText = "Готово";
      setTimeout(() => {
        const idx = list.findIndex((t) => t.id === taskId);
        if (idx !== -1) list.splice(idx, 1);
      }, 3000);
    } catch (err) {
      task.state = "FAILED";
      task.statusText = "Помилка завантаження";
      task.errorMessage = err?.message || "Невідома помилка";
    }
  })();

  return task;
}

// ---- Express Server ----
export function createServer() {
  const app = express();
  app.use(express.json({ limit: "10mb" }));

  // CORS for LAN / mobile / Electron
  app.use((req, res, next) => {
    res.setHeader("Access-Control-Allow-Origin", "*");
    res.setHeader("Access-Control-Allow-Methods", "GET,POST,PATCH,DELETE,OPTIONS");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type,Authorization");
    if (req.method === "OPTIONS") return res.sendStatus(204);
    next();
  });

  app.use(express.static(path.join(__dirname, "public")));

  // Auth middleware
  function requireAuth(req, res, next) {
    const authHeader = req.headers.authorization || "";
    const bearer = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : null;
    const token = bearer || req.query.token;
    if (!token) return res.status(401).json({ error: "Необхідна авторизація" });
    const db = loadAccounts();
    const username = db.tokens[token];
    if (!username) return res.status(401).json({ error: "Недійсний токен" });
    req.username = username;
    req.token = token;
    next();
  }

  // Public sync info
  app.get("/api/sync/info", (req, res) => {
    const ips = getLanIps();
    res.json({
      app: "Pulse Player PC",
      port: PORT,
      ips,
      primaryUrl: ips[0] ? `http://${ips[0]}:${PORT}` : `http://127.0.0.1:${PORT}`,
    });
  });

  // Register
  app.post("/api/auth/register", (req, res) => {
    const username = sanitizeUsername(req.body?.username);
    const password = String(req.body?.password || "");
    if (username.length < 2) {
      return res.status(400).json({ error: "Логін має містити мінімум 2 латинські символи" });
    }
    if (password.length < 4) {
      return res.status(400).json({ error: "Пароль має містити мінімум 4 символи" });
    }
    const db = loadAccounts();
    if (db.users[username]) {
      return res.status(409).json({ error: "Такий акаунт вже існує — спробуй увійти" });
    }
    db.users[username] = {
      passwordHash: hashPassword(password),
      createdAt: Date.now(),
    };
    const token = crypto.randomBytes(32).toString("hex");
    db.tokens[token] = username;
    saveAccounts(db);
    getUserPaths(username);
    if (req.body?.rememberPc) savePcSession(token, username);
    res.json({ token, username });
  });

  // Login
  app.post("/api/auth/login", (req, res) => {
    const username = sanitizeUsername(req.body?.username);
    const password = String(req.body?.password || "");
    const db = loadAccounts();
    const user = db.users[username];
    if (!user || !verifyPassword(password, user.passwordHash)) {
      return res.status(401).json({ error: "Невірний логін або пароль" });
    }
    const token = crypto.randomBytes(32).toString("hex");
    db.tokens[token] = username;
    saveAccounts(db);
    if (req.body?.rememberPc) savePcSession(token, username);
    res.json({ token, username });
  });

  app.get("/api/auth/me", requireAuth, (req, res) => {
    res.json({ username: req.username });
  });

  // Persistent PC session endpoints (auto-login on Pulse Player PC)
  app.get("/api/auth/pc-session", (req, res) => {
    const session = loadPcSession();
    if (!session || !session.token) return res.json({ session: null });
    const db = loadAccounts();
    const username = db.tokens[session.token];
    if (!username) return res.json({ session: null });
    res.json({ session: { token: session.token, username } });
  });

  app.post("/api/auth/pc-logout", (req, res) => {
    clearPcSession();
    res.json({ ok: true });
  });

  // List local account usernames (for quick switching on PC)
  app.get("/api/auth/accounts", (req, res) => {
    const db = loadAccounts();
    res.json({ accounts: Object.keys(db.users) });
  });

  // Change / reset password for a local account
  app.post("/api/auth/change-password", (req, res) => {
    const username = sanitizeUsername(req.body?.username);
    const newPassword = String(req.body?.newPassword || "");
    if (newPassword.length < 4) {
      return res.status(400).json({ error: "Новий пароль має містити мінімум 4 символи" });
    }
    const db = loadAccounts();
    if (!db.users[username]) {
      return res.status(404).json({ error: "Акаунт не знайдено" });
    }
    db.users[username].passwordHash = hashPassword(newPassword);
    const token = crypto.randomBytes(32).toString("hex");
    db.tokens[token] = username;
    saveAccounts(db);
    if (req.body?.rememberPc) savePcSession(token, username);
    res.json({ token, username });
  });

  // Tracks list
  app.get("/api/tracks", requireAuth, (req, res) => {
    const tracks = loadTracks(req.username).map((t) => ({
      id: t.id,
      title: t.title,
      artist: t.artist,
      source: t.source,
      durationMs: t.durationMs || 0,
      addedAt: t.addedAt || 0,
      isFavorite: Boolean(t.isFavorite),
      originalUrl: t.originalUrl || "",
      hasArtwork: Boolean(t.artworkFile),
    }));
    res.json({ tracks });
  });

  // Stream / download audio
  app.get("/api/tracks/:id/audio", requireAuth, (req, res) => {
    const tracks = loadTracks(req.username);
    const track = tracks.find((t) => t.id === req.params.id);
    if (!track) return res.sendStatus(404);
    const filePath = path.join(getUserPaths(req.username).audioDir, track.audioFile);
    if (!fs.existsSync(filePath)) return res.sendStatus(404);
    res.sendFile(filePath);
  });

  // Artwork
  app.get("/api/tracks/:id/artwork", requireAuth, (req, res) => {
    const tracks = loadTracks(req.username);
    const track = tracks.find((t) => t.id === req.params.id);
    if (!track || !track.artworkFile) return res.sendStatus(404);
    const filePath = path.join(getUserPaths(req.username).artworkDir, track.artworkFile);
    if (!fs.existsSync(filePath)) return res.sendStatus(404);
    res.sendFile(filePath);
  });

  // Toggle / update favorite
  app.patch("/api/tracks/:id/favorite", requireAuth, (req, res) => {
    const tracks = loadTracks(req.username);
    const idx = tracks.findIndex((t) => t.id === req.params.id);
    if (idx === -1) return res.sendStatus(404);
    const nextVal =
      typeof req.body?.isFavorite === "boolean"
        ? req.body.isFavorite
        : !tracks[idx].isFavorite;
    tracks[idx].isFavorite = nextVal;
    saveTracks(req.username, tracks);
    res.json({ id: tracks[idx].id, isFavorite: nextVal });
  });

  // Delete track
  app.delete("/api/tracks/:id", requireAuth, (req, res) => {
    const { audioDir, artworkDir } = getUserPaths(req.username);
    const tracks = loadTracks(req.username);
    const target = tracks.find((t) => t.id === req.params.id);
    if (target) {
      try {
        if (target.audioFile) fs.unlinkSync(path.join(audioDir, target.audioFile));
      } catch {}
      try {
        if (target.artworkFile) fs.unlinkSync(path.join(artworkDir, target.artworkFile));
      } catch {}
    }
    const updated = tracks.filter((t) => t.id !== req.params.id);
    saveTracks(req.username, updated);
    res.json({ ok: true });
  });

  // Upload track from Phone -> PC (Two-Way Sync)
  const upload = multer({ dest: path.join(DATA_DIR, "tmp") });
  app.post(
    "/api/sync/upload",
    requireAuth,
    upload.fields([
      { name: "audio", maxCount: 1 },
      { name: "artwork", maxCount: 1 },
    ]),
    (req, res) => {
      try {
        const meta = JSON.parse(req.body.meta || "{}");
        const audioUpload = req.files?.audio?.[0];
        if (!audioUpload || !meta.id) {
          return res.status(400).json({ error: "Відсутній аудіофайл або id треку" });
        }

        const { audioDir, artworkDir } = getUserPaths(req.username);
        const existing = loadTracks(req.username);

        // If already exists on PC, skip duplicate and clean temp files
        if (existing.some((t) => t.id === meta.id)) {
          try { fs.unlinkSync(audioUpload.path); } catch {}
          if (req.files?.artwork?.[0]) {
            try { fs.unlinkSync(req.files.artwork[0].path); } catch {}
          }
          return res.json({ status: "already_exists", id: meta.id });
        }

        const ext = path.extname(audioUpload.originalname || ".m4a") || ".m4a";
        const audioFile = `${meta.id}${ext}`;
        fs.renameSync(audioUpload.path, path.join(audioDir, audioFile));

        let artworkFile = null;
        const artUpload = req.files?.artwork?.[0];
        if (artUpload) {
          artworkFile = `${meta.id}.jpg`;
          fs.renameSync(artUpload.path, path.join(artworkDir, artworkFile));
        }

        const newTrack = {
          id: meta.id,
          title: meta.title || "Без назви",
          artist: meta.artist || "Невідомий",
          source: meta.source || "LOCAL",
          audioFile,
          artworkFile,
          durationMs: Number(meta.durationMs || 0),
          addedAt: Number(meta.addedAt || Date.now()),
          isFavorite: Boolean(meta.isFavorite),
          originalUrl: meta.originalUrl || "",
        };

        saveTracks(req.username, [newTrack, ...existing]);
        res.json({ status: "uploaded", id: meta.id });
      } catch (err) {
        res.status(500).json({ error: err.message });
      }
    }
  );

  // Search tracks by name (returns top 5 with duration & thumbnail)
  app.get("/api/search", requireAuth, async (req, res) => {
    const q = String(req.query.q || "").trim();
    if (!q) return res.json({ results: [] });
    try {
      const { stdout } = await runProcess(YTDLP_BIN, [
        "--flat-playlist",
        "--dump-json",
        "--no-warnings",
        `ytsearch5:${q}`,
      ]);
      const results = stdout
        .split(/\r?\n/)
        .filter((l) => l.trim().startsWith("{"))
        .map((line) => {
          try {
            const obj = JSON.parse(line);
            const thumb =
              obj.thumbnail ||
              (Array.isArray(obj.thumbnails) && obj.thumbnails.length
                ? obj.thumbnails[obj.thumbnails.length - 1].url
                : null);
            const url = obj.url?.startsWith("http")
              ? obj.url
              : obj.id
              ? `https://www.youtube.com/watch?v=${obj.id}`
              : null;
            if (!url) return null;
            return {
              id: obj.id || url,
              title: obj.title || q,
              artist: obj.channel || obj.uploader || "YouTube",
              durationMs: Math.round((obj.duration || 0) * 1000),
              artworkUrl: thumb,
              url,
            };
          } catch {
            return null;
          }
        })
        .filter(Boolean);
      res.json({ results });
    } catch (err) {
      res.status(500).json({ error: err.message || "Помилка пошуку" });
    }
  });

  // Download from Spotify / SoundCloud / YouTube Music on PC
  app.post("/api/download", requireAuth, async (req, res) => {
    try {
      const task = await startDownload(req.username, req.body?.url);
      res.json({ task });
    } catch (err) {
      res.status(400).json({ error: err.message });
    }
  });

  app.get("/api/downloads", requireAuth, (req, res) => {
    res.json({ downloads: getUserDownloads(req.username) });
  });

  app.delete("/api/downloads/:id", requireAuth, (req, res) => {
    const list = getUserDownloads(req.username);
    const idx = list.findIndex((t) => t.id === req.params.id);
    if (idx !== -1) list.splice(idx, 1);
    res.json({ ok: true });
  });

  return app;
}

export function startServer() {
  return new Promise((resolve) => {
    const app = createServer();
    const server = app.listen(PORT, "0.0.0.0", () => {
      console.log(`Pulse Player Sync Server listening on http://0.0.0.0:${PORT}`);
      resolve(server);
    });
  });
}

// Allow running standalone: node server.mjs
if (process.argv[1] && path.resolve(process.argv[1]) === path.resolve(__filename)) {
  startServer();
}
