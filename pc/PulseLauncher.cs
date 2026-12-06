using System;
using System.Diagnostics;
using System.IO;

class PulseLauncher
{
    [STAThread]
    static void Main()
    {
        string baseDir = AppDomain.CurrentDomain.BaseDirectory;
        string electronExe = Path.Combine(baseDir, "node_modules", "electron", "dist", "electron.exe");
        if (!File.Exists(electronExe))
        {
            baseDir = @"";
            electronExe = Path.Combine(baseDir, "node_modules", "electron", "dist", "electron.exe");
        }

        var info = new ProcessStartInfo
        {
            FileName = electronExe,
            Arguments = "\"" + baseDir.TrimEnd('\\') + "\"",
            WorkingDirectory = baseDir,
            UseShellExecute = false,
            CreateNoWindow = true
        };
        info.EnvironmentVariables.Remove("ELECTRON_RUN_AS_NODE");
        Process.Start(info);
    }
}
