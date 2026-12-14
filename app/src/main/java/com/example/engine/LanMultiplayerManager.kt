package com.example.engine

import android.content.Context
import android.net.wifi.WifiManager
import com.example.data.model.DimensionType
import com.example.data.model.GameMode
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LanRoomInfo(
  val hostIp: String,
  val tcpPort: Int,
  val roomName: String,
  val hostName: String,
  val seed: Long,
  val gameMode: GameMode,
  val dimension: DimensionType,
  val playerCount: Int,
  val lastSeenMs: Long = System.currentTimeMillis(),
)

data class RemoteLanPlayer(
  val id: String,
  val name: String,
  val x: Float,
  val y: Float,
  val z: Float,
  val yaw: Float,
)

data class LanWorldSnapshot(
  val hostIp: String,
  val tcpPort: Int,
  val roomName: String,
  val seed: Long,
  val gameMode: GameMode,
  val dimension: DimensionType,
  val deltaData: String,
)

enum class LanRole {
  NONE,
  HOST,
  CLIENT,
}

class LanMultiplayerManager {
  companion object {
    const val DEFAULT_TCP_PORT = 25565
    const val DISCOVERY_UDP_PORT = 25566
    private const val MAGIC = "VOXELFORGE"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _discoveredRooms = MutableStateFlow<List<LanRoomInfo>>(emptyList())
  val discoveredRooms: StateFlow<List<LanRoomInfo>> = _discoveredRooms.asStateFlow()

  private val _remotePlayers = MutableStateFlow<List<RemoteLanPlayer>>(emptyList())
  val remotePlayers: StateFlow<List<RemoteLanPlayer>> = _remotePlayers.asStateFlow()

  private val _connectedCount = MutableStateFlow(1)
  val connectedCount: StateFlow<Int> = _connectedCount.asStateFlow()

  private val _activeRole = MutableStateFlow(LanRole.NONE)
  val activeRole: StateFlow<LanRole> = _activeRole.asStateFlow()

  private val _activeHostAddress = MutableStateFlow<String?>(null)
  val activeHostAddress: StateFlow<String?> = _activeHostAddress.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private var discoveryJob: Job? = null
  private var announceJob: Job? = null
  private var serverJob: Job? = null
  private var clientJob: Job? = null

  private var serverSocket: ServerSocket? = null
  private var clientSocket: Socket? = null
  private var clientWriter: BufferedWriter? = null
  private var multicastLock: WifiManager.MulticastLock? = null

  private val clients = ConcurrentHashMap<String, ClientPeer>()
  private val remotePlayerMap = ConcurrentHashMap<String, RemoteLanPlayer>()

  private var localPlayerId: String = UUID.randomUUID().toString().take(8)
  private var localPlayerName: String = "Constructor"
  private var hostRoomName: String = "Sala LAN"
  private var hostSeed: Long = 1001L
  private var hostMode: GameMode = GameMode.SURVIVAL
  private var hostDimension: DimensionType = DimensionType.OVERWORLD
  private var hostTcpPort: Int = DEFAULT_TCP_PORT

  @Volatile private var snapshotDeltaProvider: (() -> String)? = null
  @Volatile private var onRemoteBlockListener: ((Int, Int, Int, Int, Int) -> Unit)? = null
  @Volatile private var onRemoteDimensionListener: ((DimensionType) -> Unit)? = null

  private class ClientPeer(
    val id: String,
    var name: String,
    val socket: Socket,
    val writer: BufferedWriter,
  )

  fun setWorldCallbacks(
    deltaProvider: () -> String,
    onRemoteBlock: (wx: Int, wy: Int, wz: Int, blockId: Int, meta: Int) -> Unit,
    onRemoteDimension: (DimensionType) -> Unit,
  ) {
    snapshotDeltaProvider = deltaProvider
    onRemoteBlockListener = onRemoteBlock
    onRemoteDimensionListener = onRemoteDimension
  }

  fun clearError() {
    _lastError.value = null
  }

  fun getLocalIpAddress(): String {
    return runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      val candidates = mutableListOf<Pair<Int, String>>()
      for (ni in interfaces) {
        if (!ni.isUp || ni.isLoopback) continue
        val priority = when {
          ni.name.startsWith("wlan") || ni.name.startsWith("ap") -> 0
          ni.name.startsWith("eth") -> 1
          else -> 2
        }
        for (addr in ni.inetAddresses.toList()) {
          if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
            addr.hostAddress?.let { candidates.add(priority to it) }
          }
        }
      }
      candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
  }

  private fun getBroadcastAddresses(): List<InetAddress> {
    val result = linkedSetOf<InetAddress>()
    runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      for (ni in interfaces) {
        if (!ni.isUp || ni.isLoopback) continue
        for (ia in ni.interfaceAddresses) {
          ia.broadcast?.let { result.add(it) }
        }
      }
    }
    runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
    return result.toList()
  }

  fun startDiscovery(context: Context) {
    if (discoveryJob?.isActive == true) return
    val appCtx = context.applicationContext
    discoveryJob = scope.launch {
      val roomCache = ConcurrentHashMap<String, LanRoomInfo>()
      runCatching {
        val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        multicastLock = wm?.createMulticastLock("voxelforge_lan_lock")?.apply {
          setReferenceCounted(false)
          acquire()
        }
      }

      var socket: DatagramSocket? = null
      try {
        socket = DatagramSocket(null).apply {
          reuseAddress = true
          broadcast = true
          soTimeout = 1000
          bind(InetSocketAddress(DISCOVERY_UDP_PORT))
        }
        val buf = ByteArray(1024)
        while (isActive) {
          val packet = DatagramPacket(buf, buf.size)
          try {
            socket.receive(packet)
            val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
            val senderIp = packet.address?.hostAddress ?: continue
            parseDiscoveryBeacon(msg, senderIp)?.let { info ->
              val myIp = getLocalIpAddress()
              if (info.hostIp != myIp || _activeRole.value != LanRole.HOST) {
                roomCache["${info.hostIp}:${info.tcpPort}"] = info
              }
            }
          } catch (_: SocketTimeoutException) {
            // Periodic cleanup tick
          }
          val now = System.currentTimeMillis()
          roomCache.entries.removeIf { now - it.value.lastSeenMs > 5500L }
          _discoveredRooms.value = roomCache.values.sortedBy { it.roomName }
        }
      } catch (e: Exception) {
        _lastError.value = "Descubrimiento LAN limitado: puedes conectar por IP directa."
      } finally {
        runCatching { socket?.close() }
        runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
      }
    }
  }

  fun stopDiscovery() {
    discoveryJob?.cancel()
    discoveryJob = null
    runCatching { multicastLock?.takeIf { it.isHeld }?.release() }
  }

  private fun parseDiscoveryBeacon(raw: String, senderIp: String): LanRoomInfo? {
    val parts = raw.trim().split('|')
    if (parts.size < 8 || parts[0] != MAGIC) return null
    val roomName = parts[1]
    val hostName = parts[2]
    val seed = parts[3].toLongOrNull() ?: return null
    val mode = enumValues<GameMode>().firstOrNull { it.name == parts[4] } ?: GameMode.SURVIVAL
    val dim = enumValues<DimensionType>().firstOrNull { it.name == parts[5] } ?: DimensionType.OVERWORLD
    val port = parts[6].toIntOrNull() ?: DEFAULT_TCP_PORT
    val count = parts[7].toIntOrNull() ?: 1
    return LanRoomInfo(
      hostIp = senderIp,
      tcpPort = port,
      roomName = roomName,
      hostName = hostName,
      seed = seed,
      gameMode = mode,
      dimension = dim,
      playerCount = count,
    )
  }

  fun startHost(
    roomName: String,
    hostName: String,
    seed: Long,
    gameMode: GameMode,
    dimension: DimensionType,
  ) {
    stopSession()
    localPlayerName = sanitize(hostName.ifBlank { "Anfitrión" })
    hostRoomName = sanitize(roomName.ifBlank { "Mundo LAN" })
    hostSeed = seed
    hostMode = gameMode
    hostDimension = dimension
    _activeRole.value = LanRole.HOST

    serverJob = scope.launch {
      try {
        val srv = runCatching { ServerSocket(DEFAULT_TCP_PORT) }.getOrElse { ServerSocket(0) }
        serverSocket = srv
        hostTcpPort = srv.localPort
        val localIp = getLocalIpAddress()
        _activeHostAddress.value = "$localIp:$hostTcpPort"
        _connectedCount.value = 1

        // Start UDP broadcast announcer
        announceJob = launch {
          val udp = DatagramSocket().apply { broadcast = true }
          try {
            while (isActive) {
              val payload = "$MAGIC|$hostRoomName|$localPlayerName|$hostSeed|${hostMode.name}|${hostDimension.name}|$hostTcpPort|${clients.size + 1}"
              val bytes = payload.toByteArray(Charsets.UTF_8)
              for (addr in getBroadcastAddresses()) {
                runCatching {
                  udp.send(DatagramPacket(bytes, bytes.size, addr, DISCOVERY_UDP_PORT))
                }
              }
              delay(1200L)
            }
          } finally {
            runCatching { udp.close() }
          }
        }

        // Accept TCP client sockets
        while (isActive && !srv.isClosed) {
          val sock = srv.accept()
          launch { handleAcceptedClient(sock) }
        }
      } catch (e: Exception) {
        if (isActive) {
          _lastError.value = "Error servidor LAN: ${e.localizedMessage ?: "puerto ocupado"}"
        }
      }
    }
  }

  private fun handleAcceptedClient(sock: Socket) {
    val peerId = UUID.randomUUID().toString().take(8)
    var peer: ClientPeer? = null
    try {
      sock.tcpNoDelay = true
      val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
      val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
      val hello = reader.readLine() ?: return
      val peerName = if (hello.startsWith("HELLO|")) {
        sanitize(hello.removePrefix("HELLO|")).ifBlank { "Jugador" }
      } else {
        "Jugador"
      }

      val created = ClientPeer(peerId, peerName, sock, writer)
      peer = created
      clients[peerId] = created
      _connectedCount.value = clients.size + 1

      // Send initial world snapshot
      val delta = (snapshotDeltaProvider?.invoke() ?: "").replace("\n", "").replace("\r", "")
      val initLine = "INIT|$hostRoomName|$hostSeed|${hostMode.name}|${hostDimension.name}|$delta"
      synchronized(writer) {
        writer.write(initLine)
        writer.newLine()
        writer.flush()
      }

      while (!sock.isClosed) {
        val line = reader.readLine() ?: break
        when {
          line.startsWith("BLOCK|") -> {
            val parts = line.removePrefix("BLOCK|").split(',')
            if (parts.size == 5) {
              val wx = parts[0].toIntOrNull()
              val wy = parts[1].toIntOrNull()
              val wz = parts[2].toIntOrNull()
              val id = parts[3].toIntOrNull()
              val meta = parts[4].toIntOrNull()
              if (wx != null && wy != null && wz != null && id != null && meta != null) {
                onRemoteBlockListener?.invoke(wx, wy, wz, id, meta)
                broadcastToClients(line, excludeId = peerId)
              }
            }
          }
          line.startsWith("POS|") -> {
            val parts = line.removePrefix("POS|").split('|')
            if (parts.size >= 5) {
              val x = parts[1].toFloatOrNull()
              val y = parts[2].toFloatOrNull()
              val z = parts[3].toFloatOrNull()
              val yaw = parts[4].toFloatOrNull() ?: 0f
              if (x != null && y != null && z != null) {
                remotePlayerMap[peerId] = RemoteLanPlayer(peerId, created.name, x, y, z, yaw)
                _remotePlayers.value = remotePlayerMap.values.toList()
                val relay = "POS|$peerId|${created.name}|$x|$y|$z|$yaw"
                broadcastToClients(relay, excludeId = peerId)
              }
            }
          }
        }
      }
    } catch (_: Exception) {
      // Client disconnected
    } finally {
      clients.remove(peerId)
      remotePlayerMap.remove(peerId)
      _remotePlayers.value = remotePlayerMap.values.toList()
      _connectedCount.value = clients.size + 1
      if (peer != null) {
        broadcastToClients("LEFT|$peerId", excludeId = peerId)
      }
      runCatching { sock.close() }
    }
  }

  fun connectToHost(
    hostIp: String,
    port: Int = DEFAULT_TCP_PORT,
    playerName: String,
    onConnected: (LanWorldSnapshot) -> Unit,
    onError: (String) -> Unit,
  ) {
    stopSession()
    localPlayerName = sanitize(playerName.ifBlank { "Invitado" })
    _activeRole.value = LanRole.CLIENT

    clientJob = scope.launch {
      try {
        val sock = Socket()
        sock.connect(InetSocketAddress(hostIp.trim(), port), 5000)
        sock.tcpNoDelay = true
        clientSocket = sock
        val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
        val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
        clientWriter = writer
        _activeHostAddress.value = "${hostIp.trim()}:$port"

        synchronized(writer) {
          writer.write("HELLO|$localPlayerName")
          writer.newLine()
          writer.flush()
        }

        val initLine = reader.readLine()
        if (initLine == null || !initLine.startsWith("INIT|")) {
          throw IllegalStateException("Respuesta inválida del anfitrión LAN.")
        }
        val parts = initLine.split('|', limit = 6)
        if (parts.size < 6) {
          throw IllegalStateException("Datos iniciales incompletos del servidor.")
        }
        val snapshot = LanWorldSnapshot(
          hostIp = hostIp.trim(),
          tcpPort = port,
          roomName = parts[1],
          seed = parts[2].toLongOrNull() ?: 1001L,
          gameMode = enumValues<GameMode>().firstOrNull { it.name == parts[3] } ?: GameMode.SURVIVAL,
          dimension = enumValues<DimensionType>().firstOrNull { it.name == parts[4] } ?: DimensionType.OVERWORLD,
          deltaData = parts[5],
        )
        _connectedCount.value = 2
        launch(Dispatchers.Main) { onConnected(snapshot) }

        while (isActive && !sock.isClosed) {
          val line = reader.readLine() ?: break
          when {
            line.startsWith("BLOCK|") -> {
              val bParts = line.removePrefix("BLOCK|").split(',')
              if (bParts.size == 5) {
                val wx = bParts[0].toIntOrNull()
                val wy = bParts[1].toIntOrNull()
                val wz = bParts[2].toIntOrNull()
                val id = bParts[3].toIntOrNull()
                val meta = bParts[4].toIntOrNull()
                if (wx != null && wy != null && wz != null && id != null && meta != null) {
                  onRemoteBlockListener?.invoke(wx, wy, wz, id, meta)
                }
              }
            }
            line.startsWith("POS|") -> {
              val pParts = line.removePrefix("POS|").split('|')
              if (pParts.size >= 7) {
                val pid = pParts[1]
                val pname = pParts[2]
                val x = pParts[3].toFloatOrNull()
                val y = pParts[4].toFloatOrNull()
                val z = pParts[5].toFloatOrNull()
                val yaw = pParts[6].toFloatOrNull() ?: 0f
                if (x != null && y != null && z != null) {
                  remotePlayerMap[pid] = RemoteLanPlayer(pid, pname, x, y, z, yaw)
                  _remotePlayers.value = remotePlayerMap.values.toList()
                  _connectedCount.value = remotePlayerMap.size + 1
                }
              }
            }
            line.startsWith("LEFT|") -> {
              val pid = line.removePrefix("LEFT|")
              remotePlayerMap.remove(pid)
              _remotePlayers.value = remotePlayerMap.values.toList()
              _connectedCount.value = remotePlayerMap.size + 1
            }
            line.startsWith("DIM|") -> {
              val dimName = line.removePrefix("DIM|")
              enumValues<DimensionType>().firstOrNull { it.name == dimName }?.let { dim ->
                onRemoteDimensionListener?.invoke(dim)
              }
            }
          }
        }
      } catch (e: Exception) {
        if (isActive) {
          val msg = "No se pudo conectar a $hostIp:$port (${e.localizedMessage ?: "sin respuesta"})"
          _lastError.value = msg
          launch(Dispatchers.Main) { onError(msg) }
        }
      } finally {
        remotePlayerMap.clear()
        _remotePlayers.value = emptyList()
      }
    }
  }

  fun sendBlockChange(wx: Int, wy: Int, wz: Int, blockId: Int, meta: Int) {
    val line = "BLOCK|$wx,$wy,$wz,$blockId,$meta"
    when (_activeRole.value) {
      LanRole.HOST -> broadcastToClients(line)
      LanRole.CLIENT -> sendToHost(line)
      LanRole.NONE -> Unit
    }
  }

  fun sendPlayerPosition(x: Float, y: Float, z: Float, yaw: Float) {
    when (_activeRole.value) {
      LanRole.HOST -> {
        val line = "POS|host|$localPlayerName|$x|$y|$z|$yaw"
        broadcastToClients(line)
      }
      LanRole.CLIENT -> {
        val line = "POS|$localPlayerId|$x|$y|$z|$yaw"
        sendToHost(line)
      }
      LanRole.NONE -> Unit
    }
  }

  fun sendDimensionChange(dimension: DimensionType) {
    if (_activeRole.value == LanRole.HOST) {
      hostDimension = dimension
      broadcastToClients("DIM|${dimension.name}")
    }
  }

  private fun broadcastToClients(line: String, excludeId: String? = null) {
    scope.launch {
      clients.forEach { (id, peer) ->
        if (id != excludeId) {
          runCatching {
            synchronized(peer.writer) {
              peer.writer.write(line)
              peer.writer.newLine()
              peer.writer.flush()
            }
          }
        }
      }
    }
  }

  private fun sendToHost(line: String) {
    val writer = clientWriter ?: return
    scope.launch {
      runCatching {
        synchronized(writer) {
          writer.write(line)
          writer.newLine()
          writer.flush()
        }
      }
    }
  }

  fun stopSession() {
    announceJob?.cancel()
    announceJob = null
    serverJob?.cancel()
    serverJob = null
    clientJob?.cancel()
    clientJob = null

    clients.values.forEach { runCatching { it.socket.close() } }
    clients.clear()
    remotePlayerMap.clear()
    _remotePlayers.value = emptyList()
    _connectedCount.value = 1

    runCatching { serverSocket?.close() }
    serverSocket = null
    runCatching { clientSocket?.close() }
    clientSocket = null
    clientWriter = null

    snapshotDeltaProvider = null
    onRemoteBlockListener = null
    onRemoteDimensionListener = null
    _activeRole.value = LanRole.NONE
    _activeHostAddress.value = null
  }

  private fun sanitize(input: String): String =
    input.replace("|", " ").replace("\n", " ").replace("\r", " ").trim().take(28)
}
