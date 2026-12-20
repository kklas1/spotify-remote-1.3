package com.example.spotifyremote;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Reads "now playing" (title, artist, cover, progress, play state) from the Windows media session.
 * No Spotify login, no Premium, no API key. Windows only.
 */
public final class NowPlaying {
	public record State(boolean active, boolean playing, String title, String artist,
						long posMs, long endMs, String coverPath, long fetchedAt) {}

	public static final State NONE = new State(false, false, "", "", 0, 0, "", 0);

	private static volatile State state = NONE;
	private static Process proc;
	private static boolean hooked = false;
	private static String lastErr = "";

	private NowPlaying() {}

	public static boolean supported() {
		return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
	}

	public static State get() { return state; }

	public static synchronized void start() {
		if (!supported() || (proc != null && proc.isAlive())) return;
		try {
			Path dir = Files.createTempDirectory("spotifyremote");
			Path script = dir.resolve("np.ps1");
			Files.writeString(script, SCRIPT, StandardCharsets.UTF_8);
			ProcessBuilder pb = new ProcessBuilder(
				"powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
				"-ExecutionPolicy", "Bypass", "-File", script.toString(),
				"-ParentPid", String.valueOf(ProcessHandle.current().pid()),
				"-CoverDir", dir.toString());
			pb.redirectErrorStream(true);
			Process p = pb.start();
			proc = p;
			if (!hooked) {
				hooked = true;
				Runtime.getRuntime().addShutdownHook(new Thread(NowPlaying::stop));
			}
			Thread t = new Thread(() -> read(p), "SpotifyRemote-NowPlaying");
			t.setDaemon(true);
			t.start();
		} catch (IOException e) {
			SpotifyRemoteClient.LOGGER.warn("Could not start now-playing reader: {}", e.toString());
		}
	}

	public static synchronized void stop() {
		if (proc != null) proc.destroy();
		proc = null;
	}

	private static void read(Process p) {
		try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = br.readLine()) != null) {
				if (!line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1);
				if (!line.startsWith("{")) continue;
				try {
					JsonObject j = JsonParser.parseString(line).getAsJsonObject();
					boolean active = j.has("active") && j.get("active").getAsBoolean();
					if (!active) { state = NONE; continue; }
					String ce = s(j, "coverErr");
					if (!ce.isEmpty() && !ce.equals(lastErr)) {
						lastErr = ce;
						SpotifyRemoteClient.LOGGER.warn("Cover helper: {}", ce);
					}
					state = new State(true,
						j.has("playing") && j.get("playing").getAsBoolean(),
						s(j, "title"), s(j, "artist"),
						l(j, "pos"), l(j, "end"), s(j, "cover"), System.currentTimeMillis());
				} catch (Exception ignored) {}
			}
		} catch (IOException ignored) {
		}
		state = NONE;
	}

	private static String s(JsonObject j, String k) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsString() : "";
	}

	private static long l(JsonObject j, String k) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsLong() : 0;
	}

	// PowerShell loop: asks Windows (SMTC) about the current media session once per second and prints one JSON line.
	// Picks: a session that is playing > the Spotify app > Windows' current session. Works for Spotify,
	// Spotify Web and YouTube Music running in a browser.
	private static final String SCRIPT = """
param([int]$ParentPid, [string]$CoverDir)
$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime]
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
  [void]$t.Wait(5000)
  $t.Result
}
function Get-BestSession($mgr) {
  $playing = $null
  $spot = $null
  foreach ($x in $mgr.GetSessions()) {
    $st = ''
    try { $st = $x.GetPlaybackInfo().PlaybackStatus.ToString() } catch {}
    if ($st -eq 'Playing' -and -not $playing) { $playing = $x }
    if ($x.SourceAppUserModelId -like '*Spotify*' -and -not $spot) { $spot = $x }
  }
  if ($playing) { return $playing }
  if ($spot) { return $spot }
  return $mgr.GetCurrentSession()
}
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$lastKey = ''
$lastCover = ''
$lastErr = ''
$tries = 0
while ($true) {
  if (-not (Get-Process -Id $ParentPid)) { break }
  $out = @{ active = $false }
  try {
    $s = Get-BestSession $mgr
    if ($s) {
      $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $info = $s.GetPlaybackInfo()
      $tl = $s.GetTimelineProperties()
      $key = $s.SourceAppUserModelId + '|' + $props.Title + '|' + $props.Artist
      if ($key -ne $lastKey) {
        $lastKey = $key
        $lastCover = ''
        $lastErr = ''
        $tries = 0
      }
      if ($lastCover -eq '' -and $tries -lt 10) {
        $tries++
        if ($props.Thumbnail) {
          try {
            $st = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
            $ns = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($st)
            $ms = New-Object System.IO.MemoryStream
            $ns.CopyTo($ms)
            $ms.Position = 0
            $img = [System.Drawing.Image]::FromStream($ms)
            $side = [Math]::Min($img.Width, $img.Height)
            $sx = [int](($img.Width - $side) / 2)
            $sy = [int](($img.Height - $side) / 2)
            $bmp = New-Object System.Drawing.Bitmap 128, 128
            $g = [System.Drawing.Graphics]::FromImage($bmp)
            $g.InterpolationMode = 'HighQualityBicubic'
            $dest = New-Object System.Drawing.Rectangle 0, 0, 128, 128
            $g.DrawImage($img, $dest, $sx, $sy, $side, $side, [System.Drawing.GraphicsUnit]::Pixel)
            $g.Dispose()
            $path = Join-Path $CoverDir ('cover_' + [Guid]::NewGuid().ToString('N') + '.png')
            $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
            $bmp.Dispose()
            $img.Dispose()
            $lastCover = $path
            $lastErr = ''
          } catch { $lastErr = $_.Exception.Message }
        } else { $lastErr = 'no thumbnail yet' }
      }
      $out = @{
        active = $true
        playing = ($info.PlaybackStatus.ToString() -eq 'Playing')
        title = [string]$props.Title
        artist = [string]$props.Artist
        pos = [int64]$tl.Position.TotalMilliseconds
        end = [int64]$tl.EndTime.TotalMilliseconds
        cover = $lastCover
        coverErr = $lastErr
      }
    }
  } catch {}
  [Console]::Out.WriteLine(($out | ConvertTo-Json -Compress))
  [Console]::Out.Flush()
  Start-Sleep -Milliseconds 1000
}
""";
}
