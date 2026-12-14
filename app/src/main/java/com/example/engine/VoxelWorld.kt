package com.example.engine

import com.example.data.model.DimensionType
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sign

data class BlockPos(val x: Int, val y: Int, val z: Int)

data class RaycastHit(
  val pos: BlockPos,
  val adjacent: BlockPos,
  val block: BlockType,
  val distance: Float,
)

class Chunk(val cx: Int, val cz: Int) {
  companion object {
    const val SIZE = 16
    const val HEIGHT = 64
  }

  val blocks = ByteArray(SIZE * HEIGHT * SIZE)
  val meta = ByteArray(SIZE * HEIGHT * SIZE)
  @Volatile var dirty: Boolean = true

  private fun index(lx: Int, y: Int, lz: Int): Int = (y * SIZE + lz) * SIZE + lx

  fun getBlockLocal(lx: Int, y: Int, lz: Int): Int {
    if (lx !in 0 until SIZE || y !in 0 until HEIGHT || lz !in 0 until SIZE) return BlockType.AIR.id
    return blocks[index(lx, y, lz)].toInt() and 0xFF
  }

  fun setBlockLocal(lx: Int, y: Int, lz: Int, id: Int, metaVal: Int = 0) {
    if (lx !in 0 until SIZE || y !in 0 until HEIGHT || lz !in 0 until SIZE) return
    val idx = index(lx, y, lz)
    blocks[idx] = id.toByte()
    meta[idx] = metaVal.toByte()
    dirty = true
  }

  fun getMetaLocal(lx: Int, y: Int, lz: Int): Int {
    if (lx !in 0 until SIZE || y !in 0 until HEIGHT || lz !in 0 until SIZE) return 0
    return meta[index(lx, y, lz)].toInt() and 0xFF
  }

  fun setMetaLocal(lx: Int, y: Int, lz: Int, value: Int) {
    if (lx !in 0 until SIZE || y !in 0 until HEIGHT || lz !in 0 until SIZE) return
    meta[index(lx, y, lz)] = value.toByte()
    dirty = true
  }
}

class VoxelWorld(
  val seed: Long,
  var dimension: DimensionType = DimensionType.OVERWORLD,
) {
  private var generator = WorldGenerator(seed)
  val chunks = ConcurrentHashMap<Long, Chunk>()
  val modifiedBlocks = ConcurrentHashMap<BlockPos, Pair<Int, Int>>()

  private fun chunkKey(cx: Int, cz: Int): Long =
    (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

  fun switchDimension(newDimension: DimensionType) {
    if (dimension == newDimension) return
    dimension = newDimension
    chunks.clear()
    modifiedBlocks.clear()
  }

  fun getOrGenerateChunk(cx: Int, cz: Int): Chunk {
    val key = chunkKey(cx, cz)
    return chunks[key] ?: synchronized(this) {
      chunks[key] ?: generator.generateChunk(cx, cz, dimension).also { chunk ->
        // Apply any persisted modifications belonging to this chunk
        val baseX = cx * Chunk.SIZE
        val baseZ = cz * Chunk.SIZE
        modifiedBlocks.forEach { (pos, data) ->
          if (pos.x in baseX until (baseX + Chunk.SIZE) && pos.z in baseZ until (baseZ + Chunk.SIZE)) {
            chunk.setBlockLocal(pos.x - baseX, pos.y, pos.z - baseZ, data.first, data.second)
          }
        }
        chunks[key] = chunk
      }
    }
  }

  fun getChunkIfLoaded(cx: Int, cz: Int): Chunk? = chunks[chunkKey(cx, cz)]

  fun getBlockId(wx: Int, wy: Int, wz: Int): Int {
    if (wy !in 0 until Chunk.HEIGHT) return BlockType.AIR.id
    val cx = Math.floorDiv(wx, Chunk.SIZE)
    val cz = Math.floorDiv(wz, Chunk.SIZE)
    val chunk = getChunkIfLoaded(cx, cz) ?: return BlockType.AIR.id
    val lx = Math.floorMod(wx, Chunk.SIZE)
    val lz = Math.floorMod(wz, Chunk.SIZE)
    return chunk.getBlockLocal(lx, wy, lz)
  }

  fun getBlock(wx: Int, wy: Int, wz: Int): BlockType = BlockType.fromId(getBlockId(wx, wy, wz))

  fun getMeta(wx: Int, wy: Int, wz: Int): Int {
    if (wy !in 0 until Chunk.HEIGHT) return 0
    val cx = Math.floorDiv(wx, Chunk.SIZE)
    val cz = Math.floorDiv(wz, Chunk.SIZE)
    val chunk = getChunkIfLoaded(cx, cz) ?: return 0
    return chunk.getMetaLocal(Math.floorMod(wx, Chunk.SIZE), wy, Math.floorMod(wz, Chunk.SIZE))
  }

  fun setBlock(wx: Int, wy: Int, wz: Int, type: BlockType, metaVal: Int = 0, recordDelta: Boolean = true) {
    if (wy !in 1 until Chunk.HEIGHT) return
    val cx = Math.floorDiv(wx, Chunk.SIZE)
    val cz = Math.floorDiv(wz, Chunk.SIZE)
    val chunk = getOrGenerateChunk(cx, cz)
    val lx = Math.floorMod(wx, Chunk.SIZE)
    val lz = Math.floorMod(wz, Chunk.SIZE)
    chunk.setBlockLocal(lx, wy, lz, type.id, metaVal)
    if (recordDelta) {
      modifiedBlocks[BlockPos(wx, wy, wz)] = type.id to metaVal
    }
    // Mark neighbor chunks dirty for face culling at chunk borders
    if (lx == 0) getChunkIfLoaded(cx - 1, cz)?.dirty = true
    if (lx == Chunk.SIZE - 1) getChunkIfLoaded(cx + 1, cz)?.dirty = true
    if (lz == 0) getChunkIfLoaded(cx, cz - 1)?.dirty = true
    if (lz == Chunk.SIZE - 1) getChunkIfLoaded(cx, cz + 1)?.dirty = true
  }

  fun setMeta(wx: Int, wy: Int, wz: Int, value: Int) {
    if (wy !in 0 until Chunk.HEIGHT) return
    val cx = Math.floorDiv(wx, Chunk.SIZE)
    val cz = Math.floorDiv(wz, Chunk.SIZE)
    val chunk = getChunkIfLoaded(cx, cz) ?: return
    chunk.setMetaLocal(Math.floorMod(wx, Chunk.SIZE), wy, Math.floorMod(wz, Chunk.SIZE), value)
  }

  fun surfaceYAt(wx: Int, wz: Int): Int {
    val cx = Math.floorDiv(wx, Chunk.SIZE)
    val cz = Math.floorDiv(wz, Chunk.SIZE)
    getOrGenerateChunk(cx, cz)
    for (y in (Chunk.HEIGHT - 2) downTo 1) {
      val b = getBlock(wx, y, wz)
      if (b.isSolid) return y + 1
    }
    return 22
  }

  fun biomeAt(wx: Int, wz: Int): BiomeType = generator.biomeAt(wx, wz, dimension)

  /**
   * 3D DDA Raycast for exact block targeting.
   */
  fun raycast(
    ox: Float,
    oy: Float,
    oz: Float,
    dx: Float,
    dy: Float,
    dz: Float,
    maxDist: Float = 6.5f,
  ): RaycastHit? {
    var x = floor(ox).toInt()
    var y = floor(oy).toInt()
    var z = floor(oz).toInt()

    val stepX = sign(dx).toInt()
    val stepY = sign(dy).toInt()
    val stepZ = sign(dz).toInt()

    val tDeltaX = if (dx != 0f) abs(1f / dx) else 1e9f
    val tDeltaY = if (dy != 0f) abs(1f / dy) else 1e9f
    val tDeltaZ = if (dz != 0f) abs(1f / dz) else 1e9f

    var tMaxX = if (dx > 0f) (x + 1f - ox) * tDeltaX else if (dx < 0f) (ox - x) * tDeltaX else 1e9f
    var tMaxY = if (dy > 0f) (y + 1f - oy) * tDeltaY else if (dy < 0f) (oy - y) * tDeltaY else 1e9f
    var tMaxZ = if (dz > 0f) (z + 1f - oz) * tDeltaZ else if (dz < 0f) (oz - z) * tDeltaZ else 1e9f

    var lastX = x
    var lastY = y
    var lastZ = z
    var dist = 0f

    while (dist <= maxDist) {
      val block = getBlock(x, y, z)
      if (block != BlockType.AIR && !block.isLiquid) {
        return RaycastHit(
          pos = BlockPos(x, y, z),
          adjacent = BlockPos(lastX, lastY, lastZ),
          block = block,
          distance = dist,
        )
      }
      lastX = x
      lastY = y
      lastZ = z
      if (tMaxX < tMaxY && tMaxX < tMaxZ) {
        dist = tMaxX
        tMaxX += tDeltaX
        x += stepX
      } else if (tMaxY < tMaxZ) {
        dist = tMaxY
        tMaxY += tDeltaY
        y += stepY
      } else {
        dist = tMaxZ
        tMaxZ += tDeltaZ
        z += stepZ
      }
    }
    return null
  }

  /**
   * Propagate energy circuits (BFS up to 15 strength) around a coordinate
   * and trigger Pistons, Dispensers, Lamps, Powered Rails, and TNT.
   */
  fun updateCircuitsAround(
    center: BlockPos,
    onDispenserFire: (BlockPos) -> Unit = {},
    onExplode: (BlockPos) -> Unit = {},
  ) {
    val queue = ArrayDeque<Pair<BlockPos, Int>>()
    val visited = HashMap<BlockPos, Int>()
    val radius = 14

    // Clear wire/actuator power in local region first & seed active sources
    for (dx in -radius..radius) {
      for (dy in -4..4) {
        for (dz in -radius..radius) {
          val p = BlockPos(center.x + dx, (center.y + dy).coerceIn(1, Chunk.HEIGHT - 2), center.z + dz)
          val b = getBlock(p.x, p.y, p.z)
          if (!b.isCircuit) continue
          val m = getMeta(p.x, p.y, p.z)
          when (b) {
            BlockType.ENERGY_TORCH -> {
              visited[p] = 15
              queue.add(p to 15)
            }
            BlockType.LEVER, BlockType.PRESSURE_PLATE, BlockType.OBSERVER -> {
              if ((m and 1) != 0) {
                visited[p] = 15
                queue.add(p to 15)
              }
            }
            else -> {
              if (m != 0) setMeta(p.x, p.y, p.z, 0)
            }
          }
        }
      }
    }

    val dirs = arrayOf(
      BlockPos(1, 0, 0), BlockPos(-1, 0, 0),
      BlockPos(0, 1, 0), BlockPos(0, -1, 0),
      BlockPos(0, 0, 1), BlockPos(0, 0, -1),
    )

    while (queue.isNotEmpty()) {
      val (cur, power) = queue.removeFirst()
      if (power <= 1) continue
      for (d in dirs) {
        val nxt = BlockPos(cur.x + d.x, cur.y + d.y, cur.z + d.z)
        if (nxt.y !in 1 until Chunk.HEIGHT) continue
        val nb = getBlock(nxt.x, nxt.y, nxt.z)
        if (!nb.isCircuit) continue
        val nextPower = power - 1
        if ((visited[nxt] ?: 0) < nextPower) {
          visited[nxt] = nextPower
          when (nb) {
            BlockType.ENERGY_WIRE, BlockType.POWERED_RAIL -> {
              setMeta(nxt.x, nxt.y, nxt.z, nextPower)
              queue.add(nxt to nextPower)
            }
            BlockType.REDSTONE_LAMP -> {
              setMeta(nxt.x, nxt.y, nxt.z, nextPower)
            }
            BlockType.PISTON -> {
              val prev = getMeta(nxt.x, nxt.y, nxt.z)
              setMeta(nxt.x, nxt.y, nxt.z, 1)
              if (prev == 0) {
                // Push block above piston upward by 1
                val above = getBlock(nxt.x, nxt.y + 1, nxt.z)
                val above2 = getBlock(nxt.x, nxt.y + 2, nxt.z)
                if (above != BlockType.AIR && above != BlockType.BEDROCK && above2 == BlockType.AIR) {
                  setBlock(nxt.x, nxt.y + 2, nxt.z, above)
                  setBlock(nxt.x, nxt.y + 1, nxt.z, BlockType.AIR)
                }
              }
            }
            BlockType.DISPENSER -> {
              val prev = getMeta(nxt.x, nxt.y, nxt.z)
              setMeta(nxt.x, nxt.y, nxt.z, 1)
              if (prev == 0) onDispenserFire(nxt)
            }
            BlockType.TNT -> {
              onExplode(nxt)
            }
            else -> Unit
          }
        }
      }
    }
  }

  fun explodeAt(center: BlockPos, radius: Int = 2) {
    for (dx in -radius..radius) {
      for (dy in -radius..radius) {
        for (dz in -radius..radius) {
          if (dx * dx + dy * dy + dz * dz <= radius * radius + 1) {
            val px = center.x + dx
            val py = (center.y + dy).coerceIn(1, Chunk.HEIGHT - 2)
            val pz = center.z + dz
            val b = getBlock(px, py, pz)
            if (b != BlockType.BEDROCK && b != BlockType.OBSIDIAN && b != BlockType.PORTAL_INFERNAL && b != BlockType.PORTAL_VOID) {
              setBlock(px, py, pz, BlockType.AIR)
            }
          }
        }
      }
    }
  }

  fun encodeModifiedBlocks(maxEntries: Int = 3500): String {
    if (modifiedBlocks.isEmpty()) return ""
    val sb = StringBuilder()
    var count = 0
    for ((pos, pair) in modifiedBlocks) {
      if (count >= maxEntries) break
      if (count > 0) sb.append(';')
      sb.append(pos.x).append(',')
        .append(pos.y).append(',')
        .append(pos.z).append(',')
        .append(pair.first).append(',')
        .append(pair.second)
      count++
    }
    return sb.toString()
  }

  fun applyModifiedBlocks(encoded: String) {
    if (encoded.isBlank()) return
    val tokens = encoded.split(';')
    for (token in tokens) {
      val parts = token.split(',')
      if (parts.size < 4) continue
      val x = parts[0].toIntOrNull() ?: continue
      val y = parts[1].toIntOrNull() ?: continue
      val z = parts[2].toIntOrNull() ?: continue
      val id = parts[3].toIntOrNull() ?: continue
      val metaVal = parts.getOrNull(4)?.toIntOrNull() ?: 0
      val pos = BlockPos(x, y, z)
      modifiedBlocks[pos] = id to metaVal
      val cx = Math.floorDiv(x, Chunk.SIZE)
      val cz = Math.floorDiv(z, Chunk.SIZE)
      getChunkIfLoaded(cx, cz)?.setBlockLocal(
        Math.floorMod(x, Chunk.SIZE),
        y,
        Math.floorMod(z, Chunk.SIZE),
        id,
        metaVal,
      )
    }
  }
}
