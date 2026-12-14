package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EditionType(val label: String, val subtitle: String) {
  MOBILE_BEDROCK("Edición Multiplataforma", "Optimizada para móviles, consolas y juego cruzado"),
  PC_JAVA("Edición PC & Modding", "Paridad técnica con circuitos avanzados y soporte de mods"),
}

enum class TexturePackType(val label: String, val description: String) {
  CLASSIC("Clásico Voxel", "Texturas equilibradas y nítidas"),
  VIVID_HD("Esmeralda Vivo", "Colores vibrantes de alto contraste"),
  PIXEL_RETRO("Retro 8-Bit", "Estética nostálgica de píxel grueso"),
  CYBER_CIRCUIT("Ciber Circuito", "Tonos oscuros con energía neón"),
}

enum class GameMode(val label: String, val description: String) {
  SURVIVAL("Supervivencia", "Salud, hambre, recolección, crafteo y combate"),
  HARDCORE("Extremo", "Una sola vida: al morir el mundo queda bloqueado"),
  CREATIVE("Creativo", "Bloques ilimitados, vuelo libre y sin daño"),
  ADVENTURE("Aventura", "Explora y activa mecanismos sin romper el mapa"),
  SPECTATOR("Espectador", "Vuela a través del mundo sin interactuar"),
}

enum class DifficultyLevel(val label: String) {
  PEACEFUL("Pacífico"),
  EASY("Fácil"),
  NORMAL("Normal"),
  HARD("Difícil"),
}

enum class DimensionType(val label: String) {
  OVERWORLD("Mundo Principal"),
  INFERNAL("Dimensión Infernal"),
  VOID_END("Dimensión Final"),
}

enum class WeatherType(val label: String) {
  CLEAR("Despejado"),
  RAIN("Lluvia"),
  STORM("Tormenta"),
}

enum class RoomType(val label: String) {
  PUBLIC_SERVER("Servidor Público"),
  PRIVATE_REALM("Reino Privado"),
  LOCAL_LAN("Red Local (LAN)"),
}

enum class PackCategory(val label: String) {
  TEXTURE_PACK("Texturas"),
  CUSTOM_MAP("Mapa"),
  REDSTONE_MOD("Circuito / Mod"),
  ADVENTURE_MAP("Aventura"),
}

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "Constructor",
  val edition: String = EditionType.MOBILE_BEDROCK.name,
  val renderDistance: Long = 4L,
  val parallelThreads: Long = 2L,
  val activeTexturePack: String = TexturePackType.CLASSIC.name,
  val totalBlocksPlaced: Long = 0L,
  val totalMobsDefeated: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun editionEnum(): EditionType =
    enumValues<EditionType>().firstOrNull { it.name == edition } ?: EditionType.MOBILE_BEDROCK

  fun texturePackEnum(): TexturePackType =
    enumValues<TexturePackType>().firstOrNull { it.name == activeTexturePack } ?: TexturePackType.CLASSIC
}

@Keep
@IgnoreExtraProperties
data class SavedWorld(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "Nuevo Mundo",
  val seed: Long = 424242L,
  val gameMode: String = GameMode.SURVIVAL.name,
  val difficulty: String = DifficultyLevel.NORMAL.name,
  val dimension: String = DimensionType.OVERWORLD.name,
  val hardcoreLocked: Boolean = false,
  val dayTimeTicks: Long = 6000L,
  val weather: String = WeatherType.CLEAR.name,
  val playerX: Double = 8.5,
  val playerY: Double = 24.0,
  val playerZ: Double = 8.5,
  val health: Long = 20L,
  val hunger: Long = 20L,
  val xpLevel: Long = 0L,
  val inventoryData: String = "",
  val modifiedBlocksData: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun gameModeEnum(): GameMode =
    enumValues<GameMode>().firstOrNull { it.name == gameMode } ?: GameMode.SURVIVAL

  fun difficultyEnum(): DifficultyLevel =
    enumValues<DifficultyLevel>().firstOrNull { it.name == difficulty } ?: DifficultyLevel.NORMAL

  fun dimensionEnum(): DimensionType =
    enumValues<DimensionType>().firstOrNull { it.name == dimension } ?: DimensionType.OVERWORLD

  fun weatherEnum(): WeatherType =
    enumValues<WeatherType>().firstOrNull { it.name == weather } ?: WeatherType.CLEAR
}

@Keep
@IgnoreExtraProperties
data class MultiplayerRoom(
  @DocumentId val id: String = "",
  val hostId: String = "",
  val hostName: String = "Anfitrión",
  val roomName: String = "Sala Voxel",
  val roomType: String = RoomType.PUBLIC_SERVER.name,
  val inviteCode: String = "VOX123",
  val seed: Long = 1001L,
  val gameMode: String = GameMode.SURVIVAL.name,
  val dimension: String = DimensionType.OVERWORLD.name,
  val publicRoom: Boolean = true,
  val maxPlayers: Long = 8L,
  val memberUids: List<String> = emptyList(),
  val worldDeltaData: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun roomTypeEnum(): RoomType =
    enumValues<RoomType>().firstOrNull { it.name == roomType } ?: RoomType.PUBLIC_SERVER

  fun gameModeEnum(): GameMode =
    enumValues<GameMode>().firstOrNull { it.name == gameMode } ?: GameMode.SURVIVAL

  fun dimensionEnum(): DimensionType =
    enumValues<DimensionType>().firstOrNull { it.name == dimension } ?: DimensionType.OVERWORLD
}

@Keep
@IgnoreExtraProperties
data class CommunityPack(
  @DocumentId val id: String = "",
  val authorId: String = "",
  val authorName: String = "Creador",
  val title: String = "Pack Comunitario",
  val category: String = PackCategory.CUSTOM_MAP.name,
  val description: String = "",
  val seed: Long = 7777L,
  val blueprintDelta: String = "",
  val downloads: Long = 0L,
  val published: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun categoryEnum(): PackCategory =
    enumValues<PackCategory>().firstOrNull { it.name == category } ?: PackCategory.CUSTOM_MAP
}
