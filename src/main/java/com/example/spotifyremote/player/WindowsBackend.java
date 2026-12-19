package com.example.spotifyremote.player;

import com.example.spotifyremote.SpotifyRemoteClient;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Windows: talks to the system media session (SMTC) through one long-running PowerShell process.
 * Whatever is playing is picked up: Spotify app, Spotify Web, YouTube Music in Chrome/Edge/Firefox, etc.
 * Commands are dropped as small files into a temp folder which the script picks up 4 times a second.
 */
public final class WindowsBackend extends Backend {
	private Process proc;
	private Path dir;
	private boolean hooked = false;
	private final AtomicInteger seq = new AtomicInteger();

	@Override
	public synchronized void start() {
		if (proc != null && proc.isAlive()) return;
		try {
			dir = Files.createTempDirectory("spotifyremote");
			Path script = dir.resolve("np.ps1");
			Files.writeString(script, SCRIPT, StandardCharsets.UTF_8);
			ProcessBuilder pb = new ProcessBuilder(
				"powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
				"-ExecutionPolicy", "Bypass", "-File", script.toString(),
				"-ParentPid", String.valueOf(ProcessHandle.current().pid()),
				"-Dir", dir.toString());
			pb.redirectErrorStream(true);
			Process p = pb.start();
			proc = p;
			if (!hooked) {
				hooked = true;
				Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
			}
			Thread t = new Thread(() -> read(p), "SpotifyRemote-NowPlaying");
			t.setDaemon(true);
			t.start();
		} catch (IOException e) {
			SpotifyRemoteClient.LOGGER.warn("Could not start now-playing reader: {}", e.toString());
		}
	}

	@Override
	public synchronized void stop() {
		if (proc != null) proc.destroy();
		proc = null;
		state = Track.NONE;
	}

	@Override
	public void send(Cmd cmd, long arg) {
		Path d = dir;
		if (d == null || proc == null) return;
		String text = switch (cmd) {
			case PLAY_PAUSE -> "playpause";
			case NEXT -> "next";
			case PREV -> "prev";
			case SEEK -> "seek " + arg;
			case SHUFFLE -> "shuffle";
			case REPEAT -> "repeat";
			case VOL_UP -> "volup";
			case VOL_DOWN -> "voldown";
		};
		try {
			int n = seq.incrementAndGet();
			Path tmp = d.resolve(String.format("cmd_%08d.tmp", n));
			Path fin = d.resolve(String.format("cmd_%08d.txt", n));
			Files.writeString(tmp, text, StandardCharsets.UTF_8);
			Files.move(tmp, fin, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			SpotifyRemoteClient.LOGGER.warn("Could not send {}: {}", cmd, e.toString());
		}
	}

	private void read(Process p) {
		try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = br.readLine()) != null) {
				if (!line.isEmpty() && line.charAt(0) == '\uFEFF') line = line.substring(1);
				if (!line.startsWith("{")) continue;
				try {
					JsonObject j = JsonParser.parseString(line).getAsJsonObject();
					if (!(j.has("active") && j.get("active").getAsBoolean())) {
						state = Track.NONE;
						continue;
					}
					state = new Track(true,
						b(j, "playing"), s(j, "title"), s(j, "artist"),
						l(j, "pos"), l(j, "end"), s(j, "cover"), s(j, "source"),
						b(j, "shuffle"), (int) l(j, "repeat"), System.currentTimeMillis());
				} catch (Exception ignored) {
				}
			}
		} catch (IOException ignored) {
		}
		state = Track.NONE;
	}

	private static boolean b(JsonObject j, String k) {
		return j.has(k) && !j.get(k).isJsonNull() && j.get(k).getAsBoolean();
	}

	private static String s(JsonObject j, String k) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsString() : "";
	}

	private static long l(JsonObject j, String k) {
		return j.has(k) && !j.get(k).isJsonNull() ? j.get(k).getAsLong() : 0;
	}

	private static final String SCRIPT = """
param([int]$ParentPid, [string]$Dir)
$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType=WindowsRuntime]
$null = [Windows.Media.MediaPlaybackAutoRepeatMode, Windows.Media, ContentType=WindowsRuntime]
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
  [void]$t.Wait(5000)
  $t.Result
}
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$wsh = New-Object -ComObject WScript.Shell
$script:lastKey = ''
$script:lastCover = ''

# Prefer a session that is actually playing; otherwise the one Windows considers current.
function Pick {
  foreach ($x in $mgr.GetSessions()) {
    if ($x.GetPlaybackInfo().PlaybackStatus.ToString() -eq 'Playing') { return $x }
  }
  $c = $mgr.GetCurrentSession()
  if ($c) { return $c }
  foreach ($x in $mgr.GetSessions()) { return $x }
  return $null
}

function Run-Cmd($line) {
  $parts = $line.Trim().Split(' ')
  $s = Pick
  switch ($parts[0]) {
    'playpause' { if ($s) { [void](Await ($s.TryTogglePlayPauseAsync()) ([bool])) } }
    'next'      { if ($s) { [void](Await ($s.TrySkipNextAsync()) ([bool])) } }
    'prev'      { if ($s) { [void](Await ($s.TrySkipPreviousAsync()) ([bool])) } }
    'seek'      { if ($s) { $ticks = [int64]$parts[1] * 10000; [void](Await ($s.TryChangePlaybackPositionAsync($ticks)) ([bool])) } }
    'shuffle'   { if ($s) { $cur = [bool]$s.GetPlaybackInfo().IsShuffleActive; [void](Await ($s.TryChangeShuffleActiveAsync(-not $cur)) ([bool])) } }
    'repeat'    {
      if ($s) {
        $cur = 0
        if ($s.GetPlaybackInfo().AutoRepeatMode -ne $null) { $cur = [int]$s.GetPlaybackInfo().AutoRepeatMode }
        # enum: None=0, Track=1, List=2   cycle: off -> list -> track -> off
        $next = 2
        if ($cur -eq 2) { $next = 1 } elseif ($cur -eq 1) { $next = 0 }
        [void](Await ($s.TryChangeAutoRepeatModeAsync([Windows.Media.MediaPlaybackAutoRepeatMode]$next)) ([bool]))
      }
    }
    'volup'     { 1..5 | ForEach-Object { $wsh.SendKeys([char]175) } }
    'voldown'   { 1..5 | ForEach-Object { $wsh.SendKeys([char]174) } }
  }
}

function Emit {
  $out = @{ active = $false }
  try {
    $s = Pick
    if ($s) {
      $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
      $info = $s.GetPlaybackInfo()
      $tl = $s.GetTimelineProperties()
      $app = [string]$s.SourceAppUserModelId
      $key = $app + '|' + $props.Title + '|' + $props.Artist
      if ($key -ne $script:lastKey) {
        $script:lastKey = $key
        $script:lastCover = ''
        if ($props.Thumbnail) {
          $st = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
          $ns = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($st)
          $ms = New-Object System.IO.MemoryStream
          $ns.CopyTo($ms)
          $ms.Position = 0
          $img = [System.Drawing.Image]::FromStream($ms)
          $bmp = New-Object System.Drawing.Bitmap 128, 128
          $g = [System.Drawing.Graphics]::FromImage($bmp)
          $g.InterpolationMode = 'HighQualityBicubic'
          $g.DrawImage($img, 0, 0, 128, 128)
          $g.Dispose()
          $path = Join-Path $Dir ('cover_' + [Guid]::NewGuid().ToString('N') + '.png')
          $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
          $bmp.Dispose()
          $img.Dispose()
          $script:lastCover = $path
        }
      }
      $playing = ($info.PlaybackStatus.ToString() -eq 'Playing')
      $pos = [double]$tl.Position.TotalMilliseconds
      $end = [double]$tl.EndTime.TotalMilliseconds
      if ($playing) { $pos += ([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalMilliseconds }
      if ($end -gt 0 -and $pos -gt $end) { $pos = $end }
      if ($pos -lt 0) { $pos = 0 }
      $rep = 0
      if ($info.AutoRepeatMode -ne $null) { $rep = [int]$info.AutoRepeatMode }
      $out = @{
        active = $true
        playing = $playing
        title = [string]$props.Title
        artist = [string]$props.Artist
        pos = [int64]$pos
        end = [int64]$end
        cover = $script:lastCover
        source = $app
        shuffle = [bool]$info.IsShuffleActive
        repeat = $rep
      }
    }
  } catch {}
  [Console]::Out.WriteLine(($out | ConvertTo-Json -Compress))
  [Console]::Out.Flush()
}

$tick = 0
while ($true) {
  if (-not (Get-Process -Id $ParentPid)) { break }
  $changed = $false
  $files = Get-ChildItem -Path $Dir -Filter 'cmd_*.txt' | Sort-Object Name
  foreach ($f in $files) {
    $c = Get-Content -Raw -Path $f.FullName
    Remove-Item -Path $f.FullName
    try { Run-Cmd $c } catch {}
    $changed = $true
  }
  if ($changed) { Start-Sleep -Milliseconds 200 }
  if ($changed -or $tick -le 0) { Emit; $tick = 4 }
  $tick--
  Start-Sleep -Milliseconds 250
}
""";
}
