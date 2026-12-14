package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.CommunityPack
import com.example.data.model.SavedWorld
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface VoxelDao {
  @Query("SELECT * FROM player_profile WHERE id = 1")
  fun observeProfile(): Flow<UserProfile?>

  @Query("SELECT * FROM player_profile WHERE id = 1")
  suspend fun getProfileOnce(): UserProfile?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: UserProfile)

  @Query("SELECT * FROM saved_worlds ORDER BY updatedAt DESC")
  fun observeWorlds(): Flow<List<SavedWorld>>

  @Query("SELECT * FROM saved_worlds WHERE id = :worldId LIMIT 1")
  suspend fun getWorldById(worldId: String): SavedWorld?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertWorld(world: SavedWorld)

  @Query("DELETE FROM saved_worlds WHERE id = :worldId")
  suspend fun deleteWorldById(worldId: String)

  @Query("SELECT * FROM local_packs ORDER BY createdAt DESC")
  fun observePacks(): Flow<List<CommunityPack>>

  @Query("SELECT COUNT(*) FROM local_packs")
  suspend fun countPacks(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPack(pack: CommunityPack)

  @Query("UPDATE local_packs SET downloads = downloads + 1 WHERE id = :packId")
  suspend fun incrementPackDownloads(packId: String)
}
