package com.example.ui.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.VoxelRepository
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
import com.google.firebase.firestore.FirebaseFirestoreException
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
  private val repository: VoxelRepository,
  private val currentUserId: String,
  private val initialDisplayName: String,
) : ViewModel() {

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  init {
    viewModelScope.launch {
      repository.ensureUserProfile(initialDisplayName)
    }
  }

  private fun <T> Flow<T>.toUiState(fallbackMsg: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        emit(UiState.Error(root.message ?: fallbackMsg))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading,
      )

  val userProfile: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile(currentUserId).toUiState("No se pudo cargar el perfil.")

  val worlds: StateFlow<UiState<List<SavedWorld>>> =
    repository.observeWorlds(currentUserId).toUiState("No se pudieron cargar los mundos.")

  val publicRooms: StateFlow<UiState<List<MultiplayerRoom>>> =
    repository.observePublicRooms(currentUserId).toUiState("No se pudieron cargar los servidores.")

  val joinedRooms: StateFlow<UiState<List<MultiplayerRoom>>> =
    repository.observeJoinedRooms(currentUserId).toUiState("No se pudieron cargar tus salas.")

  val communityPacks: StateFlow<UiState<List<CommunityPack>>> =
    repository.observeCommunityPacks(currentUserId).toUiState("No se pudo cargar la comunidad.")

  fun clearMessage() {
    _actionMessage.value = null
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
          _actionMessage.value = "Mundo \"${world.name}\" creado."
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
        .onSuccess { _actionMessage.value = "Mundo eliminado." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Error al eliminar." }
    }
  }

  fun createMultiplayerRoom(
    roomName: String,
    hostName: String,
    roomType: RoomType,
    gameMode: GameMode,
    seedInput: String,
    onJoined: (MultiplayerRoom) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val seed = seedInput.trim().toLongOrNull() ?: (System.currentTimeMillis() % 899999L + 10000L)
      val isPublic = roomType == RoomType.PUBLIC_SERVER
      repository.createRoom(roomName, hostName, roomType, gameMode, seed, isPublic)
        .onSuccess { room ->
          _actionMessage.value = "Sala \"${room.roomName}\" activa (Código: ${room.inviteCode})."
          onJoined(room)
        }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Error al crear la sala." }
      _isBusy.value = false
    }
  }

  fun joinMultiplayerRoom(room: MultiplayerRoom, onJoined: (MultiplayerRoom) -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.joinRoom(room)
        .onSuccess { joined -> onJoined(joined) }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "No se pudo unir a la sala." }
      _isBusy.value = false
    }
  }

  fun deleteRoom(roomId: String) {
    viewModelScope.launch {
      repository.deleteRoom(roomId)
        .onSuccess { _actionMessage.value = "Sala cerrada." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "No se pudo cerrar la sala." }
    }
  }

  fun publishCommunityPack(
    authorName: String,
    title: String,
    category: PackCategory,
    description: String,
    seed: Long,
    blueprintDelta: String,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      repository.publishCommunityPack(authorName, title, category, description, seed, blueprintDelta)
        .onSuccess { _actionMessage.value = "Publicado en la tienda comunitaria." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "Error al publicar." }
      _isBusy.value = false
    }
  }

  fun downloadCommunityPack(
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
        _actionMessage.value = "Contenido \"${pack.title}\" instalado."
        onLaunchMap(world)
      }.onFailure { e ->
        _actionMessage.value = e.localizedMessage ?: "Error al instalar contenido."
      }
      _isBusy.value = false
    }
  }

  fun updateEngineSettings(
    edition: EditionType,
    renderDistance: Int,
    parallelThreads: Int,
    texturePack: TexturePackType,
  ) {
    viewModelScope.launch {
      repository.updateEngineSettings(edition, renderDistance, parallelThreads, texturePack)
        .onSuccess { _actionMessage.value = "Configuración del motor actualizada." }
        .onFailure { e -> _actionMessage.value = e.localizedMessage ?: "No se pudo guardar." }
    }
  }
}
