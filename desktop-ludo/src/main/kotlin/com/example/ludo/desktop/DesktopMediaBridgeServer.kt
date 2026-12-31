package com.example.ludo.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import java.awt.Desktop
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

data class BridgeVoiceCommand(
    val action: String = "idle", // "join" | "leave" | "idle"
    val appId: String = "",
    val channel: String = "",
    val token: String = "",
    val agoraUid: Int = 0,
    val displayName: String = "",
    val muted: Boolean = false,
    val deafened: Boolean = false,
    val seq: Long = 0L
)

data class BridgeAudioCommand(
    val action: String = "idle", // "play" | "pause" | "resume" | "stop" | "seek" | "volume"
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val url: String = "",
    val seekSec: Double = 0.0,
    val volume: Double = 0.8,
    val seq: Long = 0L
)

data class BridgeLiveState(
    val serverRunning: Boolean = false,
    val bridgeUrl: String = "",
    val voiceStatus: String = "idle", // "idle" | "joining" | "connected" | "error"
    val voiceError: String = "",
    val voiceMuted: Boolean = false,
    val voiceDeafened: Boolean = false,
    val remoteAgoraUids: Set<Int> = emptySet(),
    val speakingAgoraUids: Set<Int> = emptySet(),
    val audioTrackId: String = "",
    val audioTitle: String = "",
    val audioArtist: String = "",
    val audioPlaying: Boolean = false,
    val audioPositionSec: Double = 0.0,
    val audioDurationSec: Double = 0.0,
    val audioEndedSeq: Long = 0L,
    val audioError: String = ""
)

/**
 * Embedded loopback-only (`127.0.0.1`) HTTP companion server powering two real cross-platform
 * capabilities without bundling massive native C++/FFmpeg binaries in the Windows MSI:
 * 1. Official Agora Web SDK 4.25.0 live 2-way audio voice calls (same channel & UID as Android!)
 * 2. Native HTML5 audio playback for MP3, M4A, MP4, AAC, WAV, FLAC, and OGG Music Vault tracks.
 */
class DesktopMediaBridgeServer {
    private val json = Json { ignoreUnknownKeys = true }
    private val secretPrefix: String = Base64.getUrlEncoder().withoutPadding().encodeToString(
        ByteArray(18).also { SecureRandom().nextBytes(it) }
    )
    private val seqGen = AtomicLong(1L)
    private val audioEndSeqGen = AtomicLong(0L)

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var port: Int = 0

    @Volatile
    private var voiceCmd = BridgeVoiceCommand()

    @Volatile
    private var audioCmd = BridgeAudioCommand()

    private val _state = MutableStateFlow(BridgeLiveState())
    val state: StateFlow<BridgeLiveState> = _state.asStateFlow()

    @Synchronized
    fun ensureStarted(): String {
        if (server != null) return bridgeUrl()
        val srv = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        srv.executor = Executors.newCachedThreadPool { r ->
            Thread(r, "morgan-media-bridge").apply { isDaemon = true }
        }
        srv.createContext("/$secretPrefix") { exchange ->
            runCatching { handleRequest(exchange) }.onFailure {
                runCatching { sendText(exchange, 500, "text/plain", "Internal error") }
            }
        }
        srv.start()
        server = srv
        port = srv.address.port
        val url = bridgeUrl()
        _state.update { it.copy(serverRunning = true, bridgeUrl = url) }
        return url
    }

    fun bridgeUrl(): String = if (port > 0) "http://127.0.0.1:$port/$secretPrefix/" else ""

    fun openCompanionWindow(): Boolean {
        val url = ensureStarted()
        // Prefer chromeless Edge/Chrome --app window on Windows for a sleek native feel
        val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        if (isWindows) {
            val candidates = listOf(
                "msedge.exe",
                "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
                "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
                "chrome.exe",
                "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe"
            )
            for (bin in candidates) {
                val started = runCatching {
                    ProcessBuilder(bin, "--app=$url", "--window-size=440,560").start()
                    true
                }.getOrDefault(false)
                if (started) return true
            }
        }
        return runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
                true
            } else false
        }.getOrDefault(false)
    }

    fun joinVoice(
        appId: String,
        channel: String,
        token: String,
        agoraUid: Int,
        displayName: String,
        openWindow: Boolean = true
    ) {
        ensureStarted()
        voiceCmd = BridgeVoiceCommand(
            action = "join",
            appId = appId,
            channel = channel,
            token = token,
            agoraUid = agoraUid,
            displayName = displayName,
            muted = false,
            deafened = false,
            seq = seqGen.incrementAndGet()
        )
        _state.update {
            it.copy(voiceStatus = "joining", voiceError = "", voiceMuted = false, voiceDeafened = false)
        }
        if (openWindow) openCompanionWindow()
    }

    fun leaveVoice() {
        voiceCmd = voiceCmd.copy(action = "leave", seq = seqGen.incrementAndGet())
        _state.update {
            it.copy(
                voiceStatus = "idle",
                voiceError = "",
                remoteAgoraUids = emptySet(),
                speakingAgoraUids = emptySet()
            )
        }
    }

    fun setVoiceMuted(muted: Boolean) {
        voiceCmd = voiceCmd.copy(muted = muted, seq = seqGen.incrementAndGet())
        _state.update { it.copy(voiceMuted = muted) }
    }

    fun setVoiceDeafened(deafened: Boolean) {
        voiceCmd = voiceCmd.copy(deafened = deafened, seq = seqGen.incrementAndGet())
        _state.update { it.copy(voiceDeafened = deafened) }
    }

    fun playAudio(
        trackId: String,
        title: String,
        artist: String,
        rawUrl: String,
        isLocalFile: Boolean = false,
        openWindow: Boolean = true
    ) {
        ensureStarted()
        val playableUrl = if (isLocalFile) {
            val file = runCatching { File(URI(rawUrl)) }.getOrNull()
            if (file != null && file.exists()) {
                val enc = URLEncoder.encode(file.name, StandardCharsets.UTF_8)
                "http://127.0.0.1:$port/$secretPrefix/local-audio/$enc"
            } else rawUrl
        } else {
            rawUrl
        }
        audioCmd = BridgeAudioCommand(
            action = "play",
            trackId = trackId,
            title = title,
            artist = artist,
            url = playableUrl,
            volume = audioCmd.volume,
            seq = seqGen.incrementAndGet()
        )
        _state.update {
            it.copy(
                audioTrackId = trackId,
                audioTitle = title,
                audioArtist = artist,
                audioPlaying = true,
                audioPositionSec = 0.0,
                audioError = ""
            )
        }
        if (openWindow) openCompanionWindow()
    }

    fun togglePauseAudio() {
        val nextPlay = !_state.value.audioPlaying
        audioCmd = audioCmd.copy(action = if (nextPlay) "resume" else "pause", seq = seqGen.incrementAndGet())
        _state.update { it.copy(audioPlaying = nextPlay) }
    }

    fun stopAudio() {
        audioCmd = audioCmd.copy(action = "stop", seq = seqGen.incrementAndGet())
        _state.update {
            it.copy(audioPlaying = false, audioTrackId = "", audioTitle = "", audioArtist = "", audioPositionSec = 0.0, audioDurationSec = 0.0)
        }
    }

    fun seekAudio(seconds: Double) {
        audioCmd = audioCmd.copy(action = "seek", seekSec = seconds.coerceAtLeast(0.0), seq = seqGen.incrementAndGet())
        _state.update { it.copy(audioPositionSec = seconds.coerceAtLeast(0.0)) }
    }

    fun setAudioVolume(volume: Double) {
        audioCmd = audioCmd.copy(action = "volume", volume = volume.coerceIn(0.0, 1.0), seq = seqGen.incrementAndGet())
    }

    @Synchronized
    fun stop() {
        server?.stop(0)
        server = null
        port = 0
        _state.update { BridgeLiveState() }
    }

    private fun handleRequest(exchange: HttpExchange) {
        val path = exchange.requestURI.path.removePrefix("/$secretPrefix").ifBlank { "/" }
        when {
            exchange.requestMethod == "GET" && (path == "/" || path == "") -> {
                sendText(exchange, 200, "text/html; charset=utf-8", companionHtml(secretPrefix))
            }
            exchange.requestMethod == "GET" && path == "/state" -> {
                val payload = buildJsonObject {
                    put("voice", buildJsonObject {
                        put("action", voiceCmd.action)
                        put("appId", voiceCmd.appId)
                        put("channel", voiceCmd.channel)
                        put("token", voiceCmd.token)
                        put("agoraUid", voiceCmd.agoraUid)
                        put("displayName", voiceCmd.displayName)
                        put("muted", voiceCmd.muted)
                        put("deafened", voiceCmd.deafened)
                        put("seq", voiceCmd.seq)
                    })
                    put("audio", buildJsonObject {
                        put("action", audioCmd.action)
                        put("trackId", audioCmd.trackId)
                        put("title", audioCmd.title)
                        put("artist", audioCmd.artist)
                        put("url", audioCmd.url)
                        put("seekSec", audioCmd.seekSec)
                        put("volume", audioCmd.volume)
                        put("seq", audioCmd.seq)
                    })
                }.toString()
                sendText(exchange, 200, "application/json; charset=utf-8", payload)
            }
            exchange.requestMethod == "POST" && path == "/report" -> {
                val body = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).readText()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (obj != null) {
                    val vObj = obj["voice"] as? JsonObject
                    val aObj = obj["audio"] as? JsonObject
                    _state.update { prev ->
                        val nextVoiceStatus = vObj?.str("status", prev.voiceStatus) ?: prev.voiceStatus
                        val nextRemote = (vObj?.get("remoteUids") as? JsonArray)
                            ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }?.toSet() ?: prev.remoteAgoraUids
                        val nextSpeaking = (vObj?.get("speakingUids") as? JsonArray)
                            ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }?.toSet() ?: prev.speakingAgoraUids
                        val ended = aObj?.bool("ended", false) == true
                        prev.copy(
                            voiceStatus = nextVoiceStatus,
                            voiceError = vObj?.str("error", "") ?: prev.voiceError,
                            voiceMuted = vObj?.bool("muted", prev.voiceMuted) ?: prev.voiceMuted,
                            voiceDeafened = vObj?.bool("deafened", prev.voiceDeafened) ?: prev.voiceDeafened,
                            remoteAgoraUids = nextRemote,
                            speakingAgoraUids = nextSpeaking,
                            audioPlaying = aObj?.bool("playing", prev.audioPlaying) ?: prev.audioPlaying,
                            audioPositionSec = (aObj?.get("positionSec") as? JsonPrimitive)?.doubleOrNull ?: prev.audioPositionSec,
                            audioDurationSec = (aObj?.get("durationSec") as? JsonPrimitive)?.doubleOrNull ?: prev.audioDurationSec,
                            audioError = aObj?.str("error", "") ?: prev.audioError,
                            audioEndedSeq = if (ended) audioEndSeqGen.incrementAndGet() else prev.audioEndedSeq
                        )
                    }
                }
                sendText(exchange, 200, "application/json", """{"ok":true}""")
            }
            exchange.requestMethod == "GET" && path.startsWith("/local-audio/") -> {
                val rawName = URLDecoder.decode(path.removePrefix("/local-audio/"), StandardCharsets.UTF_8)
                val baseDir = DesktopMusicVaultRepository.localRecordingsDir().toFile().canonicalFile
                val target = File(baseDir, File(rawName).name).canonicalFile
                if (!target.path.startsWith(baseDir.path) || !target.exists() || !target.isFile) {
                    sendText(exchange, 404, "text/plain", "Not found")
                    return
                }
                val contentType = when (target.extension.lowercase()) {
                    "mp3" -> "audio/mpeg"
                    "m4a", "mp4" -> "audio/mp4"
                    "wav" -> "audio/wav"
                    "flac" -> "audio/flac"
                    "ogg" -> "audio/ogg"
                    "aac" -> "audio/aac"
                    else -> "application/octet-stream"
                }
                exchange.responseHeaders.set("Content-Type", contentType)
                exchange.responseHeaders.set("Accept-Ranges", "bytes")
                exchange.sendResponseHeaders(200, target.length())
                target.inputStream().use { it.copyTo(exchange.responseBody) }
                exchange.close()
            }
            else -> sendText(exchange, 404, "text/plain", "Not found")
        }
    }

    private fun sendText(exchange: HttpExchange, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", contentType)
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun companionHtml(prefix: String): String = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<title>Morgan Audio & Voice Bridge</title>
<meta name="viewport" content="width=device-width,initial-scale=1" />
<script src="https://download.agora.io/sdk/release/AgoraRTC_N-4.25.0.js"></script>
<style>
  :root { --bg:#f3f3ee; --card:#fff; --ink:#111113; --muted:#66666e; --line:#d4d4cc; --red:#d71921; }
  * { box-sizing:border-box; }
  body { margin:0; padding:18px; font-family:'Segoe UI',system-ui,sans-serif; background:var(--bg); color:var(--ink); }
  .card { background:var(--card); border:1px solid var(--line); border-radius:16px; padding:16px; margin-bottom:14px; }
  .hdr { display:flex; align-items:center; gap:8px; font-weight:700; letter-spacing:.08em; font-size:12px; color:var(--muted); margin-bottom:10px; }
  .dot { width:8px; height:8px; border-radius:99px; background:#bbb; }
  .dot.live { background:var(--red); }
  .title { font-size:16px; font-weight:700; margin:0 0 4px; }
  .sub { font-size:12px; color:var(--muted); margin:0 0 12px; }
  .row { display:flex; gap:8px; align-items:center; flex-wrap:wrap; }
  button { border:1px solid var(--line); background:#eaeae3; color:var(--ink); border-radius:10px; padding:9px 14px; font-weight:600; cursor:pointer; }
  button.primary { background:var(--ink); color:#fff; border-color:var(--ink); }
  button.red { background:var(--red); color:#fff; border-color:var(--red); }
  audio { width:100%; margin-top:8px; }
  .err { color:var(--red); font-size:12px; margin-top:8px; }
</style>
</head>
<body>
  <div class="card">
    <div class="hdr"><span id="vdot" class="dot"></span>MORGAN LIVE VOICE (AGORA 48 KHZ)</div>
    <p id="vstatus" class="title">Idle</p>
    <p id="vsub" class="sub">Keep this mini-window open while playing Ludo on Windows.</p>
    <div class="row">
      <button id="muteBtn" onclick="toggleMute()">Mute Mic</button>
      <button id="deafBtn" onclick="toggleDeafen()">Deafen</button>
      <button class="red" onclick="leaveAgora()">Leave Voice</button>
    </div>
    <div id="verr" class="err"></div>
  </div>
  <div class="card">
    <div class="hdr"><span id="adot" class="dot"></span>MUSIC VAULT PLAYER</div>
    <p id="atitle" class="title">No track selected</p>
    <p id="aartist" class="sub">Pick any song in Morgan Desktop Music Vault.</p>
    <audio id="player" controls preload="auto"></audio>
    <div id="aerr" class="err"></div>
  </div>
<script>
const BASE = '/$prefix';
let client = null, localTrack = null, remoteUsers = new Map(), speakingSet = new Set();
let vStatus = 'idle', vErr = '', vMuted = false, vDeaf = false, lastVSeq = 0, lastASeq = 0, activeTrackId = '', aErr = '';
const player = document.getElementById('player');

async function report(ended=false){
  try {
    await fetch(BASE + '/report', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        voice: {
          status: vStatus, error: vErr, muted: vMuted, deafened: vDeaf,
          remoteUids: Array.from(remoteUsers.keys()),
          speakingUids: Array.from(speakingSet)
        },
        audio: {
          playing: !player.paused && !player.ended && !!player.src,
          positionSec: player.currentTime || 0,
          durationSec: isFinite(player.duration) ? player.duration : 0,
          ended: ended, error: aErr
        }
      })
    });
  } catch(e){}
}

function updateVoiceUi(){
  document.getElementById('vstatus').textContent = vStatus.toUpperCase();
  document.getElementById('vdot').className = 'dot' + (vStatus==='connected' ? ' live' : '');
  document.getElementById('muteBtn').textContent = vMuted ? 'Unmute Mic' : 'Mute Mic';
  document.getElementById('deafBtn').textContent = vDeaf ? 'Undeafen' : 'Deafen';
  document.getElementById('verr').textContent = vErr;
}

async function joinAgora(cmd){
  if (typeof AgoraRTC === 'undefined') {
    vStatus = 'error'; vErr = 'Agora Web SDK could not load. Check internet connection.'; updateVoiceUi(); return;
  }
  try {
    await leaveAgora(false);
    vStatus = 'joining'; vErr = ''; updateVoiceUi();
    client = AgoraRTC.createClient({ mode: 'rtc', codec: 'vp8' });
    client.on('user-published', async (user, mediaType) => {
      if (mediaType === 'audio') {
        await client.subscribe(user, mediaType);
        remoteUsers.set(user.uid, user);
        if (!vDeaf && user.audioTrack) user.audioTrack.play();
      }
    });
    client.on('user-unpublished', (user, mediaType) => {
      if (mediaType === 'audio') remoteUsers.delete(user.uid);
    });
    client.on('user-left', (user) => { remoteUsers.delete(user.uid); speakingSet.delete(user.uid); });
    client.enableAudioVolumeIndicator();
    client.on('volume-indicator', (volumes) => {
      speakingSet = new Set(volumes.filter(v => v.level > 12).map(v => v.uid));
    });
    await client.join(cmd.appId, cmd.channel, cmd.token, cmd.agoraUid);
    localTrack = await AgoraRTC.createMicrophoneAudioTrack({ AEC: true, ANS: true, AGC: true });
    await client.publish([localTrack]);
    vMuted = !!cmd.muted; vDeaf = !!cmd.deafened;
    await localTrack.setEnabled(!vMuted);
    vStatus = 'connected';
    document.getElementById('vsub').textContent = 'Channel: ' + cmd.channel + ' • Connected';
    updateVoiceUi();
  } catch (err) {
    vStatus = 'error'; vErr = String(err && err.message ? err.message : err); updateVoiceUi();
  }
}

async function leaveAgora(notify=true){
  try { if (localTrack) { localTrack.stop(); localTrack.close(); localTrack = null; } } catch(e){}
  try { if (client) { await client.leave(); client = null; } } catch(e){}
  remoteUsers.clear(); speakingSet.clear();
  if (notify) { vStatus = 'idle'; vErr = ''; updateVoiceUi(); report(false); }
}

async function toggleMute(){
  vMuted = !vMuted;
  if (localTrack) { try { await localTrack.setEnabled(!vMuted); } catch(e){} }
  updateVoiceUi(); report(false);
}

function toggleDeafen(){
  vDeaf = !vDeaf;
  remoteUsers.forEach(u => {
    try { if (u.audioTrack) { if (vDeaf) u.audioTrack.stop(); else u.audioTrack.play(); } } catch(e){}
  });
  updateVoiceUi(); report(false);
}

player.addEventListener('play', () => { document.getElementById('adot').className='dot live'; report(false); });
player.addEventListener('pause', () => { document.getElementById('adot').className='dot'; report(false); });
player.addEventListener('ended', () => { document.getElementById('adot').className='dot'; report(true); });
player.addEventListener('error', () => { aErr = 'Could not decode or load audio stream.'; document.getElementById('aerr').textContent = aErr; report(false); });

async function poll(){
  try {
    const res = await fetch(BASE + '/state');
    const data = await res.json();
    const v = data.voice, a = data.audio;
    if (v && v.seq !== lastVSeq) {
      lastVSeq = v.seq;
      if (v.action === 'join') {
        if (vStatus !== 'connected') await joinAgora(v);
        else {
          if (v.muted !== vMuted) { vMuted = v.muted; if (localTrack) await localTrack.setEnabled(!vMuted); }
          if (v.deafened !== vDeaf) { vDeaf = v.deafened; remoteUsers.forEach(u => { if (u.audioTrack) vDeaf ? u.audioTrack.stop() : u.audioTrack.play(); }); }
          updateVoiceUi();
        }
      } else if (v.action === 'leave') {
        await leaveAgora(true);
      }
    }
    if (a && a.seq !== lastASeq) {
      lastASeq = a.seq;
      if (a.action === 'play' && a.url) {
        aErr = ''; document.getElementById('aerr').textContent = '';
        activeTrackId = a.trackId;
        document.getElementById('atitle').textContent = a.title || 'Track';
        document.getElementById('aartist').textContent = a.artist || '';
        player.src = a.url; player.volume = a.volume;
        player.play().catch(e => { aErr = 'Click Play in this window to allow browser audio.'; document.getElementById('aerr').textContent = aErr; });
      } else if (a.action === 'pause') player.pause();
      else if (a.action === 'resume') player.play().catch(()=>{});
      else if (a.action === 'stop') { player.pause(); player.src = ''; activeTrackId=''; document.getElementById('atitle').textContent='Stopped'; }
      else if (a.action === 'seek') player.currentTime = a.seekSec || 0;
      else if (a.action === 'volume') player.volume = a.volume;
    }
    await report(false);
  } catch(e){}
}
setInterval(poll, 700);
poll();
</script>
</body>
</html>"""
}
