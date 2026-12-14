package com.example.ui.menu

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CommunityPack
import com.example.data.model.DifficultyLevel
import com.example.data.model.EditionType
import com.example.data.model.GameMode
import com.example.data.model.PackCategory
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.engine.LanMultiplayerManager
import com.example.engine.LanRoomInfo
import com.example.engine.LanWorldSnapshot
import kotlin.math.roundToInt

private enum class MenuTab(val title: String, val icon: ImageVector) {
  WORLDS("Mundos", Icons.Default.Public),
  LAN("Red LAN", Icons.Default.Lan),
  WORKSHOP("Taller", Icons.Default.Storefront),
  ENGINE("Motor", Icons.Default.Settings),
}

@Composable
fun MainMenuScreen(
  viewModel: MenuViewModel,
  onLaunchWorld: (world: SavedWorld, asLanHost: Boolean, profile: UserProfile?) -> Unit,
  onJoinLanWorld: (snapshot: LanWorldSnapshot, profile: UserProfile?) -> Unit,
) {
  val context = LocalContext.current

  val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
  val worldsState by viewModel.worlds.collectAsStateWithLifecycle()
  val discoveredRooms by viewModel.discoveredLanRooms.collectAsStateWithLifecycle()
  val localIp by viewModel.localIp.collectAsStateWithLifecycle()
  val packsState by viewModel.communityPacks.collectAsStateWithLifecycle()
  val actionMsg by viewModel.actionMessage.collectAsStateWithLifecycle()
  val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

  DisposableEffect(Unit) {
    viewModel.startLanDiscovery(context)
    onDispose { viewModel.stopLanDiscovery() }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(actionMsg) {
    actionMsg?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearMessage()
    }
  }

  var activeTab by remember { mutableStateOf(MenuTab.WORLDS) }
  var showCreateWorldDialog by remember { mutableStateOf(false) }
  var showHostLanDialog by remember { mutableStateOf(false) }
  var showSavePackDialog by remember { mutableStateOf(false) }

  val profile = (profileState as? UiState.Success)?.data
  val playerDisplayName = profile?.displayName ?: "Constructor"
  val worlds = (worldsState as? UiState.Success)?.data.orEmpty()

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 700.dp

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            MenuTab.entries.forEach { tab ->
              NavigationBarItem(
                selected = activeTab == tab,
                onClick = { activeTab = tab },
                icon = { Icon(tab.icon, contentDescription = tab.title) },
                label = { Text(tab.title) },
                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
              )
            }
          }
        }
      },
      floatingActionButton = {
        when (activeTab) {
          MenuTab.WORLDS -> ExtendedFloatingActionButton(
            onClick = { showCreateWorldDialog = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Nuevo Mundo") },
            modifier = Modifier.testTag("create_world_fab"),
          )
          MenuTab.LAN -> ExtendedFloatingActionButton(
            onClick = { showHostLanDialog = true },
            icon = { Icon(Icons.Default.Wifi, contentDescription = null) },
            text = { Text("Abrir LAN") },
            modifier = Modifier.testTag("host_lan_fab"),
          )
          MenuTab.WORKSHOP -> ExtendedFloatingActionButton(
            onClick = { showSavePackDialog = true },
            icon = { Icon(Icons.Default.Build, contentDescription = null) },
            text = { Text("Nueva Plantilla") },
            modifier = Modifier.testTag("publish_pack_fab"),
          )
          MenuTab.ENGINE -> Unit
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(modifier = Modifier.fillMaxHeight()) {
            Spacer(Modifier.height(12.dp))
            MenuTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = activeTab == tab,
                onClick = { activeTab = tab },
                icon = { Icon(tab.icon, contentDescription = tab.title) },
                label = { Text(tab.title) },
              )
            }
          }
        }

        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 760.dp),
          ) {
            when (activeTab) {
              MenuTab.WORLDS -> WorldsTabContent(
                worldsState = worldsState,
                playerDisplayName = playerDisplayName,
                edition = profile?.editionEnum() ?: EditionType.MOBILE_BEDROCK,
                onPlay = { world -> onLaunchWorld(world, false, profile) },
                onHostLan = { world -> onLaunchWorld(world, true, profile) },
                onDelete = { worldId -> viewModel.deleteWorld(worldId) },
                onCreateNew = { showCreateWorldDialog = true },
              )
              MenuTab.LAN -> LanMultiplayerTabContent(
                localIp = localIp,
                discoveredRooms = discoveredRooms,
                isBusy = isBusy,
                onRefreshIp = { viewModel.refreshLocalIp() },
                onOpenHostDialog = { showHostLanDialog = true },
                onJoinRoom = { room ->
                  viewModel.connectToLanHost(room.hostIp, room.tcpPort, playerDisplayName) { snap ->
                    onJoinLanWorld(snap, profile)
                  }
                },
                onConnectDirect = { ip, port ->
                  viewModel.connectToLanHost(ip, port, playerDisplayName) { snap ->
                    onJoinLanWorld(snap, profile)
                  }
                },
              )
              MenuTab.WORKSHOP -> WorkshopTabContent(
                packsState = packsState,
                onDownloadAndPlay = { pack ->
                  viewModel.installCommunityPack(pack) { world ->
                    onLaunchWorld(world, false, profile)
                  }
                },
                onPublish = { showSavePackDialog = true },
              )
              MenuTab.ENGINE -> EngineSettingsTabContent(
                profile = profile,
                onSaveSettings = { name, edition, dist, threads, pack ->
                  viewModel.updateEngineSettings(name, edition, dist, threads, pack)
                },
              )
            }
          }
        }
      }
    }
  }

  if (showCreateWorldDialog) {
    CreateWorldDialog(
      title = "Nuevo Mundo Procedural",
      confirmLabel = "Generar Mundo",
      onDismiss = { showCreateWorldDialog = false },
      onCreate = { name, seed, mode, diff ->
        showCreateWorldDialog = false
        viewModel.createWorld(name, seed, mode, diff) { created ->
          onLaunchWorld(created, false, profile)
        }
      },
    )
  }

  if (showHostLanDialog) {
    HostLanDialog(
      existingWorlds = worlds,
      onDismiss = { showHostLanDialog = false },
      onHostExisting = { world ->
        showHostLanDialog = false
        onLaunchWorld(world, true, profile)
      },
      onCreateAndHost = { name, seed, mode, diff ->
        showHostLanDialog = false
        viewModel.createWorld(name, seed, mode, diff) { created ->
          onLaunchWorld(created, true, profile)
        }
      },
    )
  }

  if (showSavePackDialog) {
    SaveBlueprintDialog(
      onDismiss = { showSavePackDialog = false },
      onPublish = { title, category, desc, seed ->
        showSavePackDialog = false
        viewModel.saveLocalBlueprint(
          authorName = playerDisplayName,
          title = title,
          category = category,
          description = desc,
          seed = seed,
          blueprintDelta = "8,22,8,42,1;9,22,8,38,15;10,22,8,46,15",
        )
      },
    )
  }
}

@Composable
private fun WorldsTabContent(
  worldsState: UiState<List<SavedWorld>>,
  playerDisplayName: String,
  edition: EditionType,
  onPlay: (SavedWorld) -> Unit,
  onHostLan: (SavedWorld) -> Unit,
  onDelete: (String) -> Unit,
  onCreateNew: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Box(modifier = Modifier.fillMaxWidth().height(165.dp)) {
          Image(
            painter = painterResource(id = R.drawable.img_world_banner),
            contentDescription = "Banner de mundo procedural",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color(0xCC0D141C))
                )
              )
          )
          Column(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(16.dp),
          ) {
            Text(
              text = "Hola, $playerDisplayName",
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
            )
            Text(
              text = "${edition.label} · Guardado Local + Red LAN",
              style = MaterialTheme.typography.bodyMedium,
              color = Color(0xFFCBD5E1),
            )
          }
        }
      }
    }

    when (worldsState) {
      is UiState.Loading -> item {
        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      is UiState.Error -> item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
          Text(worldsState.message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
        }
      }
      is UiState.Success -> {
        if (worldsState.data.isEmpty()) {
          item {
            Card(
              modifier = Modifier.fillMaxWidth(),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
              Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text("Aún no tienes mundos", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Genera tu primer mundo procedural en este dispositivo con biomas, aldeas, portales y circuitos.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onCreateNew) {
                  Text("Crear Primer Mundo")
                }
              }
            }
          }
        } else {
          items(worldsState.data, key = { it.id }) { world ->
            WorldCard(
              world = world,
              onPlay = { onPlay(world) },
              onHostLan = { onHostLan(world) },
              onDelete = { onDelete(world.id) },
            )
          }
        }
      }
    }
    item { Spacer(Modifier.height(72.dp)) }
  }
}

@Composable
private fun WorldCard(
  world: SavedWorld,
  onPlay: () -> Unit,
  onHostLan: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(world.name, style = MaterialTheme.typography.titleMedium)
            if (world.hardcoreLocked) {
              Spacer(Modifier.width(8.dp))
              Icon(Icons.Default.Lock, contentDescription = "Bloqueado", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
            }
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = "${world.gameModeEnum().label} · ${world.difficultyEnum().label} · ${world.dimensionEnum().label}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = if (world.hardcoreLocked) "Extremo finalizado (solo Espectador)" else "Semilla: ${world.seed} · ♥ ${world.health}/20",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onDelete) {
          Icon(Icons.Default.Delete, contentDescription = "Eliminar mundo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = onHostLan,
          modifier = Modifier.weight(1f).testTag("lan_world_${world.id}"),
        ) {
          Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Abrir LAN")
        }
        Button(
          onClick = onPlay,
          modifier = Modifier.weight(1f).testTag("play_world_${world.id}"),
        ) {
          Icon(
            if (world.hardcoreLocked) Icons.Default.Visibility else Icons.Default.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(if (world.hardcoreLocked) "Observar" else "Jugar")
        }
      }
    }
  }
}

@Composable
private fun LanMultiplayerTabContent(
  localIp: String,
  discoveredRooms: List<LanRoomInfo>,
  isBusy: Boolean,
  onRefreshIp: () -> Unit,
  onOpenHostDialog: () -> Unit,
  onJoinRoom: (LanRoomInfo) -> Unit,
  onConnectDirect: (ip: String, port: Int) -> Unit,
) {
  var directIp by remember { mutableStateOf("") }
  var directPort by remember { mutableStateOf(LanMultiplayerManager.DEFAULT_TCP_PORT.toString()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Multijugador en Red Local (LAN)", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Juega sin cuentas ni servidores externos: conéctate al mismo Wi-Fi o zona Wi-Fi móvil.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Tu IP local en esta red", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "$localIp:${LanMultiplayerManager.DEFAULT_TCP_PORT}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(onClick = onRefreshIp) {
              Icon(Icons.Default.Refresh, contentDescription = "Actualizar IP")
            }
          }
          Button(
            onClick = onOpenHostDialog,
            modifier = Modifier.fillMaxWidth().testTag("open_lan_host_button"),
          ) {
            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Abrir Partida LAN como Anfitrión")
          }
        }
      }
    }

    item {
      Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Conectar por IP directa", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = directIp,
              onValueChange = { directIp = it.trim() },
              label = { Text("IP del anfitrión (ej. 192.168.1.25)") },
              singleLine = true,
              modifier = Modifier.weight(2f).testTag("direct_ip_input"),
            )
            OutlinedTextField(
              value = directPort,
              onValueChange = { directPort = it.filter { c -> c.isDigit() }.take(5) },
              label = { Text("Puerto") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          Button(
            onClick = {
              val p = directPort.toIntOrNull() ?: LanMultiplayerManager.DEFAULT_TCP_PORT
              onConnectDirect(directIp, p)
            },
            enabled = !isBusy && directIp.isNotBlank(),
            modifier = Modifier.fillMaxWidth().testTag("connect_direct_ip_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(8.dp))
              Text("Conectando…")
            } else {
              Text("Conectar a Partida LAN")
            }
          }
        }
      }
    }

    item {
      Text("Partidas detectadas automáticamente", style = MaterialTheme.typography.titleMedium)
    }

    if (discoveredRooms.isEmpty()) {
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Buscando anfitriones en tu red Wi-Fi…", style = MaterialTheme.typography.titleMedium)
            Text(
              "Cuando otro dispositivo abra un mundo en LAN en la misma red, aparecerá aquí al instante. Si usas hotspot móvil, puedes escribir su IP arriba.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(discoveredRooms, key = { "${it.hostIp}:${it.tcpPort}" }) { room ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(room.roomName, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Anfitrión: ${room.hostName} · ${room.gameMode.label} · ${room.dimension.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
              )
              Text(
                text = "${room.hostIp}:${room.tcpPort} · Jugadores: ${room.playerCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              onClick = { onJoinRoom(room) },
              enabled = !isBusy,
            ) {
              Text("Unirse")
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(72.dp)) }
  }
}

@Composable
private fun WorkshopTabContent(
  packsState: UiState<List<CommunityPack>>,
  onDownloadAndPlay: (CommunityPack) -> Unit,
  onPublish: () -> Unit,
) {
  var selectedCategory by remember { mutableStateOf<PackCategory?>(null) }
  val packs = (packsState as? UiState.Success)?.data.orEmpty()
    .filter { selectedCategory == null || it.categoryEnum() == selectedCategory }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Taller de Plantillas y Mapas", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Mapas iniciales, granjas con circuitos lógicos y escenarios guardados en tu dispositivo.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("Todo") },
          )
        }
        items(PackCategory.entries) { cat ->
          FilterChip(
            selected = selectedCategory == cat,
            onClick = { selectedCategory = cat },
            label = { Text(cat.label) },
          )
        }
      }
    }

    if (packs.isEmpty()) {
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
          Column(modifier = Modifier.padding(20.dp)) {
            Text("No hay plantillas en esta categoría", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onPublish) { Text("Crear Plantilla") }
          }
        }
      }
    } else {
      items(packs, key = { it.id }) { pack ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(pack.title, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "${pack.categoryEnum().label} · por ${pack.authorName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
              )
              Text(pack.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text("Usos: ${pack.downloads}", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onDownloadAndPlay(pack) }) {
              Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Crear Mundo")
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(72.dp)) }
  }
}

@Composable
private fun EngineSettingsTabContent(
  profile: UserProfile?,
  onSaveSettings: (String, EditionType, Int, Int, TexturePackType) -> Unit,
) {
  var displayName by remember(profile) { mutableStateOf(profile?.displayName ?: "Constructor") }
  var edition by remember(profile) { mutableStateOf(profile?.editionEnum() ?: EditionType.MOBILE_BEDROCK) }
  var renderDistance by remember(profile) { mutableIntStateOf((profile?.renderDistance ?: 4L).toInt().coerceIn(2, 6)) }
  var parallelThreads by remember(profile) { mutableIntStateOf((profile?.parallelThreads ?: 2L).toInt().coerceIn(1, 4)) }
  var texturePack by remember(profile) { mutableStateOf(profile?.texturePackEnum() ?: TexturePackType.CLASSIC) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Perfil Local, Edición y Texturas", style = MaterialTheme.typography.headlineMedium)

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Nombre visible en LAN", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
          value = displayName,
          onValueChange = { if (it.length <= 24) displayName = it },
          label = { Text("Nombre de jugador") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("player_name_input"),
        )
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Versión del Motor (Paridad Multiplataforma / PC)", style = MaterialTheme.typography.titleMedium)
        EditionType.entries.forEach { ed ->
          FilterChip(
            selected = edition == ed,
            onClick = { edition = ed },
            label = { Text("${ed.label}: ${ed.subtitle}") },
          )
        }
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
      Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Paquete de Texturas", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(TexturePackType.entries) { pk ->
            FilterChip(
              selected = texturePack == pk,
              onClick = { texturePack = pk },
              label = { Text(pk.label) },
            )
          }
        }
        Text(texturePack.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
      Column(modifier = Modifier.padding(16.dp)) {
        Text("Distancia de Renderizado LOD: $renderDistance chunks", style = MaterialTheme.typography.titleMedium)
        Slider(
          value = renderDistance.toFloat(),
          onValueChange = { renderDistance = it.roundToInt().coerceIn(2, 6) },
          valueRange = 2f..6f,
          steps = 3,
        )
        Spacer(Modifier.height(8.dp))
        Text("Hilos de Generación Paralela: $parallelThreads", style = MaterialTheme.typography.titleMedium)
        Slider(
          value = parallelThreads.toFloat(),
          onValueChange = { parallelThreads = it.roundToInt().coerceIn(1, 4) },
          valueRange = 1f..4f,
          steps = 2,
        )
        Spacer(Modifier.height(8.dp))
        Text(
          text = "Estadísticas en este dispositivo: ${profile?.totalBlocksPlaced ?: 0} bloques colocados · ${profile?.totalMobsDefeated ?: 0} criaturas derrotadas",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    Button(
      onClick = { onSaveSettings(displayName, edition, renderDistance, parallelThreads, texturePack) },
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_engine_settings_button"),
    ) {
      Text("Guardar Configuración Local")
    }
    Spacer(Modifier.height(32.dp))
  }
}

@Composable
private fun CreateWorldDialog(
  title: String,
  confirmLabel: String,
  onDismiss: () -> Unit,
  onCreate: (String, String, GameMode, DifficultyLevel) -> Unit,
) {
  var name by remember { mutableStateOf("Reino Procedural") }
  var seed by remember { mutableStateOf("") }
  var mode by remember { mutableStateOf(GameMode.SURVIVAL) }
  var diff by remember { mutableStateOf(DifficultyLevel.NORMAL) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
          value = name,
          onValueChange = { if (it.length <= 50) name = it },
          label = { Text("Nombre del mundo") },
          singleLine = true,
        )
        OutlinedTextField(
          value = seed,
          onValueChange = { if (it.length <= 12) seed = it.filter { c -> c.isDigit() } },
          label = { Text("Semilla (opcional)") },
          singleLine = true,
        )
        Text("Modo de Juego", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(GameMode.entries) { m ->
            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
          }
        }
        Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Dificultad", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(DifficultyLevel.entries) { d ->
            FilterChip(selected = diff == d, onClick = { diff = d }, label = { Text(d.label) })
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onCreate(name, seed, mode, diff) }) { Text(confirmLabel) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun HostLanDialog(
  existingWorlds: List<SavedWorld>,
  onDismiss: () -> Unit,
  onHostExisting: (SavedWorld) -> Unit,
  onCreateAndHost: (String, String, GameMode, DifficultyLevel) -> Unit,
) {
  var showNewForm by remember(existingWorlds) { mutableStateOf(existingWorlds.isEmpty()) }

  if (showNewForm) {
    CreateWorldDialog(
      title = "Nueva Partida LAN",
      confirmLabel = "Crear y Abrir LAN",
      onDismiss = onDismiss,
      onCreate = onCreateAndHost,
    )
    return
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Elegir Mundo para Red LAN") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        Text(
          "Selecciona uno de tus mundos guardados para compartirlo con otros dispositivos en tu Wi-Fi:",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        existingWorlds.forEach { world ->
          OutlinedButton(
            onClick = { onHostExisting(world) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("${world.name} (${world.gameModeEnum().label})")
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { showNewForm = true }) { Text("Nuevo Mundo LAN") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun SaveBlueprintDialog(
  onDismiss: () -> Unit,
  onPublish: (String, PackCategory, String, Long) -> Unit,
) {
  var title by remember { mutableStateOf("Granja Automática Pro") }
  var category by remember { mutableStateOf(PackCategory.REDSTONE_MOD) }
  var desc by remember { mutableStateOf("Sistema con pistones, observadores, tolvas y vagonetas.") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Guardar Plantilla Local") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { if (it.length <= 60) title = it },
          label = { Text("Título") },
          singleLine = true,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(PackCategory.entries) { cat ->
            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.label) })
          }
        }
        OutlinedTextField(
          value = desc,
          onValueChange = { if (it.length <= 300) desc = it },
          label = { Text("Descripción") },
          minLines = 2,
        )
      }
    },
    confirmButton = {
      Button(onClick = { onPublish(title, category, desc, 2026L) }) { Text("Guardar") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}
