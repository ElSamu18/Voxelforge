package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.CommunityPack
import com.example.data.model.DifficultyLevel
import com.example.data.model.DimensionType
import com.example.data.model.EditionType
import com.example.data.model.GameMode
import com.example.data.model.MultiplayerRoom
import com.example.data.model.PackCategory
import com.example.data.model.RoomType
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UserProfile
import com.example.data.model.WeatherType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VoxelRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Debe iniciar sesión con Google antes de acceder a Firestore.")
  }

  private fun <T> Flow<T>.wrapErrors(
    operationType: OperationType,
    path: String,
    expectedUid: String,
  ): Flow<T> = catch { error ->
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == expectedUid) {
      handleFirestoreError(toLog, operationType, path)
    }
    throw error
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val uid = requireUserId()
    check(uid == userId) { "La sesión activa cambió." }
    val path = "users/$uid"
    emitAll(
      db.collection("users").document(uid)
        .snapshots()
        .map { snap ->
          snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapErrors(OperationType.GET, path, uid)
    )
  }

  suspend fun ensureUserProfile(displayName: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val safeName = displayName.trim().ifBlank { "Constructor" }.take(40)
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path
      val existing = docRef.get().await()
      if (!existing.exists()) {
        val payload = mapOf(
          "userId" to uid,
          "displayName" to safeName,
          "edition" to EditionType.MOBILE_BEDROCK.name,
          "renderDistance" to 4L,
          "parallelThreads" to 2L,
          "activeTexturePack" to TexturePackType.CLASSIC.name,
          "totalBlocksPlaced" to 0L,
          "totalMobsDefeated" to 0L,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateEngineSettings(
    edition: EditionType,
    renderDistance: Int,
    parallelThreads: Int,
    texturePack: TexturePackType,
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "edition" to edition.name,
          "renderDistance" to renderDistance.coerceIn(2, 8).toLong(),
          "parallelThreads" to parallelThreads.coerceIn(1, 4).toLong(),
          "activeTexturePack" to texturePack.name,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun incrementStats(blocksDelta: Long, mobsDelta: Long): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "totalBlocksPlaced" to FieldValue.increment(blocksDelta.coerceAtLeast(0L)),
          "totalMobsDefeated" to FieldValue.increment(mobsDelta.coerceAtLeast(0L)),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  fun observeWorlds(userId: String): Flow<List<SavedWorld>> = flow {
    val uid = requireUserId()
    check(uid == userId) { "La sesión activa cambió." }
    val path = "users/$uid/worlds"
    emitAll(
      db.collection("users").document(uid).collection("worlds")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(SavedWorld::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt }
        }
        .wrapErrors(OperationType.LIST, path, uid)
    )
  }

  suspend fun createWorld(
    name: String,
    seed: Long,
    gameMode: GameMode,
    difficulty: DifficultyLevel,
    initialDelta: String = "",
  ): Result<SavedWorld> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/worlds"
    return try {
      val uid = requireUserId()
      val cleanName = name.trim().ifBlank { "Nuevo Mundo" }.take(50)
      val safeDelta = initialDelta.take(120000)
      val docRef = db.collection("users").document(uid).collection("worlds").document()
      docPath = docRef.path
      val payload = mapOf(
        "userId" to uid,
        "name" to cleanName,
        "seed" to seed,
        "gameMode" to gameMode.name,
        "difficulty" to difficulty.name,
        "dimension" to DimensionType.OVERWORLD.name,
        "hardcoreLocked" to false,
        "dayTimeTicks" to 6000L,
        "weather" to WeatherType.CLEAR.name,
        "playerX" to 8.5,
        "playerY" to 26.0,
        "playerZ" to 8.5,
        "health" to 20L,
        "hunger" to 20L,
        "xpLevel" to 0L,
        "inventoryData" to "",
        "modifiedBlocksData" to safeDelta,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      docRef.set(payload).await()
      Result.success(
        SavedWorld(
          id = docRef.id,
          userId = uid,
          name = cleanName,
          seed = seed,
          gameMode = gameMode.name,
          difficulty = difficulty.name,
          dimension = DimensionType.OVERWORLD.name,
          hardcoreLocked = false,
          dayTimeTicks = 6000L,
          weather = WeatherType.CLEAR.name,
          playerX = 8.5,
          playerY = 26.0,
          playerZ = 8.5,
          health = 20L,
          hunger = 20L,
          xpLevel = 0L,
          inventoryData = "",
          modifiedBlocksData = safeDelta,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun saveWorldProgress(world: SavedWorld): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/worlds/${world.id}"
    return try {
      val uid = requireUserId()
      require(world.id.isNotBlank()) { "El ID del mundo es obligatorio." }
      val docRef = db.collection("users").document(uid).collection("worlds").document(world.id)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "name" to world.name.trim().ifBlank { "Mundo" }.take(50),
          "gameMode" to world.gameMode,
          "difficulty" to world.difficulty,
          "dimension" to world.dimension,
          "hardcoreLocked" to world.hardcoreLocked,
          "dayTimeTicks" to world.dayTimeTicks.coerceIn(0L, 24000L),
          "weather" to world.weather,
          "playerX" to world.playerX,
          "playerY" to world.playerY,
          "playerZ" to world.playerZ,
          "health" to world.health.coerceIn(0L, 20L),
          "hunger" to world.hunger.coerceIn(0L, 20L),
          "xpLevel" to world.xpLevel.coerceAtLeast(0L),
          "inventoryData" to world.inventoryData.take(16000),
          "modifiedBlocksData" to world.modifiedBlocksData.take(120000),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteWorld(worldId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/worlds/$worldId"
    return try {
      val uid = requireUserId()
      require(worldId.isNotBlank())
      val docRef = db.collection("users").document(uid).collection("worlds").document(worldId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  fun observePublicRooms(userId: String): Flow<List<MultiplayerRoom>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    emitAll(
      db.collection("multiplayer_rooms")
        .whereEqualTo("publicRoom", true)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt }
        }
        .wrapErrors(OperationType.LIST, "multiplayer_rooms", uid)
    )
  }

  fun observeJoinedRooms(userId: String): Flow<List<MultiplayerRoom>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    emitAll(
      db.collection("multiplayer_rooms")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt }
        }
        .wrapErrors(OperationType.LIST, "multiplayer_rooms", uid)
    )
  }

  fun observeRoom(roomId: String, userId: String): Flow<MultiplayerRoom?> = flow {
    val uid = requireUserId()
    check(uid == userId)
    val path = "multiplayer_rooms/$roomId"
    emitAll(
      db.collection("multiplayer_rooms").document(roomId)
        .snapshots()
        .map { snap ->
          snap.toObject(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapErrors(OperationType.GET, path, uid)
    )
  }

  suspend fun createRoom(
    roomName: String,
    hostName: String,
    roomType: RoomType,
    gameMode: GameMode,
    seed: Long,
    publicRoom: Boolean,
  ): Result<MultiplayerRoom> {
    var docPath = "multiplayer_rooms"
    return try {
      val uid = requireUserId()
      val cleanRoom = roomName.trim().ifBlank { "Sala Voxel" }.take(60)
      val cleanHost = hostName.trim().ifBlank { "Anfitrión" }.take(40)
      val code = (1000..9999).random().let { "VX$it" }
      val docRef = db.collection("multiplayer_rooms").document()
      docPath = docRef.path
      val payload = mapOf(
        "hostId" to uid,
        "hostName" to cleanHost,
        "roomName" to cleanRoom,
        "roomType" to roomType.name,
        "inviteCode" to code,
        "seed" to seed,
        "gameMode" to gameMode.name,
        "dimension" to DimensionType.OVERWORLD.name,
        "publicRoom" to publicRoom,
        "maxPlayers" to 8L,
        "memberUids" to listOf(uid),
        "worldDeltaData" to "",
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      docRef.set(payload).await()
      Result.success(
        MultiplayerRoom(
          id = docRef.id,
          hostId = uid,
          hostName = cleanHost,
          roomName = cleanRoom,
          roomType = roomType.name,
          inviteCode = code,
          seed = seed,
          gameMode = gameMode.name,
          dimension = DimensionType.OVERWORLD.name,
          publicRoom = publicRoom,
          maxPlayers = 8L,
          memberUids = listOf(uid),
          worldDeltaData = "",
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun joinRoom(room: MultiplayerRoom): Result<MultiplayerRoom> {
    var docPath = "multiplayer_rooms/${room.id}"
    return try {
      val uid = requireUserId()
      if (uid in room.memberUids) return Result.success(room)
      val docRef = db.collection("multiplayer_rooms").document(room.id)
      docPath = docRef.path
      val updatedMembers = (room.memberUids + uid).distinct().take(room.maxPlayers.toInt().coerceIn(2, 16))
      docRef.update(
        mapOf(
          "memberUids" to updatedMembers,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(room.copy(memberUids = updatedMembers))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun syncRoomBlocks(roomId: String, dimension: DimensionType, deltaData: String): Result<Unit> {
    var docPath = "multiplayer_rooms/$roomId"
    return try {
      requireUserId()
      val docRef = db.collection("multiplayer_rooms").document(roomId)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "dimension" to dimension.name,
          "worldDeltaData" to deltaData.take(120000),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteRoom(roomId: String): Result<Unit> {
    var docPath = "multiplayer_rooms/$roomId"
    return try {
      requireUserId()
      val docRef = db.collection("multiplayer_rooms").document(roomId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  fun observeCommunityPacks(userId: String): Flow<List<CommunityPack>> = flow {
    val uid = requireUserId()
    check(uid == userId)
    emitAll(
      db.collection("community_packs")
        .whereEqualTo("published", true)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(CommunityPack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.downloads }
        }
        .wrapErrors(OperationType.LIST, "community_packs", uid)
    )
  }

  suspend fun publishCommunityPack(
    authorName: String,
    title: String,
    category: PackCategory,
    description: String,
    seed: Long,
    blueprintDelta: String,
  ): Result<Unit> {
    var docPath = "community_packs"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("community_packs").document()
      docPath = docRef.path
      docRef.set(
        mapOf(
          "authorId" to uid,
          "authorName" to authorName.trim().ifBlank { "Creador" }.take(40),
          "title" to title.trim().ifBlank { "Creación" }.take(60),
          "category" to category.name,
          "description" to description.trim().ifBlank { "Contenido creado por la comunidad." }.take(300),
          "seed" to seed,
          "blueprintDelta" to blueprintDelta.take(30000),
          "downloads" to 0L,
          "published" to true,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun incrementPackDownload(packId: String): Result<Unit> {
    var docPath = "community_packs/$packId"
    return try {
      requireUserId()
      val docRef = db.collection("community_packs").document(packId)
      docPath = docRef.path
      docRef.update(
        mapOf(
          "downloads" to FieldValue.increment(1L),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }
}
