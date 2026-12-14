package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.TexturePackType
import kotlin.math.abs

object TextureAtlasGenerator {
  const val TILES_PER_ROW = 8
  const val TILE_SIZE = 16
  const val ATLAS_SIZE = TILES_PER_ROW * TILE_SIZE // 128x128

  fun generateAtlas(pack: TexturePackType): Bitmap {
    val bmp = Bitmap.createBitmap(ATLAS_SIZE, ATLAS_SIZE, Bitmap.Config.ARGB_8888)
    for (tileIdx in 0 until 64) {
      val tx = (tileIdx % TILES_PER_ROW) * TILE_SIZE
      val ty = (tileIdx / TILES_PER_ROW) * TILE_SIZE
      for (px in 0 until TILE_SIZE) {
        for (py in 0 until TILE_SIZE) {
          val color = sampleTilePixel(tileIdx, px, py, pack)
          bmp.setPixel(tx + px, ty + py, color)
        }
      }
    }
    return bmp
  }

  private fun noise(tile: Int, x: Int, y: Int, pack: TexturePackType): Int {
    val step = if (pack == TexturePackType.PIXEL_RETRO) 2 else 1
    val sx = x / step
    val sy = y / step
    val h = ((tile * 73856093) xor (sx * 19349663) xor (sy * 83492791)) and 0xFF
    return (h % 32) - 16
  }

  private fun shift(base: Int, delta: Int, pack: TexturePackType): Int {
    val boost = when (pack) {
      TexturePackType.VIVID_HD -> 1.12f
      TexturePackType.CYBER_CIRCUIT -> 0.85f
      else -> 1.0f
    }
    val r = ((Color.red(base) * boost).toInt() + delta).coerceIn(0, 255)
    val g = ((Color.green(base) * boost).toInt() + delta).coerceIn(0, 255)
    val b = ((Color.blue(base) * boost).toInt() + delta).coerceIn(0, 255)
    return Color.argb(Color.alpha(base), r, g, b)
  }

  private fun sampleTilePixel(tile: Int, x: Int, y: Int, pack: TexturePackType): Int {
    val n = noise(tile, x, y, pack)
    val border = x == 0 || y == 0 || x == 15 || y == 15
    return when (tile) {
      0 -> shift(Color.rgb(92, 178, 68), n, pack) // Grass top
      1 -> if (y < 4 + (abs(x * 3) % 3)) shift(Color.rgb(88, 170, 64), n, pack) else shift(Color.rgb(134, 96, 67), n, pack) // Grass side
      2 -> shift(Color.rgb(134, 96, 67), n, pack) // Dirt
      3 -> shift(Color.rgb(125, 130, 134), n, pack) // Stone
      4 -> shift(Color.rgb(108, 112, 118), if ((x + y) % 5 == 0) -24 else n, pack) // Cobble
      5 -> shift(if (x in 3..12 && y in 3..12) Color.rgb(184, 146, 94) else Color.rgb(92, 66, 40), n, pack) // Log top
      6 -> shift(if (x % 4 == 0) Color.rgb(74, 52, 32) else Color.rgb(104, 74, 45), n / 2, pack) // Log side
      7 -> shift(if (y % 4 == 0) Color.rgb(142, 106, 62) else Color.rgb(176, 135, 82), n / 2, pack) // Planks
      8 -> shift(if ((x + y) % 3 == 0) Color.rgb(52, 128, 44) else Color.rgb(74, 158, 58), n, pack) // Leaves
      9 -> shift(Color.rgb(228, 212, 154), n / 2, pack) // Sand
      10 -> shift(if (y < 4) Color.rgb(220, 200, 142) else Color.rgb(202, 178, 118), n / 2, pack) // Sandstone
      11 -> Color.argb(185, 42, 128 + (n / 2), 232) // Water
      12 -> shift(Color.rgb(236, 244, 250), n / 3, pack) // Snow
      13 -> if (border || (x == y && x in 4..7)) Color.argb(210, 188, 232, 248) else Color.argb(72, 165, 220, 245) // Glass
      14 -> if (y % 4 == 0 || ((x + (y / 4) * 4) % 8 == 0)) Color.rgb(198, 194, 186) else shift(Color.rgb(156, 68, 52), n, pack) // Bricks
      15 -> shift(Color.rgb(42, 42, 48), n * 2, pack) // Bedrock
      16 -> if (x in 4..11 && y in 4..11 && (x + y) % 3 == 0) Color.rgb(30, 32, 36) else shift(Color.rgb(125, 130, 134), n, pack) // Coal ore
      17 -> if (x in 4..11 && y in 4..11 && (x * y) % 5 == 0) Color.rgb(212, 172, 138) else shift(Color.rgb(125, 130, 134), n, pack) // Iron ore
      18 -> if (x in 4..11 && y in 4..11 && (x + y * 2) % 4 == 0) Color.rgb(245, 206, 56) else shift(Color.rgb(125, 130, 134), n, pack) // Gold ore
      19 -> if (x in 4..11 && y in 4..11 && (x + y) % 3 == 0) Color.rgb(66, 232, 224) else shift(Color.rgb(125, 130, 134), n, pack) // Diamond ore
      20 -> if (x in 4..11 && y in 4..11 && (x + y) % 3 == 0) Color.rgb(52, 224, 108) else shift(Color.rgb(125, 130, 134), n, pack) // Emerald ore
      21 -> shift(if ((x + y) % 5 == 0) Color.rgb(62, 34, 92) else Color.rgb(28, 20, 42), n, pack) // Obsidian
      22 -> shift(Color.rgb(112, 42, 38), n, pack) // Netherrack
      23 -> shift(Color.rgb(64, 62, 70), n, pack) // Basalt
      24 -> shift(Color.rgb(246, 204, 92), n * 2, pack) // Glowstone
      25 -> Color.rgb(242, 98 + abs(n), 22) // Lava
      26 -> Color.argb(215, 168, 46, 245) // Infernal Portal
      27 -> shift(Color.rgb(220, 222, 166), n, pack) // End Stone
      28 -> shift(Color.rgb(186, 98, 248), n * 2, pack) // Void Crystal
      29 -> shift(if (border) Color.rgb(138, 86, 152) else Color.rgb(174, 118, 188), n / 2, pack) // Purpur
      30 -> Color.argb(225, 36, 210, 220) // Void Portal
      31 -> if (x in 6..9 && y in 3..6) Color.rgb(255, 216, 68) else if (x in 7..8 && y >= 7) Color.rgb(142, 94, 48) else Color.argb(0, 0, 0, 0) // Torch
      32 -> if (border) Color.rgb(118, 78, 42) else if (x % 4 == 0 || y % 4 == 0) Color.rgb(88, 56, 30) else Color.rgb(186, 144, 90) // Crafting top
      33 -> if (y < 4) Color.rgb(126, 86, 46) else if (x in 5..10 && y in 5..11) Color.rgb(180, 184, 190) else Color.rgb(162, 120, 72) // Crafting side
      34 -> if (x in 4..11 && y in 9..13) Color.rgb(242, 120, 32) else shift(Color.rgb(110, 114, 118), n, pack) // Furnace front
      35 -> if (border) Color.rgb(112, 74, 34) else Color.rgb(172, 124, 62) // Chest top
      36 -> if (x in 7..8 && y in 4..7) Color.rgb(235, 200, 74) else if (border) Color.rgb(112, 74, 34) else Color.rgb(164, 116, 56) // Chest front
      37 -> if (x in 4..11 && y in 4..11) Color.rgb(198, 42, 62) else Color.rgb(34, 24, 52) // Enchant table top
      38 -> if (y < 4) Color.rgb(182, 42, 58) else Color.rgb(32, 22, 48) // Enchant side
      39 -> if (x in 6..9 || y in 12..15) Color.rgb(220, 182, 64) else Color.argb(0, 0, 0, 0) // Brewing stand
      40 -> if (x % 3 == 0 && y > 4) Color.rgb(212, 188, 62) else Color.argb(0, 0, 0, 0) // Wheat crop
      41 -> if (y % 3 == 0) Color.rgb(84, 54, 30) else Color.rgb(112, 76, 44) // Farmland
      42 -> if (x in 6..9 || y in 6..9) Color.rgb(235, 48, 38) else Color.argb(0, 0, 0, 0) // Energy wire
      43 -> if (x in 6..9 && y in 3..6) Color.rgb(255, 64, 48) else if (x in 7..8 && y >= 7) Color.rgb(142, 94, 48) else Color.argb(0, 0, 0, 0) // Energy torch
      44 -> if (x in 6..9 && y in 4..12) Color.rgb(172, 128, 72) else Color.rgb(108, 112, 116) // Lever
      45 -> shift(Color.rgb(162, 166, 174), n, pack) // Pressure plate
      46 -> if (border) Color.rgb(154, 116, 68) else Color.rgb(192, 148, 92) // Piston top
      47 -> if (y < 4) Color.rgb(174, 134, 80) else if (y in 6..8) Color.rgb(218, 52, 42) else Color.rgb(116, 120, 126) // Piston side
      48 -> if (x in 5..10 && y in 5..10) Color.rgb(28, 28, 32) else shift(Color.rgb(112, 116, 120), n, pack) // Dispenser
      49 -> if (y in 6..9 && x in 6..9) Color.rgb(235, 58, 48) else Color.rgb(92, 96, 102) // Observer top
      50 -> if (x in 5..10 && y in 4..7) Color.rgb(245, 245, 245) else shift(Color.rgb(88, 92, 98), n, pack) // Observer face
      51 -> if (x in 3..12 && y in 3..12) Color.rgb(42, 46, 52) else Color.rgb(98, 104, 112) // Hopper top
      52 -> shift(Color.rgb(86, 92, 102), n, pack) // Hopper side
      53 -> if (border) Color.rgb(110, 74, 44) else Color.rgb(218, 152, 62) // Redstone lamp
      54 -> shift(Color.rgb(198, 48, 38), n, pack) // TNT top
      55 -> if (y in 5..10) Color.rgb(238, 234, 224) else Color.rgb(202, 44, 34) // TNT side
      56 -> if (x == 3 || x == 12) Color.rgb(184, 190, 198) else if (y % 4 == 1) Color.rgb(138, 96, 52) else Color.argb(0, 0, 0, 0) // Rail
      57 -> if (x == 3 || x == 12) Color.rgb(245, 202, 54) else if (y % 4 == 1) Color.rgb(212, 44, 38) else Color.argb(0, 0, 0, 0) // Powered Rail
      else -> shift(Color.rgb(180, 180, 180), n, pack)
    }.let { raw ->
      if (pack == TexturePackType.CYBER_CIRCUIT && tile in 38..49) {
        // Neon cyan/magenta energy accent in Cyber pack
        Color.argb(Color.alpha(raw), (Color.red(raw) / 2), 235, 245)
      } else raw
    }
  }
}
