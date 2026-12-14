package com.example.engine

import com.example.data.model.DimensionType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class BiomeType(val label: String) {
  PLAINS("Pradera"),
  FOREST("Bosque"),
  DESERT("Desierto"),
  MOUNTAINS("Montañas"),
  OCEAN("Océano"),
  INFERNAL_WASTES("Yermo Infernal"),
  VOID_PLAINS("Planicie del Vacío"),
  PURPUR_CITADEL("Ciudadela Purpur"),
}

class WorldGenerator(private val seed: Long) {

  private fun hash2(x: Int, z: Int): Float {
    var h = (x.toLong() * 374761393L) xor (z.toLong() * 668265263L) xor (seed * 1442695040888963407L)
    h = (h xor (h ushr 13)) * 1274126177L
    return ((h xor (h ushr 16)) and 0x7FFFFFFFL).toFloat() / 2147483647f
  }

  private fun hash3(x: Int, y: Int, z: Int): Float {
    var h = (x.toLong() * 374761393L) xor (y.toLong() * 982451653L) xor (z.toLong() * 668265263L) xor seed
    h = (h xor (h ushr 13)) * 1274126177L
    return ((h xor (h ushr 16)) and 0x7FFFFFFFL).toFloat() / 2147483647f
  }

  private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

  private fun valueNoise2D(x: Float, z: Float): Float {
    val ix = floor(x).toInt()
    val iz = floor(z).toInt()
    val fx = smoothstep(x - ix)
    val fz = smoothstep(z - iz)
    val a = hash2(ix, iz)
    val b = hash2(ix + 1, iz)
    val c = hash2(ix, iz + 1)
    val d = hash2(ix + 1, iz + 1)
    val ab = a + (b - a) * fx
    val cd = c + (d - c) * fx
    return ab + (cd - ab) * fz
  }

  private fun fbm2D(x: Float, z: Float, octaves: Int = 3): Float {
    var sum = 0f
    var amp = 0.5f
    var freq = 1f
    var norm = 0f
    for (i in 0 until octaves) {
      sum += valueNoise2D(x * freq, z * freq) * amp
      norm += amp
      amp *= 0.5f
      freq *= 2.03f
    }
    return sum / norm
  }

  fun biomeAt(wx: Int, wz: Int, dimension: DimensionType): BiomeType {
    return when (dimension) {
      DimensionType.INFERNAL -> BiomeType.INFERNAL_WASTES
      DimensionType.VOID_END -> {
        val dist = sqrt((wx * wx + wz * wz).toFloat())
        if (dist > 34f && hash2(wx shr 4, wz shr 4) > 0.5f) BiomeType.PURPUR_CITADEL
        else BiomeType.VOID_PLAINS
      }
      DimensionType.OVERWORLD -> {
        val temp = fbm2D(wx * 0.015f + 13.7f, wz * 0.015f - 9.1f, 2)
        val elev = fbm2D(wx * 0.02f - 4.3f, wz * 0.02f + 19.2f, 3)
        when {
          elev < 0.30f -> BiomeType.OCEAN
          elev > 0.72f -> BiomeType.MOUNTAINS
          temp > 0.65f -> BiomeType.DESERT
          temp < 0.45f -> BiomeType.FOREST
          else -> BiomeType.PLAINS
        }
      }
    }
  }

  fun surfaceHeight(wx: Int, wz: Int, dimension: DimensionType): Int {
    return when (dimension) {
      DimensionType.OVERWORLD -> {
        val elev = fbm2D(wx * 0.02f - 4.3f, wz * 0.02f + 19.2f, 3)
        val detail = fbm2D(wx * 0.06f, wz * 0.06f, 2)
        val raw = when {
          elev < 0.30f -> 10 + (elev / 0.30f * 6f).toInt()
          elev > 0.72f -> 22 + ((elev - 0.72f) / 0.28f * 18f).toInt()
          else -> 16 + ((elev - 0.30f) / 0.42f * 8f).toInt()
        }
        (raw + (detail * 4f).toInt()).coerceIn(6, Chunk.HEIGHT - 16)
      }
      DimensionType.INFERNAL -> {
        val n = fbm2D(wx * 0.04f, wz * 0.04f, 3)
        14 + (n * 12f).toInt()
      }
      DimensionType.VOID_END -> {
        val dist = sqrt((wx * wx + wz * wz).toFloat())
        val n = fbm2D(wx * 0.05f, wz * 0.05f, 2)
        if (dist < 28f) {
          18 + (n * 5f).toInt()
        } else {
          // Outer expanded Void islands
          val island = fbm2D(wx * 0.035f + 50f, wz * 0.035f - 25f, 2)
          if (island > 0.52f) 18 + ((island - 0.52f) * 24f).toInt() else -1
        }
      }
    }
  }

  fun generateChunk(cx: Int, cz: Int, dimension: DimensionType): Chunk {
    val chunk = Chunk(cx, cz)
    val baseX = cx * Chunk.SIZE
    val baseZ = cz * Chunk.SIZE
    val seaLevel = 16

    for (lx in 0 until Chunk.SIZE) {
      for (lz in 0 until Chunk.SIZE) {
        val wx = baseX + lx
        val wz = baseZ + lz
        val biome = biomeAt(wx, wz, dimension)
        val h = surfaceHeight(wx, wz, dimension)

        when (dimension) {
          DimensionType.OVERWORLD -> {
            for (y in 0 until Chunk.HEIGHT) {
              val block = when {
                y == 0 -> BlockType.BEDROCK
                y <= h -> {
                  // Cave carving
                  val cave = sin(wx * 0.16) * sin(y * 0.22) * sin(wz * 0.16)
                  if (y in 3 until (h - 2) && cave > 0.48) {
                    BlockType.AIR
                  } else if (y == h) {
                    when {
                      h < seaLevel -> BlockType.SAND
                      biome == BiomeType.DESERT -> BlockType.SAND
                      biome == BiomeType.MOUNTAINS && h >= 28 -> BlockType.SNOW
                      else -> BlockType.GRASS
                    }
                  } else if (y >= h - 3) {
                    if (biome == BiomeType.DESERT) BlockType.SANDSTONE else BlockType.DIRT
                  } else {
                    val oreRoll = hash3(wx, y, wz)
                    when {
                      y <= 10 && oreRoll > 0.985f -> BlockType.DIAMOND_ORE
                      y <= 14 && oreRoll > 0.978f -> BlockType.EMERALD_ORE
                      y <= 18 && oreRoll > 0.968f -> BlockType.GOLD_ORE
                      y <= 26 && oreRoll > 0.945f -> BlockType.IRON_ORE
                      oreRoll > 0.925f -> BlockType.COAL_ORE
                      else -> BlockType.STONE
                    }
                  }
                }
                y <= seaLevel -> BlockType.WATER
                else -> BlockType.AIR
              }
              chunk.setBlockLocal(lx, y, lz, block.id)
            }

            // Trees on Grass above sea level
            if (h >= seaLevel + 1 && (biome == BiomeType.FOREST || biome == BiomeType.PLAINS)) {
              val treeRoll = hash2(wx, wz)
              val threshold = if (biome == BiomeType.FOREST) 0.955f else 0.992f
              if (treeRoll > threshold && lx in 2..13 && lz in 2..13 && h + 7 < Chunk.HEIGHT) {
                placeTree(chunk, lx, h + 1, lz)
              }
            }
          }

          DimensionType.INFERNAL -> {
            for (y in 0 until Chunk.HEIGHT) {
              val block = when {
                y == 0 || y >= Chunk.HEIGHT - 2 -> BlockType.BEDROCK
                y >= Chunk.HEIGHT - 6 -> {
                  if (hash3(wx, y, wz) > 0.92f) BlockType.GLOWSTONE else BlockType.NETHERRACK
                }
                y <= h -> {
                  val r = hash3(wx, y, wz)
                  when {
                    y == h && r > 0.94f -> BlockType.GLOWSTONE
                    r > 0.96f -> BlockType.GOLD_ORE
                    y <= 8 -> BlockType.BASALT
                    else -> BlockType.NETHERRACK
                  }
                }
                y <= 15 -> BlockType.LAVA
                else -> BlockType.AIR
              }
              chunk.setBlockLocal(lx, y, lz, block.id)
            }
          }

          DimensionType.VOID_END -> {
            for (y in 0 until Chunk.HEIGHT) {
              if (y == 0) {
                chunk.setBlockLocal(lx, y, lz, BlockType.AIR.id)
              } else if (h > 0 && y in 12..h) {
                val block = when {
                  y == h && biome == BiomeType.PURPUR_CITADEL -> BlockType.PURPUR_BLOCK
                  y == h && hash2(wx, wz) > 0.95f -> BlockType.VOID_CRYSTAL_BLOCK
                  else -> BlockType.END_STONE
                }
                chunk.setBlockLocal(lx, y, lz, block.id)
              } else {
                chunk.setBlockLocal(lx, y, lz, BlockType.AIR.id)
              }
            }
          }
        }
      }
    }

    // Natural Structures per chunk
    when (dimension) {
      DimensionType.OVERWORLD -> generateOverworldStructures(chunk, cx, cz)
      DimensionType.INFERNAL -> generateInfernalStructures(chunk, cx, cz)
      DimensionType.VOID_END -> generateVoidStructures(chunk, cx, cz)
    }

    return chunk
  }

  private fun placeTree(chunk: Chunk, lx: Int, baseY: Int, lz: Int) {
    val trunkH = 4
    for (dy in 0 until trunkH) {
      chunk.setBlockLocal(lx, baseY + dy, lz, BlockType.WOOD_LOG.id)
    }
    for (dx in -2..2) {
      for (dz in -2..2) {
        for (dy in 2..4) {
          if (abs(dx) == 2 && abs(dz) == 2 && dy == 4) continue
          val nx = lx + dx
          val nz = lz + dz
          val ny = baseY + dy
          if (nx in 0 until Chunk.SIZE && nz in 0 until Chunk.SIZE && ny < Chunk.HEIGHT) {
            if (chunk.getBlockLocal(nx, ny, nz) == BlockType.AIR.id) {
              chunk.setBlockLocal(nx, ny, nz, BlockType.LEAVES.id)
            }
          }
        }
      }
    }
  }

  private fun generateOverworldStructures(chunk: Chunk, cx: Int, cz: Int) {
    // Spawn Starter Village at chunk (1, 0) & Stronghold Portal at chunk (0, 2) & Desert Temple / Mineshaft
    if (cx == 1 && cz == 0) {
      val sy = 19
      // Flatten & build Village House + Farm + Crafting Station
      for (x in 3..11) for (z in 3..11) {
        for (y in 16..sy) chunk.setBlockLocal(x, y, z, BlockType.COBBLESTONE.id)
        for (y in (sy + 1)..(sy + 7)) chunk.setBlockLocal(x, y, z, BlockType.AIR.id)
      }
      for (x in 4..9) for (z in 4..9) {
        val isWall = x == 4 || x == 9 || z == 4 || z == 9
        for (dy in 1..3) {
          if (isWall) {
            val isDoor = z == 4 && x in 6..7 && dy <= 2
            val isWin = (x == 4 || x == 9) && z == 6 && dy == 2
            chunk.setBlockLocal(
              x, sy + dy, z,
              when {
                isDoor -> BlockType.AIR.id
                isWin -> BlockType.GLASS.id
                else -> BlockType.PLANKS.id
              }
            )
          }
        }
        chunk.setBlockLocal(x, sy + 4, z, BlockType.WOOD_LOG.id)
      }
      chunk.setBlockLocal(5, sy + 1, 8, BlockType.CRAFTING_TABLE.id)
      chunk.setBlockLocal(6, sy + 1, 8, BlockType.FURNACE.id)
      chunk.setBlockLocal(7, sy + 1, 8, BlockType.CHEST.id)
      chunk.setBlockLocal(8, sy + 1, 8, BlockType.TORCH.id)
      // Wheat farm outside
      for (fx in 11..13) for (fz in 5..8) {
        chunk.setBlockLocal(fx, sy, fz, BlockType.FARMLAND.id)
        chunk.setBlockLocal(fx, sy + 1, fz, BlockType.WHEAT_CROP.id)
      }
    } else if (cx == 0 && cz == 2) {
      // Stronghold with Void Portal & Enchanting Table
      val sy = 18
      for (x in 4..11) for (z in 4..11) {
        for (y in 14..sy) chunk.setBlockLocal(x, y, z, BlockType.BRICKS.id)
        for (y in (sy + 1)..(sy + 6)) chunk.setBlockLocal(x, y, z, BlockType.AIR.id)
      }
      for (x in 6..9) for (z in 6..9) {
        val edge = x == 6 || x == 9 || z == 6 || z == 9
        chunk.setBlockLocal(x, sy + 1, z, if (edge) BlockType.OBSIDIAN.id else BlockType.PORTAL_VOID.id)
      }
      chunk.setBlockLocal(5, sy + 1, 5, BlockType.ENCHANT_TABLE.id)
      chunk.setBlockLocal(10, sy + 1, 5, BlockType.TORCH.id)
      chunk.setBlockLocal(10, sy + 1, 10, BlockType.CHEST.id)
    } else if (cx == -1 && cz == 0) {
      // Automated Redstone Starter Showcase + Minecart Track + Infernal Portal!
      val sy = 19
      for (x in 3..12) for (z in 3..12) {
        for (y in 15..sy) chunk.setBlockLocal(x, y, z, BlockType.STONE.id)
        for (y in (sy + 1)..(sy + 7)) chunk.setBlockLocal(x, y, z, BlockType.AIR.id)
      }
      // Infernal Obsidian Portal Frame
      for (py in 1..4) {
        chunk.setBlockLocal(5, sy + py, 4, BlockType.OBSIDIAN.id)
        chunk.setBlockLocal(8, sy + py, 4, BlockType.OBSIDIAN.id)
      }
      for (px in 5..8) {
        chunk.setBlockLocal(px, sy + 1, 4, BlockType.OBSIDIAN.id)
        chunk.setBlockLocal(px, sy + 5, 4, BlockType.OBSIDIAN.id)
      }
      for (px in 6..7) for (py in 2..4) {
        chunk.setBlockLocal(px, sy + py, 4, BlockType.PORTAL_INFERNAL.id)
      }
      // Working Redstone Circuit: Lever -> Wire -> Lamp & Piston + Rail line
      chunk.setBlockLocal(4, sy + 1, 8, BlockType.LEVER.id)
      chunk.setBlockLocal(5, sy + 1, 8, BlockType.ENERGY_WIRE.id)
      chunk.setBlockLocal(6, sy + 1, 8, BlockType.ENERGY_WIRE.id)
      chunk.setBlockLocal(7, sy + 1, 8, BlockType.REDSTONE_LAMP.id)
      chunk.setBlockLocal(8, sy + 1, 8, BlockType.PISTON.id)
      for (rx in 3..12) {
        chunk.setBlockLocal(rx, sy + 1, 10, if (rx % 4 == 0) BlockType.POWERED_RAIL.id else BlockType.RAIL.id)
      }
    } else if (abs(cx) >= 2 && hash2(cx, cz) > 0.85f) {
      // Procedural Temple / Mineshaft ruin
      val sy = surfaceHeight(cx * 16 + 8, cz * 16 + 8, DimensionType.OVERWORLD).coerceIn(17, 30)
      for (x in 5..10) for (z in 5..10) {
        chunk.setBlockLocal(x, sy, z, BlockType.SANDSTONE.id)
        val wall = x == 5 || x == 10 || z == 5 || z == 10
        if (wall) {
          chunk.setBlockLocal(x, sy + 1, z, BlockType.SANDSTONE.id)
          chunk.setBlockLocal(x, sy + 2, z, BlockType.SANDSTONE.id)
        }
      }
      chunk.setBlockLocal(7, sy + 1, 7, BlockType.CHEST.id)
      chunk.setBlockLocal(8, sy + 1, 7, BlockType.TNT.id)
      chunk.setBlockLocal(8, sy + 1, 8, BlockType.PRESSURE_PLATE.id)
    }
  }

  private fun generateInfernalStructures(chunk: Chunk, cx: Int, cz: Int) {
    if (cx == 0 && cz == 0) {
      val sy = 20
      for (x in 3..12) for (z in 3..12) {
        for (y in 16..sy) chunk.setBlockLocal(x, y, z, BlockType.BASALT.id)
        for (y in (sy + 1)..(sy + 7)) chunk.setBlockLocal(x, y, z, BlockType.AIR.id)
      }
      for (py in 1..4) {
        chunk.setBlockLocal(5, sy + py, 5, BlockType.OBSIDIAN.id)
        chunk.setBlockLocal(8, sy + py, 5, BlockType.OBSIDIAN.id)
      }
      for (px in 5..8) {
        chunk.setBlockLocal(px, sy + 1, 5, BlockType.OBSIDIAN.id)
        chunk.setBlockLocal(px, sy + 5, 5, BlockType.OBSIDIAN.id)
      }
      for (px in 6..7) for (py in 2..4) {
        chunk.setBlockLocal(px, sy + py, 5, BlockType.PORTAL_INFERNAL.id)
      }
      chunk.setBlockLocal(10, sy + 1, 8, BlockType.BREWING_STAND.id)
      chunk.setBlockLocal(10, sy + 1, 9, BlockType.CHEST.id)
      chunk.setBlockLocal(4, sy + 1, 10, BlockType.GLOWSTONE.id)
    }
  }

  private fun generateVoidStructures(chunk: Chunk, cx: Int, cz: Int) {
    if (cx == 0 && cz == 0) {
      val sy = 21
      for (x in 4..11) for (z in 4..11) {
        chunk.setBlockLocal(x, sy, z, BlockType.END_STONE.id)
      }
      // Return Portal
      for (x in 6..9) for (z in 6..9) {
        val edge = x == 6 || x == 9 || z == 6 || z == 9
        chunk.setBlockLocal(x, sy + 1, z, if (edge) BlockType.OBSIDIAN.id else BlockType.PORTAL_VOID.id)
      }
      // 4 Obsidian Crystal Pillars
      val pillars = listOf(3 to 3, 12 to 3, 3 to 12, 12 to 12)
      for ((px, pz) in pillars) {
        for (py in (sy + 1)..(sy + 8)) {
          chunk.setBlockLocal(px, py, pz, BlockType.OBSIDIAN.id)
        }
        chunk.setBlockLocal(px, sy + 9, pz, BlockType.VOID_CRYSTAL_BLOCK.id)
      }
    } else if (abs(cx) >= 2 && hash2(cx, cz) > 0.7f) {
      // Expanded Void Citadel Spire
      val sy = 22
      for (x in 5..10) for (z in 5..10) {
        chunk.setBlockLocal(x, sy, z, BlockType.PURPUR_BLOCK.id)
        if (x == 5 || x == 10 || z == 5 || z == 10) {
          for (dy in 1..4) chunk.setBlockLocal(x, sy + dy, z, BlockType.PURPUR_BLOCK.id)
        }
      }
      chunk.setBlockLocal(7, sy + 1, 7, BlockType.CHEST.id)
      chunk.setBlockLocal(8, sy + 1, 8, BlockType.VOID_CRYSTAL_BLOCK.id)
    }
  }
}
