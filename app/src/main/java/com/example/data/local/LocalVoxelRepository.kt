package com.example.data.local

import com.example.data.model.CommunityPack
import com.example.data.model.DifficultyLevel
import com.example.data.model.EditionType
import com.example.data.model.GameMode
import com.example.data.model.PackCategory
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UserProfile
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class LocalVoxelRepository(private val dao: VoxelDao) {

  fun observeUserProfile(): Flow<UserProfile?> = dao.observeProfile()

  fun observeWorlds(): Flow<List<SavedWorld>> = dao.observeWorlds()

  fun observeCommunityPacks(): Flow<List<CommunityPack>> = dao.observePacks()

  suspend fun ensureInitialData() {
    if (dao.getProfileOnce() == null) {
      dao.upsertProfile(UserProfile(id = 1, displayName = "Constructor"))
    }
    if (dao.countPacks() == 0) {
      val starterPacks = listOf(
        CommunityPack(
          id = "starter_redstone_farm",
          authorName = "Taller VoxelForge",
          title = "Circuito de Granja Automática",
          category = PackCategory.REDSTONE_MOD.name,
          description = "Incluye cableado lógico, palanca, pistón, observador, tolva y lámpara listos en el spawn.",
          seed = 202601L,
          blueprintDelta = "8,22,8,38,1;9,22,8,37,0;10,22,8,40,0;11,22,8,43,0;12,22,8,41,0",
          downloads = 1L,
        ),
        CommunityPack(
          id = "starter_adventure_citadel",
          authorName = "Arquitecto del Vacío",
          title = "Templo del Portal Ancestral",
          category = PackCategory.ADVENTURE_MAP.name,
          description = "Mapa de aventura con portales Infernal y Final activos cerca del inicio para combates épicos.",
          seed = 884422L,
          blueprintDelta = "10,22,10,49,0;12,22,10,50,0;11,22,11,42,1;11,23,11,45,0",
          downloads = 1L,
        ),
        CommunityPack(
          id = "starter_rail_express",
          authorName = "Ingeniero Voxel",
          title = "Circuito de Vagonetas Veloz",
          category = PackCategory.CUSTOM_MAP.name,
          description = "Pista inicial con raíles propulsores y antorcha de energía para recorrer el bioma.",
          seed = 551199L,
          blueprintDelta = "7,22,8,47,0;8,22,8,48,15;9,22,8,48,15;10,22,8,48,15;11,22,8,47,0;9,22,9,39,15",
          downloads = 1L,
        ),
      )
      starterPacks.forEach { dao.upsertPack(it) }
    }
  }

  suspend fun createWorld(
    name: String,
    seed: Long,
    gameMode: GameMode,
    difficulty: DifficultyLevel,
    initialDelta: String = "",
  ): Result<SavedWorld> = runCatching {
    val cleanName = name.trim().ifBlank { "Mundo Procedural" }.take(50)
    val world = SavedWorld(
      id = UUID.randomUUID().toString(),
      name = cleanName,
      seed = seed,
      gameMode = gameMode.name,
      difficulty = difficulty.name,
      modifiedBlocksData = initialDelta,
      createdAt = System.currentTimeMillis(),
      updatedAt = System.currentTimeMillis(),
    )
    dao.upsertWorld(world)
    world
  }

  suspend fun saveWorldProgress(world: SavedWorld): Result<Unit> = runCatching {
    dao.upsertWorld(world.copy(updatedAt = System.currentTimeMillis()))
  }

  suspend fun deleteWorld(worldId: String): Result<Unit> = runCatching {
    dao.deleteWorldById(worldId)
  }

  suspend fun updateEngineSettings(
    displayName: String,
    edition: EditionType,
    renderDistance: Int,
    parallelThreads: Int,
    texturePack: TexturePackType,
  ): Result<Unit> = runCatching {
    val current = dao.getProfileOnce() ?: UserProfile(id = 1)
    dao.upsertProfile(
      current.copy(
        displayName = displayName.trim().ifBlank { "Constructor" }.take(24),
        edition = edition.name,
        renderDistance = renderDistance.coerceIn(2, 6).toLong(),
        parallelThreads = parallelThreads.coerceIn(1, 4).toLong(),
        activeTexturePack = texturePack.name,
        updatedAt = System.currentTimeMillis(),
      )
    )
  }

  suspend fun incrementStats(blocksPlaced: Long, mobsDefeated: Long): Result<Unit> = runCatching {
    val current = dao.getProfileOnce() ?: UserProfile(id = 1)
    dao.upsertProfile(
      current.copy(
        totalBlocksPlaced = current.totalBlocksPlaced + blocksPlaced.coerceAtLeast(0L),
        totalMobsDefeated = current.totalMobsDefeated + mobsDefeated.coerceAtLeast(0L),
        updatedAt = System.currentTimeMillis(),
      )
    )
  }

  suspend fun saveLocalBlueprint(
    authorName: String,
    title: String,
    category: PackCategory,
    description: String,
    seed: Long,
    blueprintDelta: String,
  ): Result<CommunityPack> = runCatching {
    val pack = CommunityPack(
      id = UUID.randomUUID().toString(),
      authorName = authorName.trim().ifBlank { "Constructor" }.take(24),
      title = title.trim().ifBlank { "Plantilla" }.take(60),
      category = category.name,
      description = description.trim().take(300),
      seed = seed,
      blueprintDelta = blueprintDelta,
      downloads = 0L,
      createdAt = System.currentTimeMillis(),
    )
    dao.upsertPack(pack)
    pack
  }

  suspend fun incrementPackDownload(packId: String) {
    dao.incrementPackDownloads(packId)
  }
}
