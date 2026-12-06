import { app, BrowserWindow, ipcMain } from "electron";
import path from "path";
import { fileURLToPath } from "url";
import { startServer, PORT } from "./server.mjs";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

app.setPath("userData", path.join(__dirname, "data", "electron-profile"));

let mainWindow = null;

async function ensureServer() {
  try {
    const resp = await fetch(`http://127.0.0.1:${PORT}/api/sync/info`);
    if (resp.ok) return;
  } catch {}
  await startServer();
}

async function createWindow() {
  await ensureServer();

  mainWindow = new BrowserWindow({
    width: 1180,
    height: 760,
    resizable: false,
    maximizable: false,
    fullscreenable: false,
    backgroundColor: "#09090E",
    frame: false,
    icon: path.join(__dirname, "public", "icon.png"),
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
    },
  });

  mainWindow.setMenuBarVisibility(false);
  await mainWindow.loadURL(`http://127.0.0.1:${PORT}`);

  mainWindow.on("closed", () => {
    mainWindow = null;
  });
}

ipcMain.on("window:minimize", () => mainWindow?.minimize());
ipcMain.on("window:close", () => mainWindow?.close());

app.whenReady().then(createWindow);

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
