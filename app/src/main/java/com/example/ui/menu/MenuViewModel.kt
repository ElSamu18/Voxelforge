package com.example.ui.menu

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalVoxelRepository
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MenuViewModel(
  private val repository: LocalVoxelRepository,
  val lanManager: LanMultiplayerManager,
) : ViewModel() {

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _localIp = MutableStateFlow(lanManager.getLocalIpAddress())
  val localIp: StateFlow<String> = _localIp.asStateFlow()

  val discoveredLanRooms: StateFlow<List<LanRoomInfo>> = lanManager.discoveredRooms

  init {
    viewModelScope.launch {
      repository.ensureInitialData()
    }
  }

  private fun <T> Flow<T>.toUiState(fallbackMsg: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        if (error is CancellationException) throw error
        emit(UiState.Error(error.message ?: fallbackMsg))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val userProfile: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile().toUiState("No se pudo cargar el perfil.")

  val worlds: StateFlow<UiState<List<SavedWorld>>> =
    repository.observeWorlds().toUiState("No se pudieron cargar los mundos.")

  val communityPacks: StateFlow<UiState<List<CommunityPack>>> =
    repository.observeCommunityPacks().toUiState("No se pudieron cargar las plantillas.")

  fun clearMessage() {
    _actionMessage.value = null
  }

  fun refreshLocalIp() {
    _localIp.value = lanManager.getLocalIpAddress()
  }

  fun startLanDiscovery(context: Context) {
    refreshLocalIp()
    lanManager.startDiscovery(context)
  }

  fun stopLanDiscovery() {
    lanManager.stopDiscovery()
  }

  fun createWorld(
    name: String,
    seedInput: String,
    gameMode: GameMode,
    difficulty: DifficultyLevel,
    initialDelta: String = "",
    onCreated: (SavedWorld) -> Unit = {},
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val seed = seedInput.trim().toLongOrNull() ?: (System.currentTimeMillis() % 999999L + 1000L)
      repository.createWorld(name, seed, gameMode, difficulty, initialDelta)
        .onSuccess { world ->
          _actionMessage.value = "Mundo \"${world.name}\" guardado en el dispositivo."
          onCreated(world)
        }
        .onFailure { e ->
          _actionMessage.value = e.localizedMessage ?: "No se pudo crear el mundo."
        }
      _isBusy.value = false
    }
  }

  fun deleteWorld(worldId: String) {
    viewModelScope.launch {
      repository.deleteWorld(worldId)
        .onSuccess { _actionMessage.value = "Mundo eliminado del dispositivo." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Error al eliminar." }
    }
  }

  fun connectToLanHost(
    hostIp: String,
    port: Int,
    playerName: String,
    onConnected: (LanWorldSnapshot) -> Unit,
  ) {
    if (hostIp.isBlank()) {
      _actionMessage.value = "Escribe la IP del dispositivo anfitrión."
      return
    }
    _isBusy.value = true
    lanManager.connectToHost(
      hostIp = hostIp.trim(),
      port = port,
      playerName = playerName,
      onConnected = { snapshot ->
        _isBusy.value = false
        onConnected(snapshot)
      },
      onError = { msg ->
        _isBusy.value = false
        _actionMessage.value = msg
      },
    )
  }

  fun saveLocalBlueprint(
    authorName: String,
    title: String,
    category: PackCategory,
    description: String,
    seed: Long,
    blueprintDelta: String,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.saveLocalBlueprint(authorName, title, category, description, seed, blueprintDelta)
        .onSuccess { _actionMessage.value = "Plantilla guardada en tu taller local." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Error al guardar." }
      _isBusy.value = false
    }
  }

  fun installCommunityPack(
    pack: CommunityPack,
    onLaunchMap: (SavedWorld) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.incrementPackDownload(pack.id)
      val mode = if (pack.categoryEnum() == PackCategory.ADVENTURE_MAP) GameMode.ADVENTURE else GameMode.CREATIVE
      repository.createWorld(
        name = pack.title.take(40),
        seed = pack.seed,
        gameMode = mode,
        difficulty = DifficultyLevel.NORMAL,
        initialDelta = pack.blueprintDelta,
      ).onSuccess { world ->
        _actionMessage.value = "Plantilla \"${pack.title}\" instalada."
        onLaunchMap(world)
      }.onFailure { e ->
        _actionMessage.value = e.localizedMessage ?: "Error al instalar plantilla."
      }
      _isBusy.value = false
    }
  }

  fun updateEngineSettings(
    displayName: String,
    edition: EditionType,
    renderDistance: Int,
    parallelThreads: Int,
    texturePack: TexturePackType,
  ) {
    viewModelScope.launch {
      repository.updateEngineSettings(displayName, edition, renderDistance, parallelThreads, texturePack)
        .onSuccess { _actionMessage.value = "Perfil y motor guardados." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "No se pudo guardar." }
    }
  }
}
