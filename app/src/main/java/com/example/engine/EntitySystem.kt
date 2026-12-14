package com.example.engine

import com.example.data.model.DifficultyLevel
import com.example.data.model.DimensionType
import com.example.data.model.GameMode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class MobKind(
  val label: String,
  val isHostile: Boolean,
  val isBoss: Boolean = false,
  val maxHp: Float,
  val speed: Float,
  val damage: Int,
  val r: Float,
  val g: Float,
  val b: Float,
  val scale: Float = 1.0f,
) {
  SHEEP("Oveja", isHostile = false, maxHp = 8f, speed = 2.0f, damage = 0, r = 0.94f, g = 0.94f, b = 0.96f),
  COW("Vaca", isHostile = false, maxHp = 10f, speed = 1.9f, damage = 0, r = 0.45f, g = 0.30f, b = 0.22f),
  PIG("Cerdo", isHostile = false, maxHp = 8f, speed = 2.1f, damage = 0, r = 0.95f, g = 0.64f, b = 0.70f),
  CHICKEN("Gallina", isHostile = false, maxHp = 4f, speed = 2.4f, damage = 0, r = 0.98f, g = 0.95f, b = 0.85f, scale = 0.65f),
  VILLAGER("Aldeano Comerciante", isHostile = false, maxHp = 20f, speed = 2.1f, damage = 0, r = 0.62f, g = 0.44f, b = 0.28f),
  ZOMBIE("Zombi", isHostile = true, maxHp = 20f, speed = 2.7f, damage = 3, r = 0.32f, g = 0.64f, b = 0.35f),
  SKELETON("Esqueleto Arquero", isHostile = true, maxHp = 18f, speed = 2.6f, damage = 3, r = 0.85f, g = 0.85f, b = 0.80f),
  CREEPER("Explosivo", isHostile = true, maxHp = 16f, speed = 2.8f, damage = 7, r = 0.20f, g = 0.78f, b = 0.24f),
  INFERNAL_BLAZE("Guardián Infernal", isHostile = true, maxHp = 24f, speed = 3.1f, damage = 5, r = 0.98f, g = 0.56f, b = 0.12f),
  VOID_STALKER("Acechador del Vacío", isHostile = true, maxHp = 32f, speed = 3.4f, damage = 6, r = 0.16f, g = 0.10f, b = 0.24f, scale = 1.25f),
  WARDEN_MINIBOSS("Coloso de Ruina", isHostile = true, isBoss = true, maxHp = 60f, speed = 2.5f, damage = 7, r = 0.14f, g = 0.44f, b = 0.52f, scale = 1.45f),
  VOID_DRAGON("Dragón Alado del Vacío", isHostile = true, isBoss = true, maxHp = 120f, speed = 4.6f, damage = 8, r = 0.26f, g = 0.12f, b = 0.36f, scale = 2.4f),
  MINECART("Vagoneta", isHostile = false, maxHp = 40f, speed = 7.5f, damage = 0, r = 0.55f, g = 0.58f, b = 0.64f, scale = 0.9f),
}

data class WorldEntity(
  val id: Int,
  val kind: MobKind,
  var x: Float,
  var y: Float,
  var z: Float,
  var vx: Float = 0f,
  var vy: Float = 0f,
  var vz: Float = 0f,
  var yaw: Float = 0f,
  var hp: Float = kind.maxHp,
  var tamed: Boolean = false,
  var aiTimer: Float = 0f,
  var attackCooldown: Float = 0f,
  var fuseTimer: Float = -1f,
  var hurtFlash: Float = 0f,
  var homeX: Float = x,
  var homeZ: Float = z,
)

data class ProjectileArrow(
  val id: Int,
  var x: Float,
  var y: Float,
  var z: Float,
  var vx: Float,
  var vy: Float,
  var vz: Float,
  val fromPlayer: Boolean,
  val damage: Int,
  var life: Float = 4.0f,
)

class EntitySystem {
  val entities = mutableListOf<WorldEntity>()
  val arrows = mutableListOf<ProjectileArrow>()
  private var nextId = 1

  fun clearAndSeedDimension(world: VoxelWorld, dimension: DimensionType) {
    entities.clear()
    arrows.clear()
    when (dimension) {
      DimensionType.OVERWORLD -> {
        // Peaceful farm & village animals + Villager Traders + Minecart on starter rail
        spawn(MobKind.VILLAGER, 23.5f, world.surfaceYAt(23, 7).toFloat(), 7.5f)
        spawn(MobKind.VILLAGER, 26.5f, world.surfaceYAt(26, 10).toFloat(), 10.5f)
        spawn(MobKind.SHEEP, 14.5f, world.surfaceYAt(14, 14).toFloat(), 14.5f)
        spawn(MobKind.COW, 4.5f, world.surfaceYAt(4, 15).toFloat(), 15.5f)
        spawn(MobKind.PIG, 12.5f, world.surfaceYAt(12, 3).toFloat(), 3.5f)
        spawn(MobKind.CHICKEN, 19.5f, world.surfaceYAt(19, 13).toFloat(), 13.5f)
        spawn(MobKind.MINECART, -10.5f, 20.1f, 10.5f)
        // Ruin mini-boss near Stronghold chunk (0, 2)
        spawn(MobKind.WARDEN_MINIBOSS, 8.5f, world.surfaceYAt(8, 35).toFloat(), 35.5f)
      }
      DimensionType.INFERNAL -> {
        spawn(MobKind.INFERNAL_BLAZE, 14.5f, 22f, 14.5f)
        spawn(MobKind.INFERNAL_BLAZE, -8.5f, 22f, 12.5f)
        spawn(MobKind.WARDEN_MINIBOSS, 16.5f, 22f, -10.5f)
      }
      DimensionType.VOID_END -> {
        spawn(MobKind.VOID_DRAGON, 0f, 34f, 0f)
        spawn(MobKind.VOID_STALKER, 12.5f, 22f, 12.5f)
        spawn(MobKind.VOID_STALKER, -12.5f, 22f, -12.5f)
      }
    }
  }

  fun spawn(kind: MobKind, x: Float, y: Float, z: Float): WorldEntity {
    val e = WorldEntity(nextId++, kind, x, y, z)
    entities.add(e)
    return e
  }

  fun shootArrow(
    x: Float,
    y: Float,
    z: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    fromPlayer: Boolean,
    damage: Int,
  ) {
    arrows.add(
      ProjectileArrow(
        id = nextId++,
        x = x,
        y = y,
        z = z,
        vx = dx * 22f,
        vy = dy * 22f + 1.5f,
        vz = dz * 22f,
        fromPlayer = fromPlayer,
        damage = damage,
      )
    )
  }

  fun update(
    dt: Float,
    world: VoxelWorld,
    playerX: Float,
    playerY: Float,
    playerZ: Float,
    gameMode: GameMode,
    difficulty: DifficultyLevel,
    isNight: Boolean,
    ridingMinecartId: Int?,
    onPlayerDamage: (Int, String) -> Unit,
    onMobDefeated: (WorldEntity) -> Unit,
    onExplosion: (BlockPos) -> Unit,
  ) {
    // Dynamic mob spawning at night or in alternate dimensions
    if (difficulty != DifficultyLevel.PEACEFUL && entities.count { it.kind.isHostile } < 6) {
      if (isNight || world.dimension != DimensionType.OVERWORLD) {
        if (Math.random() < dt * 0.18) {
          val angle = Math.random() * Math.PI * 2.0
          val dist = 14.0 + Math.random() * 10.0
          val sx = (playerX + cos(angle) * dist).toFloat()
          val sz = (playerZ + sin(angle) * dist).toFloat()
          val sy = world.surfaceYAt(floor(sx).toInt(), floor(sz).toInt()).toFloat()
          val kind = when (world.dimension) {
            DimensionType.OVERWORLD -> listOf(MobKind.ZOMBIE, MobKind.SKELETON, MobKind.CREEPER).random()
            DimensionType.INFERNAL -> MobKind.INFERNAL_BLAZE
            DimensionType.VOID_END -> MobKind.VOID_STALKER
          }
          spawn(kind, sx, sy, sz)
        }
      }
    }

    val canTargetPlayer = gameMode == GameMode.SURVIVAL || gameMode == GameMode.HARDCORE || gameMode == GameMode.ADVENTURE
    val diffMult = when (difficulty) {
      DifficultyLevel.PEACEFUL -> 0f
      DifficultyLevel.EASY -> 0.75f
      DifficultyLevel.NORMAL -> 1.0f
      DifficultyLevel.HARD -> 1.5f
    }

    val toRemove = mutableListOf<WorldEntity>()
    val toSpawn = mutableListOf<WorldEntity>()

    for (e in entities) {
      if (e.hurtFlash > 0f) e.hurtFlash = (e.hurtFlash - dt).coerceAtLeast(0f)
      if (e.attackCooldown > 0f) e.attackCooldown = (e.attackCooldown - dt).coerceAtLeast(0f)

      if (e.hp <= 0f) {
        toRemove.add(e)
        onMobDefeated(e)
        continue
      }

      if (e.kind == MobKind.MINECART) {
        if (ridingMinecartId != e.id) {
          // Gently snap to rail and decay speed
          e.vx *= 0.92f
          e.vz *= 0.92f
          moveEntityWithTerrain(e, world, dt, canJump = false)
        }
        continue
      }

      if (e.kind == MobKind.VOID_DRAGON) {
        // Winged Dragon aerial orbit & dive AI
        e.aiTimer += dt * 0.65f
        val targetX = cos(e.aiTimer) * 18f
        val targetZ = sin(e.aiTimer) * 18f
        val targetY = 30f + sin(e.aiTimer * 2.2f) * 4f
        e.x += (targetX - e.x) * dt * 1.4f
        e.z += (targetZ - e.z) * dt * 1.4f
        e.y += (targetY - e.y) * dt * 1.8f
        e.yaw = atan2(-(targetZ - e.z), targetX - e.x)
        if (canTargetPlayer && difficulty != DifficultyLevel.PEACEFUL && e.attackCooldown <= 0f) {
          val dx = playerX - e.x
          val dy = playerY + 1f - e.y
          val dz = playerZ - e.z
          val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
          if (len < 36f) {
            shootArrow(e.x, e.y - 1f, e.z, dx / len, dy / len, dz / len, fromPlayer = false, damage = (e.kind.damage * diffMult).toInt().coerceAtLeast(1))
            e.attackCooldown = 3.2f
          }
        }
        continue
      }

      val dxP = playerX - e.x
      val dzP = playerZ - e.z
      val distP = sqrt(dxP * dxP + dzP * dzP)

      if (e.kind.isHostile && canTargetPlayer && difficulty != DifficultyLevel.PEACEFUL && distP < 24f) {
        // Hostile reactive behavior & pathfinding
        val dirX = dxP / distP.coerceAtLeast(0.01f)
        val dirZ = dzP / distP.coerceAtLeast(0.01f)
        e.yaw = atan2(-dirZ, dirX)

        if (e.kind == MobKind.CREEPER) {
          if (distP < 2.6f) {
            if (e.fuseTimer < 0f) e.fuseTimer = 1.4f
            e.fuseTimer -= dt
            e.vx = 0f
            e.vz = 0f
            if (e.fuseTimer <= 0f) {
              onExplosion(BlockPos(floor(e.x).toInt(), floor(e.y).toInt(), floor(e.z).toInt()))
              if (distP < 4.5f) onPlayerDamage((e.kind.damage * diffMult).toInt().coerceAtLeast(1), e.kind.label)
              toRemove.add(e)
              continue
            }
          } else {
            e.fuseTimer = -1f
            e.vx = dirX * e.kind.speed
            e.vz = dirZ * e.kind.speed
          }
        } else if (e.kind == MobKind.SKELETON || e.kind == MobKind.INFERNAL_BLAZE) {
          // Ranged kite & strafe
          if (distP > 8.5f) {
            e.vx = dirX * e.kind.speed
            e.vz = dirZ * e.kind.speed
          } else {
            // Strafe sideways
            e.vx = -dirZ * e.kind.speed * 0.65f
            e.vz = dirX * e.kind.speed * 0.65f
          }
          if (e.attackCooldown <= 0f && distP < 18f) {
            val dyP = (playerY + 1.2f) - (e.y + 1.4f)
            val len3 = sqrt(dxP * dxP + dyP * dyP + dzP * dzP).coerceAtLeast(0.1f)
            shootArrow(e.x, e.y + 1.4f, e.z, dxP / len3, dyP / len3, dzP / len3, fromPlayer = false, damage = (e.kind.damage * diffMult).toInt().coerceAtLeast(1))
            e.attackCooldown = 2.4f
          }
        } else {
          // Melee chase
          e.vx = dirX * e.kind.speed
          e.vz = dirZ * e.kind.speed
          if (distP < 1.9f && e.attackCooldown <= 0f) {
            onPlayerDamage((e.kind.damage * diffMult).toInt().coerceAtLeast(1), e.kind.label)
            e.attackCooldown = 1.25f
          }
        }
      } else {
        // Peaceful / Villager daily routine & terrain wander without getting stuck
        e.aiTimer -= dt
        if (e.aiTimer <= 0f) {
          e.aiTimer = (2.0f + Math.random().toFloat() * 3.5f)
          if (e.kind == MobKind.VILLAGER) {
            // Villagers return near home village at night
            val tx = if (isNight) e.homeX else e.homeX + (Math.random().toFloat() - 0.5f) * 10f
            val tz = if (isNight) e.homeZ else e.homeZ + (Math.random().toFloat() - 0.5f) * 10f
            val dx = tx - e.x
            val dz = tz - e.z
            val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            e.vx = (dx / d) * e.kind.speed * 0.6f
            e.vz = (dz / d) * e.kind.speed * 0.6f
            e.yaw = atan2(-e.vz, e.vx)
          } else {
            val angle = (Math.random() * Math.PI * 2.0).toFloat()
            val move = Math.random() < 0.65
            e.vx = if (move) cos(angle) * e.kind.speed * 0.55f else 0f
            e.vz = if (move) sin(angle) * e.kind.speed * 0.55f else 0f
            if (move) e.yaw = atan2(-e.vz, e.vx)
          }
        }
      }

      moveEntityWithTerrain(e, world, dt, canJump = true)
    }

    entities.removeAll(toRemove)
    entities.addAll(toSpawn)

    // Update projectiles
    val deadArrows = mutableListOf<ProjectileArrow>()
    for (a in arrows) {
      a.life -= dt
      a.vy -= 14f * dt
      a.x += a.vx * dt
      a.y += a.vy * dt
      a.z += a.vz * dt
      val hitBlock = world.getBlock(floor(a.x).toInt(), floor(a.y).toInt(), floor(a.z).toInt())
      if (a.life <= 0f || hitBlock.isSolid) {
        deadArrows.add(a)
        continue
      }
      if (a.fromPlayer) {
        val hitMob = entities.firstOrNull { m ->
          m.kind != MobKind.MINECART &&
            absDist(m.x - a.x, m.y + 0.9f - a.y, m.z - a.z) < 1.25f * m.kind.scale
        }
        if (hitMob != null) {
          hitMob.hp -= a.damage
          hitMob.hurtFlash = 0.25f
          deadArrows.add(a)
        }
      } else if (canTargetPlayer) {
        if (absDist(playerX - a.x, playerY + 1.0f - a.y, playerZ - a.z) < 1.1f) {
          onPlayerDamage(a.damage, "Proyectil")
          deadArrows.add(a)
        }
      }
    }
    arrows.removeAll(deadArrows)
  }

  private fun absDist(dx: Float, dy: Float, dz: Float): Float = sqrt(dx * dx + dy * dy + dz * dz)

  private fun moveEntityWithTerrain(e: WorldEntity, world: VoxelWorld, dt: Float, canJump: Boolean) {
    e.vy -= 22f * dt
    val nx = e.x + e.vx * dt
    val nz = e.z + e.vz * dt
    val footY = floor(e.y).toInt()
    val aheadX = floor(nx).toInt()
    val aheadZ = floor(nz).toInt()

    val blockedLow = world.getBlock(aheadX, footY, aheadZ).isSolid
    val blockedHigh = world.getBlock(aheadX, footY + 1, aheadZ).isSolid
    val avoidLava = world.getBlock(aheadX, footY - 1, aheadZ) == BlockType.LAVA

    if (!avoidLava) {
      if (!blockedLow && !blockedHigh) {
        e.x = nx
        e.z = nz
      } else if (canJump && blockedLow && !blockedHigh && !world.getBlock(aheadX, footY + 2, aheadZ).isSolid) {
        // Pathfinding auto step-up jump
        e.vy = 7.2f
        e.x = nx
        e.z = nz
      } else {
        // Steer tangent to avoid getting stuck
        val altVx = -e.vz
        val altVz = e.vx
        e.vx = altVx
        e.vz = altVz
      }
    } else {
      e.vx = -e.vx
      e.vz = -e.vz
    }

    val ny = e.y + e.vy * dt
    val groundY = floor(ny).toInt()
    if (e.vy <= 0f && world.getBlock(floor(e.x).toInt(), groundY, floor(e.z).toInt()).isSolid) {
      e.y = groundY + 1f
      e.vy = 0f
    } else {
      e.y = ny.coerceAtLeast(1f)
    }
  }
}
