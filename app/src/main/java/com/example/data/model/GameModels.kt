package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class EditionType(val label: String, val subtitle: String) {
  MOBILE_BEDROCK("Edición Multiplataforma", "Optimizada para móviles, consolas y red LAN"),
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

@Entity(tableName = "player_profile")
data class UserProfile(
  @PrimaryKey val id: Int = 1,
  val displayName: String = "Constructor",
  val edition: String = EditionType.MOBILE_BEDROCK.name,
  val renderDistance: Long = 4L,
  val parallelThreads: Long = 2L,
  val activeTexturePack: String = TexturePackType.CLASSIC.name,
  val totalBlocksPlaced: Long = 0L,
  val totalMobsDefeated: Long = 0L,
  val updatedAt: Long = System.currentTimeMillis(),
) {
  fun editionEnum(): EditionType =
    enumValues<EditionType>().firstOrNull { it.name == edition } ?: EditionType.MOBILE_BEDROCK

  fun texturePackEnum(): TexturePackType =
    enumValues<TexturePackType>().firstOrNull { it.name == activeTexturePack } ?: TexturePackType.CLASSIC
}

@Entity(tableName = "saved_worlds")
data class SavedWorld(
  @PrimaryKey val id: String,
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
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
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

@Entity(tableName = "local_packs")
data class CommunityPack(
  @PrimaryKey val id: String,
  val authorName: String = "VoxelForge",
  val title: String = "Plantilla Local",
  val category: String = PackCategory.CUSTOM_MAP.name,
  val description: String = "",
  val seed: Long = 7777L,
  val blueprintDelta: String = "",
  val downloads: Long = 0L,
  val createdAt: Long = System.currentTimeMillis(),
) {
  fun categoryEnum(): PackCategory =
    enumValues<PackCategory>().firstOrNull { it.name == category } ?: PackCategory.CUSTOM_MAP
}
