package com.example.engine

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.data.model.DimensionType
import com.example.data.model.TexturePackType
import com.example.data.model.WeatherType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private class ChunkRenderBuffers(
  var opaqueVbo: Int = 0,
  var opaqueVertCount: Int = 0,
  var transVbo: Int = 0,
  var transVertCount: Int = 0,
)

private data class BuiltMeshData(
  val cx: Int,
  val cz: Int,
  val opaqueFloats: FloatArray,
  val transFloats: FloatArray,
)

class VoxelRenderer(
  private val world: VoxelWorld,
  private val entitySystem: EntitySystem,
) : GLSurfaceView.Renderer {

  private var programId = 0
  private var boxProgramId = 0
  private var textureId = 0

  private var uMvpLoc = 0
  private var uFogColorLoc = 0
  private var uFogDensityLoc = 0
  private var uTexLoc = 0
  private var aPosLoc = 0
  private var aUvLoc = 0
  private var aLightLoc = 0

  private var boxMvpLoc = 0
  private var boxColorLoc = 0
  private var boxPosLoc = 0

  private val projMatrix = FloatArray(16)
  private val viewMatrix = FloatArray(16)
  private val vpMatrix = FloatArray(16)
  private val modelMatrix = FloatArray(16)
  private val mvpMatrix = FloatArray(16)

  private val chunkBuffers = ConcurrentHashMap<Long, ChunkRenderBuffers>()
  private val pendingUploads = ConcurrentHashMap<Long, BuiltMeshData>()
  private val meshingInFlight = ConcurrentHashMap.newKeySet<Long>()
  private val meshScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private var unitCubeVbo = 0
  private var wireCubeVbo = 0

  @Volatile var camX = 8.5f
  @Volatile var camY = 24.5f
  @Volatile var camZ = 8.5f
  @Volatile var camYaw = 0f
  @Volatile var camPitch = -0.15f
  @Volatile var dayTimeTicks = 6000L
  @Volatile var weather = WeatherType.CLEAR
  @Volatile var renderDistance = 3
  @Volatile var targetBlock: BlockPos? = null
  @Volatile var showCircuitOverlay = false
  @Volatile var remotePlayers: List<RemoteLanPlayer> = emptyList()

  @Volatile private var pendingTexturePack: TexturePackType? = TexturePackType.CLASSIC
  private var currentTexturePack = TexturePackType.CLASSIC

  fun requestTexturePack(pack: TexturePackType) {
    if (pack != currentTexturePack) {
      pendingTexturePack = pack
    }
  }

  fun clearAllMeshes() {
    pendingUploads.clear()
    meshingInFlight.clear()
    chunkBuffers.clear()
  }

  private fun chunkKey(cx: Int, cz: Int): Long =
    (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glEnable(GLES20.GL_CULL_FACE)
    GLES20.glCullFace(GLES20.GL_BACK)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    programId = createProgram(WORLD_VERT_SHADER, WORLD_FRAG_SHADER)
    aPosLoc = GLES20.glGetAttribLocation(programId, "aPos")
    aUvLoc = GLES20.glGetAttribLocation(programId, "aUv")
    aLightLoc = GLES20.glGetAttribLocation(programId, "aLight")
    uMvpLoc = GLES20.glGetUniformLocation(programId, "uMvp")
    uFogColorLoc = GLES20.glGetUniformLocation(programId, "uFogColor")
    uFogDensityLoc = GLES20.glGetUniformLocation(programId, "uFogDensity")
    uTexLoc = GLES20.glGetUniformLocation(programId, "uTex")

    boxProgramId = createProgram(BOX_VERT_SHADER, BOX_FRAG_SHADER)
    boxPosLoc = GLES20.glGetAttribLocation(boxProgramId, "aPos")
    boxMvpLoc = GLES20.glGetUniformLocation(boxProgramId, "uMvp")
    boxColorLoc = GLES20.glGetUniformLocation(boxProgramId, "uColor")

    val textures = IntArray(1)
    GLES20.glGenTextures(1, textures, 0)
    textureId = textures[0]
    uploadTextureAtlas(currentTexturePack)

    initUnitCubes()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES20.glViewport(0, 0, width, height)
    val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
    Matrix.perspectiveM(projMatrix, 0, 68f, aspect, 0.1f, 160f)
  }

  override fun onDrawFrame(gl: GL10?) {
    pendingTexturePack?.let { pack ->
      pendingTexturePack = null
      currentTexturePack = pack
      uploadTextureAtlas(pack)
    }

    val (skyR, skyG, skyB, lightMult) = computeSkyAndLight()
    GLES20.glClearColor(skyR, skyG, skyB, 1f)
    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    val lookX = cos(camPitch) * sin(camYaw)
    val lookY = sin(camPitch)
    val lookZ = cos(camPitch) * cos(camYaw)
    Matrix.setLookAtM(
      viewMatrix, 0,
      camX, camY, camZ,
      camX + lookX, camY + lookY, camZ + lookZ,
      0f, 1f, 0f,
    )
    Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

    scheduleNearbyChunks()
    flushPendingUploads()

    // Draw World Chunks
    GLES20.glUseProgram(programId)
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
    GLES20.glUniform1i(uTexLoc, 0)
    GLES20.glUniformMatrix4fv(uMvpLoc, 1, false, vpMatrix, 0)
    GLES20.glUniform4f(uFogColorLoc, skyR, skyG, skyB, lightMult)
    val fogDensity = if (weather == WeatherType.STORM) 0.028f else if (weather == WeatherType.RAIN) 0.022f else 0.015f
    GLES20.glUniform1f(uFogDensityLoc, fogDensity)

    // Opaque pass
    for (buf in chunkBuffers.values) {
      if (buf.opaqueVbo != 0 && buf.opaqueVertCount > 0) {
        drawChunkVbo(buf.opaqueVbo, buf.opaqueVertCount)
      }
    }

    // Translucent pass (Water, Glass, Portals)
    GLES20.glDepthMask(false)
    for (buf in chunkBuffers.values) {
      if (buf.transVbo != 0 && buf.transVertCount > 0) {
        drawChunkVbo(buf.transVbo, buf.transVertCount)
      }
    }
    GLES20.glDepthMask(true)

    // Draw Entities, Mobs, Minecarts & Wireframe Target Highlight
    drawEntitiesAndHighlight()
  }

  private fun computeSkyAndLight(): FloatArray {
    return when (world.dimension) {
      DimensionType.INFERNAL -> floatArrayOf(0.24f, 0.05f, 0.04f, 0.85f)
      DimensionType.VOID_END -> floatArrayOf(0.06f, 0.03f, 0.12f, 0.82f)
      DimensionType.OVERWORLD -> {
        val t = (dayTimeTicks % 24000L).toFloat() / 24000f
        val sun = ((sin(t * Math.PI * 2.0 - Math.PI / 2.0) + 1.0) * 0.5).toFloat().coerceIn(0f, 1f)
        val stormDim = if (weather == WeatherType.STORM) 0.65f else if (weather == WeatherType.RAIN) 0.8f else 1f
        val r = (0.05f + 0.42f * sun) * stormDim
        val g = (0.08f + 0.64f * sun) * stormDim
        val b = (0.16f + 0.78f * sun) * stormDim
        val l = (0.35f + 0.65f * sun) * stormDim
        floatArrayOf(r, g, b, l)
      }
    }
  }

  private fun drawChunkVbo(vboId: Int, vertCount: Int) {
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
    val stride = 6 * 4
    GLES20.glEnableVertexAttribArray(aPosLoc)
    GLES20.glVertexAttribPointer(aPosLoc, 3, GLES20.GL_FLOAT, false, stride, 0)
    GLES20.glEnableVertexAttribArray(aUvLoc)
    GLES20.glVertexAttribPointer(aUvLoc, 2, GLES20.GL_FLOAT, false, stride, 3 * 4)
    GLES20.glEnableVertexAttribArray(aLightLoc)
    GLES20.glVertexAttribPointer(aLightLoc, 1, GLES20.GL_FLOAT, false, stride, 5 * 4)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
  }

  private fun drawEntitiesAndHighlight() {
    GLES20.glUseProgram(boxProgramId)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, unitCubeVbo)
    GLES20.glEnableVertexAttribArray(boxPosLoc)
    GLES20.glVertexAttribPointer(boxPosLoc, 3, GLES20.GL_FLOAT, false, 3 * 4, 0)

    // Snapshot entities safely
    val snapshotEntities = synchronized(entitySystem) { entitySystem.entities.toList() }
    for (e in snapshotEntities) {
      val s = e.kind.scale
      val flash = if (e.hurtFlash > 0f || (e.fuseTimer > 0f && ((e.fuseTimer * 10).toInt() % 2 == 0))) 1f else 0f
      val r = if (flash > 0f) 1f else e.kind.r
      val g = if (flash > 0f) 0.25f else e.kind.g
      val b = if (flash > 0f) 0.25f else e.kind.b

      if (e.kind == MobKind.VOID_DRAGON) {
        // Body + Wings
        drawScaledBox(e.x, e.y, e.z, 2.2f, 1.1f, 3.4f, r, g, b, 1f)
        val wingFlap = sin(e.aiTimer * 6f) * 0.6f
        drawScaledBox(e.x - 2.2f, e.y + 0.5f + wingFlap, e.z, 2.8f, 0.2f, 1.8f, 0.42f, 0.18f, 0.56f, 1f)
        drawScaledBox(e.x + 2.2f, e.y + 0.5f + wingFlap, e.z, 2.8f, 0.2f, 1.8f, 0.42f, 0.18f, 0.56f, 1f)
        drawScaledBox(e.x, e.y + 0.4f, e.z + 2.0f, 1.1f, 0.9f, 1.2f, 0.14f, 0.08f, 0.22f, 1f)
      } else if (e.kind == MobKind.MINECART) {
        drawScaledBox(e.x, e.y + 0.35f, e.z, 0.95f, 0.65f, 1.25f, r, g, b, 1f)
      } else {
        // Torso & Head
        drawScaledBox(e.x, e.y + 0.65f * s, e.z, 0.65f * s, 0.95f * s, 0.55f * s, r, g, b, 1f)
        drawScaledBox(e.x, e.y + 1.35f * s, e.z, 0.52f * s, 0.52f * s, 0.52f * s, r * 0.9f, g * 0.9f, b * 0.9f, 1f)
      }
    }

    val snapshotArrows = synchronized(entitySystem) { entitySystem.arrows.toList() }
    for (a in snapshotArrows) {
      drawScaledBox(a.x, a.y, a.z, 0.16f, 0.16f, 0.45f, 0.98f, 0.85f, 0.32f, 1f)
    }

    // Remote LAN players
    for (rp in remotePlayers) {
      drawScaledBox(rp.x, rp.y + 0.55f, rp.z, 0.58f, 0.95f, 0.48f, 0.15f, 0.78f, 0.92f, 1f)
      drawScaledBox(rp.x, rp.y + 1.32f, rp.z, 0.48f, 0.48f, 0.48f, 0.96f, 0.80f, 0.62f, 1f)
    }

    // Circuit inspector visual beacons on active circuit blocks
    if (showCircuitOverlay) {
      val bx = floor(camX).toInt()
      val by = floor(camY).toInt()
      val bz = floor(camZ).toInt()
      for (dx in -6..6) for (dy in -3..3) for (dz in -6..6) {
        val px = bx + dx
        val py = (by + dy).coerceIn(1, Chunk.HEIGHT - 2)
        val pz = bz + dz
        val blk = world.getBlock(px, py, pz)
        if (blk.isCircuit) {
          val pwr = world.getMeta(px, py, pz)
          val active = pwr > 0 || blk == BlockType.ENERGY_TORCH
          drawScaledBox(
            px + 0.5f, py + 0.9f, pz + 0.5f,
            0.22f, 0.22f, 0.22f,
            if (active) 0.15f else 0.9f,
            if (active) 0.95f else 0.25f,
            if (active) 0.95f else 0.2f,
            0.85f,
          )
        }
      }
    }

    // Wireframe highlight on target block
    targetBlock?.let { tgt ->
      GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, wireCubeVbo)
      GLES20.glEnableVertexAttribArray(boxPosLoc)
      GLES20.glVertexAttribPointer(boxPosLoc, 3, GLES20.GL_FLOAT, false, 3 * 4, 0)
      Matrix.setIdentityM(modelMatrix, 0)
      Matrix.translateM(modelMatrix, 0, tgt.x + 0.5f, tgt.y + 0.5f, tgt.z + 0.5f)
      Matrix.scaleM(modelMatrix, 0, 1.015f, 1.015f, 1.015f)
      Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
      GLES20.glUniformMatrix4fv(boxMvpLoc, 1, false, mvpMatrix, 0)
      GLES20.glUniform4f(boxColorLoc, 0.22f, 0.95f, 0.85f, 0.95f)
      GLES20.glLineWidth(3f)
      GLES20.glDrawArrays(GLES20.GL_LINES, 0, 24)
    }

    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  private fun drawScaledBox(
    cx: Float,
    cy: Float,
    cz: Float,
    sx: Float,
    sy: Float,
    sz: Float,
    r: Float,
    g: Float,
    b: Float,
    a: Float,
  ) {
    Matrix.setIdentityM(modelMatrix, 0)
    Matrix.translateM(modelMatrix, 0, cx, cy, cz)
    Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
    Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
    GLES20.glUniformMatrix4fv(boxMvpLoc, 1, false, mvpMatrix, 0)
    GLES20.glUniform4f(boxColorLoc, r, g, b, a)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
  }

  private fun scheduleNearbyChunks() {
    val pcx = Math.floorDiv(floor(camX).toInt(), Chunk.SIZE)
    val pcz = Math.floorDiv(floor(camZ).toInt(), Chunk.SIZE)
    val rad = renderDistance.coerceIn(2, 6)

    // Remove out-of-range chunk buffers to keep memory bounded
    val iter = chunkBuffers.entries.iterator()
    while (iter.hasNext()) {
      val (k, buf) = iter.next()
      val cx = (k shr 32).toInt()
      val cz = k.toInt()
      if (kotlin.math.abs(cx - pcx) > rad + 1 || kotlin.math.abs(cz - pcz) > rad + 1) {
        deleteBuf(buf)
        iter.remove()
      }
    }

    var dispatched = 0
    for (r in 0..rad) {
      for (dx in -r..r) {
        for (dz in -r..r) {
          if (kotlin.math.abs(dx) != r && kotlin.math.abs(dz) != r) continue
          val cx = pcx + dx
          val cz = pcz + dz
          val key = chunkKey(cx, cz)
          val chunk = world.getChunkIfLoaded(cx, cz)
          val needsBuild = chunk == null || chunk.dirty || !chunkBuffers.containsKey(key)
          if (needsBuild && !meshingInFlight.contains(key) && dispatched < 4) {
            meshingInFlight.add(key)
            dispatched++
            meshScope.launch {
              try {
                val c = world.getOrGenerateChunk(cx, cz)
                c.dirty = false
                val mesh = buildChunkMesh(c)
                pendingUploads[key] = mesh
              } finally {
                meshingInFlight.remove(key)
              }
            }
          }
        }
      }
    }
  }

  private fun flushPendingUploads() {
    var uploaded = 0
    val keys = pendingUploads.keys.toList()
    for (k in keys) {
      if (uploaded >= 3) break
      val mesh = pendingUploads.remove(k) ?: continue
      val buf = chunkBuffers.getOrPut(k) { ChunkRenderBuffers() }
      buf.opaqueVbo = uploadFloatArrayVbo(buf.opaqueVbo, mesh.opaqueFloats)
      buf.opaqueVertCount = mesh.opaqueFloats.size / 6
      buf.transVbo = uploadFloatArrayVbo(buf.transVbo, mesh.transFloats)
      buf.transVertCount = mesh.transFloats.size / 6
      uploaded++
    }
  }

  private fun uploadFloatArrayVbo(existingId: Int, data: FloatArray): Int {
    if (data.isEmpty()) return existingId
    var id = existingId
    if (id == 0) {
      val ids = IntArray(1)
      GLES20.glGenBuffers(1, ids, 0)
      id = ids[0]
    }
    val fb: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
    fb.put(data).position(0)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id)
    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.size * 4, fb, GLES20.GL_STATIC_DRAW)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    return id
  }

  private fun deleteBuf(buf: ChunkRenderBuffers) {
    val ids = intArrayOf(buf.opaqueVbo, buf.transVbo).filter { it != 0 }.toIntArray()
    if (ids.isNotEmpty()) GLES20.glDeleteBuffers(ids.size, ids, 0)
  }

  private fun buildChunkMesh(chunk: Chunk): BuiltMeshData {
    val opaque = ArrayList<Float>(4096)
    val trans = ArrayList<Float>(512)
    val baseX = chunk.cx * Chunk.SIZE
    val baseZ = chunk.cz * Chunk.SIZE
    val invAtlas = 1f / TextureAtlasGenerator.TILES_PER_ROW.toFloat()

    for (y in 0 until Chunk.HEIGHT) {
      for (lz in 0 until Chunk.SIZE) {
        for (lx in 0 until Chunk.SIZE) {
          val id = chunk.getBlockLocal(lx, y, lz)
          if (id == 0) continue
          val b = BlockType.fromId(id)
          val wx = (baseX + lx).toFloat()
          val wy = y.toFloat()
          val wz = (baseZ + lz).toFloat()
          val target = if (b.isTransparent || b.isLiquid) trans else opaque
          val meta = chunk.getMetaLocal(lx, y, lz)
          val glowBoost = if (b.lightLevel > 0 || (b.isCircuit && meta > 0)) 1.25f else 1.0f

          // Check 6 neighbors for face culling
          val wxI = baseX + lx
          val wzI = baseZ + lz

          // Top (+Y)
          if (shouldDrawFace(b, world.getBlock(wxI, y + 1, wzI))) {
            addQuad(target, b.topTile, invAtlas, 1.0f * glowBoost,
              wx, wy + 1f, wz + 1f, wx + 1f, wy + 1f, wz + 1f, wx + 1f, wy + 1f, wz, wx, wy + 1f, wz)
          }
          // Bottom (-Y)
          if (y > 0 && shouldDrawFace(b, world.getBlock(wxI, y - 1, wzI))) {
            addQuad(target, b.bottomTile, invAtlas, 0.55f * glowBoost,
              wx, wy, wz, wx + 1f, wy, wz, wx + 1f, wy, wz + 1f, wx, wy, wz + 1f)
          }
          // North (-Z)
          if (shouldDrawFace(b, world.getBlock(wxI, y, wzI - 1))) {
            addQuad(target, b.sideTile, invAtlas, 0.78f * glowBoost,
              wx + 1f, wy, wz, wx, wy, wz, wx, wy + 1f, wz, wx + 1f, wy + 1f, wz)
          }
          // South (+Z)
          if (shouldDrawFace(b, world.getBlock(wxI, y, wzI + 1))) {
            addQuad(target, b.sideTile, invAtlas, 0.82f * glowBoost,
              wx, wy, wz + 1f, wx + 1f, wy, wz + 1f, wx + 1f, wy + 1f, wz + 1f, wx, wy + 1f, wz + 1f)
          }
          // West (-X)
          if (shouldDrawFace(b, world.getBlock(wxI - 1, y, wzI))) {
            addQuad(target, b.sideTile, invAtlas, 0.70f * glowBoost,
              wx, wy, wz, wx, wy, wz + 1f, wx, wy + 1f, wz + 1f, wx, wy + 1f, wz)
          }
          // East (+X)
          if (shouldDrawFace(b, world.getBlock(wxI + 1, y, wzI))) {
            addQuad(target, b.sideTile, invAtlas, 0.88f * glowBoost,
              wx + 1f, wy, wz + 1f, wx + 1f, wy, wz, wx + 1f, wy + 1f, wz, wx + 1f, wy + 1f, wz + 1f)
          }
        }
      }
    }

    return BuiltMeshData(chunk.cx, chunk.cz, opaque.toFloatArray(), trans.toFloatArray())
  }

  private fun shouldDrawFace(cur: BlockType, neighbor: BlockType): Boolean {
    if (neighbor == BlockType.AIR) return true
    if (cur.isLiquid && neighbor == cur) return false
    return neighbor.isTransparent || neighbor.isLiquid
  }

  private fun addQuad(
    out: ArrayList<Float>,
    tile: Int,
    invAtlas: Float,
    light: Float,
    x0: Float, y0: Float, z0: Float,
    x1: Float, y1: Float, z1: Float,
    x2: Float, y2: Float, z2: Float,
    x3: Float, y3: Float, z3: Float,
  ) {
    val tx = (tile % TextureAtlasGenerator.TILES_PER_ROW) * invAtlas
    val ty = (tile / TextureAtlasGenerator.TILES_PER_ROW) * invAtlas
    val pad = 0.002f
    val u0 = tx + pad
    val v0 = ty + invAtlas - pad
    val u1 = tx + invAtlas - pad
    val v1 = ty + pad

    // Triangle 1: 0, 1, 2
    out.add(x0); out.add(y0); out.add(z0); out.add(u0); out.add(v0); out.add(light)
    out.add(x1); out.add(y1); out.add(z1); out.add(u1); out.add(v0); out.add(light)
    out.add(x2); out.add(y2); out.add(z2); out.add(u1); out.add(v1); out.add(light)
    // Triangle 2: 0, 2, 3
    out.add(x0); out.add(y0); out.add(z0); out.add(u0); out.add(v0); out.add(light)
    out.add(x2); out.add(y2); out.add(z2); out.add(u1); out.add(v1); out.add(light)
    out.add(x3); out.add(y3); out.add(z3); out.add(u0); out.add(v1); out.add(light)
  }

  private fun uploadTextureAtlas(pack: TexturePackType) {
    val bmp: Bitmap = TextureAtlasGenerator.generateAtlas(pack)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
    bmp.recycle()
  }

  private fun initUnitCubes() {
    val cubeVerts = floatArrayOf(
      // Back
      -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f,
      -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f,
      // Front
      -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f,
      -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
      // Left
      -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
      -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f,
      // Right
      0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f,
      0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f,
      // Bottom
      -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f,
      -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f,
      // Top
      -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f,
      -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f,
    )
    unitCubeVbo = uploadRawFloat3Vbo(cubeVerts)

    val wireVerts = floatArrayOf(
      -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f,
      0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f,
      0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f,
      -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f,
      -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f,
      0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f,
      0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
      -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f,
      -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f,
      0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f,
      0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f,
      -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
    )
    wireCubeVbo = uploadRawFloat3Vbo(wireVerts)
  }

  private fun uploadRawFloat3Vbo(verts: FloatArray): Int {
    val ids = IntArray(1)
    GLES20.glGenBuffers(1, ids, 0)
    val fb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fb.put(verts).position(0)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
    GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, verts.size * 4, fb, GLES20.GL_STATIC_DRAW)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    return ids[0]
  }

  private fun createProgram(vertSrc: String, fragSrc: String): Int {
    val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
    val prog = GLES20.glCreateProgram()
    GLES20.glAttachShader(prog, vs)
    GLES20.glAttachShader(prog, fs)
    GLES20.glLinkProgram(prog)
    return prog
  }

  private fun compileShader(type: Int, src: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, src)
    GLES20.glCompileShader(shader)
    return shader
  }

  companion object {
    private const val WORLD_VERT_SHADER = """
      uniform mat4 uMvp;
      attribute vec3 aPos;
      attribute vec2 aUv;
      attribute float aLight;
      varying vec2 vUv;
      varying float vLight;
      varying float vDepth;
      void main() {
        vec4 pos = uMvp * vec4(aPos, 1.0);
        gl_Position = pos;
        vUv = aUv;
        vLight = aLight;
        vDepth = pos.z;
      }
    """

    private const val WORLD_FRAG_SHADER = """
      precision mediump float;
      uniform sampler2D uTex;
      uniform vec4 uFogColor;
      uniform float uFogDensity;
      varying vec2 vUv;
      varying float vLight;
      varying float vDepth;
      void main() {
        vec4 tex = texture2D(uTex, vUv);
        if (tex.a < 0.08) discard;
        float lightFactor = min(1.25, vLight * uFogColor.a);
        vec3 lit = tex.rgb * lightFactor;
        float fog = clamp(1.0 - exp(-uFogDensity * max(vDepth - 12.0, 0.0)), 0.0, 1.0);
        vec3 finalRgb = mix(lit, uFogColor.rgb, fog);
        gl_FragColor = vec4(finalRgb, tex.a);
      }
    """

    private const val BOX_VERT_SHADER = """
      uniform mat4 uMvp;
      attribute vec3 aPos;
      void main() {
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val BOX_FRAG_SHADER = """
      precision mediump float;
      uniform vec4 uColor;
      void main() {
        gl_FragColor = uColor;
      }
    """
  }
}
