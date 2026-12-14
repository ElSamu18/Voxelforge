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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.CommunityPack
import com.example.data.model.DifficultyLevel
import com.example.data.model.EditionType
import com.example.data.model.GameMode
import com.example.data.model.MultiplayerRoom
import com.example.data.model.PackCategory
import com.example.data.model.RoomType
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.auth.signOut
import kotlin.math.roundToInt

private enum class MenuTab(val title: String, val icon: ImageVector) {
  WORLDS("Mundos", Icons.Default.Public),
  MULTIPLAYER("Multijugador", Icons.Default.Group),
  COMMUNITY("Comunidad", Icons.Default.Storefront),
  ENGINE("Motor", Icons.Default.Settings),
}

@Composable
fun MainMenuScreen(
  viewModel: MenuViewModel,
  playerDisplayName: String,
  onLaunchWorld: (SavedWorld, UserProfile?) -> Unit,
  onLaunchMultiplayer: (MultiplayerRoom, UserProfile?) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
  val worldsState by viewModel.worlds.collectAsStateWithLifecycle()
  val publicRoomsState by viewModel.publicRooms.collectAsStateWithLifecycle()
  val joinedRoomsState by viewModel.joinedRooms.collectAsStateWithLifecycle()
  val packsState by viewModel.communityPacks.collectAsStateWithLifecycle()
  val actionMsg by viewModel.actionMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(actionMsg) {
    actionMsg?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearMessage()
    }
  }

  var activeTab by remember { mutableStateOf(MenuTab.WORLDS) }
  var showCreateWorldDialog by remember { mutableStateOf(false) }
  var showCreateRoomDialog by remember { mutableStateOf(false) }
  var showPublishPackDialog by remember { mutableStateOf(false) }

  val profile = (profileState as? UiState.Success)?.data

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
          MenuTab.MULTIPLAYER -> ExtendedFloatingActionButton(
            onClick = { showCreateRoomDialog = true },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text("Crear Sala") },
            modifier = Modifier.testTag("create_room_fab"),
          )
          MenuTab.COMMUNITY -> ExtendedFloatingActionButton(
            onClick = { showPublishPackDialog = true },
            icon = { Icon(Icons.Default.Build, contentDescription = null) },
            text = { Text("Publicar") },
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
                playerDisplayName = profile?.displayName ?: playerDisplayName,
                edition = profile?.editionEnum() ?: EditionType.MOBILE_BEDROCK,
                onPlay = { world -> onLaunchWorld(world, profile) },
                onDelete = { worldId -> viewModel.deleteWorld(worldId) },
                onCreateNew = { showCreateWorldDialog = true },
              )
              MenuTab.MULTIPLAYER -> MultiplayerTabContent(
                publicRoomsState = publicRoomsState,
                joinedRoomsState = joinedRoomsState,
                onJoinAndPlay = { room ->
                  viewModel.joinMultiplayerRoom(room) { joined ->
                    onLaunchMultiplayer(joined, profile)
                  }
                },
                onDeleteRoom = { roomId -> viewModel.deleteRoom(roomId) },
                onCreateRoom = { showCreateRoomDialog = true },
              )
              MenuTab.COMMUNITY -> CommunityTabContent(
                packsState = packsState,
                onDownloadAndPlay = { pack ->
                  viewModel.downloadCommunityPack(pack) { world ->
                    onLaunchWorld(world, profile)
                  }
                },
                onPublish = { showPublishPackDialog = true },
              )
              MenuTab.ENGINE -> EngineSettingsTabContent(
                profile = profile,
                onSaveSettings = { edition, dist, threads, pack ->
                  viewModel.updateEngineSettings(edition, dist, threads, pack)
                },
                onSignOut = { signOut(credentialManager, scope) },
              )
            }
          }
        }
      }
    }
  }

  if (showCreateWorldDialog) {
    CreateWorldDialog(
      onDismiss = { showCreateWorldDialog = false },
      onCreate = { name, seed, mode, diff ->
        showCreateWorldDialog = false
        viewModel.createWorld(name, seed, mode, diff) { created ->
          onLaunchWorld(created, profile)
        }
      },
    )
  }

  if (showCreateRoomDialog) {
    CreateRoomDialog(
      onDismiss = { showCreateRoomDialog = false },
      onCreate = { roomName, roomType, mode, seed ->
        showCreateRoomDialog = false
        viewModel.createMultiplayerRoom(
          roomName = roomName,
          hostName = profile?.displayName ?: playerDisplayName,
          roomType = roomType,
          gameMode = mode,
          seedInput = seed,
        ) { joined ->
          onLaunchMultiplayer(joined, profile)
        }
      },
    )
  }

  if (showPublishPackDialog) {
    PublishPackDialog(
      onDismiss = { showPublishPackDialog = false },
      onPublish = { title, category, desc, seed ->
        showPublishPackDialog = false
        viewModel.publishCommunityPack(
          authorName = profile?.displayName ?: playerDisplayName,
          title = title,
          category = category,
          description = desc,
          seed = seed,
          blueprintDelta = "8,20,8,42,1;9,20,8,38,15;10,20,8,46,15",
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
              text = "${edition.label} · Biomas, Dimensiones y Circuitos",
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
                  "Genera tu primer mundo procedural con aldeas, cuevas, portales y automatización.",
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
            WorldCard(world = world, onPlay = { onPlay(world) }, onDelete = { onDelete(world.id) })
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
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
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
      Button(
        onClick = onPlay,
        modifier = Modifier.testTag("play_world_${world.id}"),
      ) {
        Icon(
          if (world.hardcoreLocked) Icons.Default.Visibility else Icons.Default.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(if (world.hardcoreLocked) "Observar" else "Jugar")
      }
    }
  }
}

@Composable
private fun MultiplayerTabContent(
  publicRoomsState: UiState<List<MultiplayerRoom>>,
  joinedRoomsState: UiState<List<MultiplayerRoom>>,
  onJoinAndPlay: (MultiplayerRoom) -> Unit,
  onDeleteRoom: (String) -> Unit,
  onCreateRoom: () -> Unit,
) {
  val joined = (joinedRoomsState as? UiState.Success)?.data.orEmpty()
  val publicRooms = (publicRoomsState as? UiState.Success)?.data.orEmpty()
  val merged = (joined + publicRooms).distinctBy { it.id }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Servidores, Reinos Privados y LAN", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Construye en solitario o sincroniza bloques en tiempo real con otros jugadores.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (merged.isEmpty()) {
      item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
          Column(modifier = Modifier.padding(20.dp)) {
            Text("No hay salas activas ahora mismo", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("Crea un Servidor Público, un Reino Privado por código o una sala de Red Local.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            Button(onClick = onCreateRoom) { Text("Crear Sala Multijugador") }
          }
        }
      }
    } else {
      items(merged, key = { it.id }) { room ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(room.roomName, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "${room.roomTypeEnum().label} · ${room.gameModeEnum().label} · Anfitrión: ${room.hostName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
              )
              Text(
                text = "Código: ${room.inviteCode} · Jugadores: ${room.memberUids.size}/${room.maxPlayers}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (room.memberUids.size <= 1) {
              IconButton(onClick = { onDeleteRoom(room.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Cerrar sala")
              }
            }
            Button(onClick = { onJoinAndPlay(room) }) {
              Text("Entrar")
            }
          }
        }
      }
    }
    item { Spacer(Modifier.height(72.dp)) }
  }
}

@Composable
private fun CommunityTabContent(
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
      Text("Tienda Oficial y Comunitaria", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Mapas personalizados, paquetes de texturas y circuitos compartidos por creadores.",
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
            Text("Sé el primero en publicar en esta categoría", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onPublish) { Text("Publicar Creación") }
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
              Text("Descargas: ${pack.downloads}", style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onDownloadAndPlay(pack) }) {
              Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Instalar")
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
  onSaveSettings: (EditionType, Int, Int, TexturePackType) -> Unit,
  onSignOut: () -> Unit,
) {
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
    Text("Edición, Rendimiento y Texturas", style = MaterialTheme.typography.headlineMedium)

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
          text = "Estadísticas globales: ${profile?.totalBlocksPlaced ?: 0} bloques colocados · ${profile?.totalMobsDefeated ?: 0} criaturas derrotadas",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    Button(
      onClick = { onSaveSettings(edition, renderDistance, parallelThreads, texturePack) },
      modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
      Text("Guardar Configuración del Motor")
    }

    OutlinedButton(
      onClick = onSignOut,
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button"),
    ) {
      Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
      Spacer(Modifier.width(8.dp))
      Text("Cerrar Sesión")
    }
    Spacer(Modifier.height(32.dp))
  }
}

@Composable
private fun CreateWorldDialog(
  onDismiss: () -> Unit,
  onCreate: (String, String, GameMode, DifficultyLevel) -> Unit,
) {
  var name by remember { mutableStateOf("Reino Procedural") }
  var seed by remember { mutableStateOf("") }
  var mode by remember { mutableStateOf(GameMode.SURVIVAL) }
  var diff by remember { mutableStateOf(DifficultyLevel.NORMAL) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nuevo Mundo Procedural") },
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
      Button(onClick = { onCreate(name, seed, mode, diff) }) { Text("Generar Mundo") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun CreateRoomDialog(
  onDismiss: () -> Unit,
  onCreate: (String, RoomType, GameMode, String) -> Unit,
) {
  var roomName by remember { mutableStateOf("Servidor Esmeralda") }
  var roomType by remember { mutableStateOf(RoomType.PUBLIC_SERVER) }
  var gameMode by remember { mutableStateOf(GameMode.SURVIVAL) }
  var seed by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Crear Sala Multijugador") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = roomName,
          onValueChange = { if (it.length <= 60) roomName = it },
          label = { Text("Nombre de la sala") },
          singleLine = true,
        )
        Text("Tipo de Sala", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(RoomType.entries) { rt ->
            FilterChip(selected = roomType == rt, onClick = { roomType = rt }, label = { Text(rt.label) })
          }
        }
        Text("Modo", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(listOf(GameMode.SURVIVAL, GameMode.CREATIVE, GameMode.ADVENTURE)) { gm ->
            FilterChip(selected = gameMode == gm, onClick = { gameMode = gm }, label = { Text(gm.label) })
          }
        }
        OutlinedTextField(
          value = seed,
          onValueChange = { seed = it.filter { c -> c.isDigit() } },
          label = { Text("Semilla (opcional)") },
          singleLine = true,
        )
      }
    },
    confirmButton = {
      Button(onClick = { onCreate(roomName, roomType, gameMode, seed) }) { Text("Abrir Sala") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}

@Composable
private fun PublishPackDialog(
  onDismiss: () -> Unit,
  onPublish: (String, PackCategory, String, Long) -> Unit,
) {
  var title by remember { mutableStateOf("Granja Automática Pro") }
  var category by remember { mutableStateOf(PackCategory.REDSTONE_MOD) }
  var desc by remember { mutableStateOf("Sistema con pistones, observadores, tolvas y vagonetas.") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Publicar en la Comunidad") },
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
      Button(onClick = { onPublish(title, category, desc, 2026L) }) { Text("Publicar") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    },
  )
}
