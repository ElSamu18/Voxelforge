package com.example.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalVoxelRepository
import com.example.data.model.DifficultyLevel
import com.example.data.model.DimensionType
import com.example.data.model.EditionType
import com.example.data.model.GameMode
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.WeatherType
import com.example.engine.BlockPos
import com.example.engine.BlockType
import com.example.engine.Chunk
import com.example.engine.CraftingRecipe
import com.example.engine.CraftingSystem
import com.example.engine.EnchantmentOption
import com.example.engine.EntitySystem
import com.example.engine.ItemCategory
import com.example.engine.LanMultiplayerManager
import com.example.engine.LanRole
import com.example.engine.LanWorldSnapshot
import com.example.engine.MobKind
import com.example.engine.ToolKind
import com.example.engine.TradeOffer
import com.example.engine.VoxelRenderer
import com.example.engine.VoxelWorld
import com.example.engine.WorldEntity
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InventorySlot(
  val item: BlockType,
  val count: Int,
  val enchantBonusDamage: Int = 0,
  val enchantBonusMining: Float = 0f,
)

enum class ActivePanel {
  NONE,
  INVENTORY,
  CRAFTING,
  ENCHANTING,
  BREWING,
  TRADING,
  PAUSE_SETTINGS,
  CIRCUIT_GUIDE,
}

data class GameHudState(
  val worldName: String = "Mundo",
  val gameMode: GameMode = GameMode.SURVIVAL,
  val difficulty: DifficultyLevel = DifficultyLevel.NORMAL,
  val dimension: DimensionType = DimensionType.OVERWORLD,
  val weather: WeatherType = WeatherType.CLEAR,
  val dayTimeTicks: Long = 6000L,
  val biomeLabel: String = "Pradera",
  val health: Int = 20,
  val hunger: Int = 20,
  val armor: Int = 0,
  val xpLevel: Int = 0,
  val isDead: Boolean = false,
  val hardcoreLocked: Boolean = false,
  val flying: Boolean = false,
  val blockingShield: Boolean = false,
  val ridingMinecart: Boolean = false,
  val speedBoostTimer: Float = 0f,
  val selectedHotbar: Int = 0,
  val slots: List<InventorySlot?> = List(36) { null },
  val inventoryFilter: ItemCategory = ItemCategory.ALL,
  val targetBlockName: String? = null,
  val targetBlockIsCircuit: Boolean = false,
  val targetCircuitPower: Int = 0,
  val targetMobLabel: String? = null,
  val bossLabel: String? = null,
  val bossHpFraction: Float = 0f,
  val circuitInspectorOn: Boolean = false,
  val circuitHelperTip: String? = null,
  val activePanel: ActivePanel = ActivePanel.NONE,
  val statusBanner: String? = null,
  val playerCoords: String = "8, 22, 8",
  val isSaving: Boolean = false,
  val lanRole: LanRole = LanRole.NONE,
  val lanAddressLabel: String? = null,
  val lanPlayersCount: Int = 1,
  val edition: EditionType = EditionType.MOBILE_BEDROCK,
  val renderDistance: Int = 4,
  val texturePack: TexturePackType = TexturePackType.CLASSIC,
)

class GameViewModel(
  private val repository: LocalVoxelRepository,
  private val lanManager: LanMultiplayerManager,
  private val initialWorld: SavedWorld,
  private val lanRole: LanRole,
  private val lanSnapshot: LanWorldSnapshot?,
  private val playerName: String,
  initialEdition: EditionType,
  initialRenderDistance: Int,
  initialTexturePack: TexturePackType,
) : ViewModel() {

  val world = VoxelWorld(
    seed = lanSnapshot?.seed ?: initialWorld.seed,
    dimension = lanSnapshot?.dimension ?: initialWorld.dimensionEnum(),
  )
  val entitySystem = EntitySystem()
  val renderer = VoxelRenderer(world, entitySystem)

  private val _hud = MutableStateFlow(
    GameHudState(
      worldName = lanSnapshot?.roomName ?: initialWorld.name,
      gameMode = if (initialWorld.hardcoreLocked && lanRole == LanRole.NONE) {
        GameMode.SPECTATOR
      } else {
        lanSnapshot?.gameMode ?: initialWorld.gameModeEnum()
      },
      difficulty = initialWorld.difficultyEnum(),
      dimension = world.dimension,
      weather = initialWorld.weatherEnum(),
      dayTimeTicks = initialWorld.dayTimeTicks,
      health = initialWorld.health.toInt().coerceIn(0, 20),
      hunger = initialWorld.hunger.toInt().coerceIn(0, 20),
      xpLevel = initialWorld.xpLevel.toInt(),
      hardcoreLocked = initialWorld.hardcoreLocked,
      flying = initialWorld.gameModeEnum() == GameMode.CREATIVE ||
        initialWorld.gameModeEnum() == GameMode.SPECTATOR ||
        initialWorld.hardcoreLocked ||
        lanSnapshot?.gameMode == GameMode.CREATIVE,
      lanRole = lanRole,
      lanAddressLabel = lanSnapshot?.let { "${it.hostIp}:${it.tcpPort}" },
      edition = initialEdition,
      renderDistance = initialRenderDistance.coerceIn(2, 6),
      texturePack = initialTexturePack,
    )
  )
  val hud: StateFlow<GameHudState> = _hud.asStateFlow()

  private var px = initialWorld.playerX.toFloat()
  private var py = initialWorld.playerY.toFloat()
  private var pz = initialWorld.playerZ.toFloat()
  private var vx = 0f
  private var vy = 0f
  private var vz = 0f
  private var yaw = 0.4f
  private var pitch = -0.18f
  private var onGround = false
  private var fallStartY = py
  private var ridingMinecartId: Int? = null
  private var blocksPlacedSession = 0L
  private var mobsDefeatedSession = 0L
  private var lastSyncedDelta = ""
  private var hungerTickAccum = 0f
  private var regenTickAccum = 0f

  @Volatile var moveInputX = 0f
  @Volatile var moveInputY = 0f

  private val inventory = MutableList<InventorySlot?>(36) { null }

  init {
    renderer.renderDistance = initialRenderDistance.coerceIn(2, 6)
    renderer.requestTexturePack(initialTexturePack)

    // Pre-generate spawn area chunks
    for (cx in -2..2) {
      for (cz in -2..2) {
        world.getOrGenerateChunk(cx, cz)
      }
    }

    val deltaToLoad = lanSnapshot?.deltaData ?: initialWorld.modifiedBlocksData
    world.applyModifiedBlocks(deltaToLoad)

    if (py <= 1f || initialWorld.modifiedBlocksData.isEmpty()) {
      py = world.surfaceYAt(floor(px).toInt(), floor(pz).toInt()).toFloat() + 0.5f
    }

    loadInventory(initialWorld.inventoryData, _hud.value.gameMode)
    entitySystem.clearAndSeedDimension(world, world.dimension)
    syncRendererCamera()

    startSimulationLoop()
    if (lanRole != LanRole.NONE) {
      setupLanSession()
    }
  }

  private fun loadInventory(serialized: String, mode: GameMode) {
    if (serialized.isNotBlank()) {
      val tokens = serialized.split(';')
      for (t in tokens) {
        val parts = t.split(',')
        if (parts.size < 3) continue
        val idx = parts[0].toIntOrNull() ?: continue
        val id = parts[1].toIntOrNull() ?: continue
        val count = parts[2].toIntOrNull() ?: continue
        val bonusDmg = parts.getOrNull(3)?.toIntOrNull() ?: 0
        val bonusMine = parts.getOrNull(4)?.toFloatOrNull() ?: 0f
        if (idx in 0 until 36 && count > 0) {
          inventory[idx] = InventorySlot(BlockType.fromId(id), count, bonusDmg, bonusMine)
        }
      }
    } else if (mode == GameMode.CREATIVE) {
      val creativeStarter = listOf(
        BlockType.GRASS, BlockType.STONE, BlockType.PLANKS, BlockType.GLASS,
        BlockType.ENERGY_WIRE, BlockType.LEVER, BlockType.PISTON, BlockType.REDSTONE_LAMP,
        BlockType.POWERED_RAIL,
      )
      creativeStarter.forEachIndexed { idx, b -> inventory[idx] = InventorySlot(b, 64) }
      val extras = listOf(
        BlockType.DIAMOND_SWORD, BlockType.BOW, BlockType.ARROW, BlockType.SHIELD,
        BlockType.DISPENSER, BlockType.OBSERVER, BlockType.HOPPER, BlockType.TNT,
        BlockType.MINECART_ITEM, BlockType.RAIL, BlockType.OBSIDIAN, BlockType.CRAFTING_TABLE,
        BlockType.ENCHANT_TABLE, BlockType.BREWING_STAND, BlockType.TORCH, BlockType.WHEAT,
      )
      extras.forEachIndexed { i, b -> inventory[9 + i] = InventorySlot(b, 64) }
    } else {
      // Survival / Hardcore / Adventure starter kit
      inventory[0] = InventorySlot(BlockType.WOOD_PICKAXE, 1)
      inventory[1] = InventorySlot(BlockType.IRON_SWORD, 1)
      inventory[2] = InventorySlot(BlockType.TORCH, 12)
      inventory[3] = InventorySlot(BlockType.PLANKS, 16)
      inventory[4] = InventorySlot(BlockType.COBBLESTONE, 12)
      inventory[5] = InventorySlot(BlockType.BREAD, 4)
      inventory[6] = InventorySlot(BlockType.ENERGY_WIRE, 6)
      inventory[7] = InventorySlot(BlockType.LEVER, 2)
      inventory[8] = InventorySlot(BlockType.SHIELD, 1)
    }
    publishInventory()
  }

  private fun publishInventory() {
    val armorBonus = inventory.filterNotNull()
      .filter { it.item == BlockType.IRON_ARMOR || it.item == BlockType.DIAMOND_ARMOR || it.item == BlockType.SHIELD }
      .maxOfOrNull { it.item.armorPoints } ?: 0
    _hud.update { it.copy(slots = inventory.toList(), armor = armorBonus) }
  }

  private fun encodeInventory(): String {
    val sb = StringBuilder()
    var first = true
    for (i in inventory.indices) {
      val s = inventory[i] ?: continue
      if (!first) sb.append(';')
      first = false
      sb.append(i).append(',').append(s.item.id).append(',').append(s.count)
        .append(',').append(s.enchantBonusDamage).append(',').append(s.enchantBonusMining)
    }
    return sb.toString()
  }

  private fun setupLanSession() {
    lanManager.setWorldCallbacks(
      deltaProvider = { world.encodeModifiedBlocks() },
      onRemoteBlock = { wx, wy, wz, id, meta ->
        world.setBlock(wx, wy, wz, BlockType.fromId(id), meta, recordDelta = true)
      },
      onRemoteDimension = { dim ->
        viewModelScope.launch {
          travelToDimensionInternal(dim, broadcast = false)
        }
      },
    )
    if (lanRole == LanRole.HOST) {
      lanManager.startHost(
        roomName = initialWorld.name,
        hostName = playerName,
        seed = world.seed,
        gameMode = _hud.value.gameMode,
        dimension = world.dimension,
      )
    }
    viewModelScope.launch {
      lanManager.remotePlayers.collect { peers ->
        renderer.remotePlayers = peers
      }
    }
    viewModelScope.launch {
      lanManager.connectedCount.collect { count ->
        _hud.update { it.copy(lanPlayersCount = count) }
      }
    }
    viewModelScope.launch {
      lanManager.activeHostAddress.collect { addr ->
        if (addr != null) {
          _hud.update { it.copy(lanAddressLabel = addr) }
        }
      }
    }
  }

  private fun startSimulationLoop() {
    viewModelScope.launch {
      var tickCounter = 0L
      val dt = 0.033f // ~30Hz deterministic physics & AI loop
      while (true) {
        delay(33L)
        val state = _hud.value
        if (!state.isDead && state.activePanel == ActivePanel.NONE) {
          stepPhysics(dt, state)
          stepTimeAndWeather(dt, tickCounter)
          stepEntities(dt, state)
          updateTargeting()
          if (lanRole != LanRole.NONE && tickCounter % 3L == 0L) {
            lanManager.sendPlayerPosition(px, py, pz, yaw)
          }
        }
        tickCounter++
      }
    }
  }

  private fun stepPhysics(dt: Float, state: GameHudState) {
    val speedMult = if (state.speedBoostTimer > 0f) 1.55f else 1.0f
    if (state.speedBoostTimer > 0f) {
      _hud.update { it.copy(speedBoostTimer = (it.speedBoostTimer - dt).coerceAtLeast(0f)) }
    }

    // Minecart movement along rails
    val cartId = ridingMinecartId
    if (cartId != null) {
      val cart = synchronized(entitySystem) { entitySystem.entities.firstOrNull { it.id == cartId } }
      if (cart != null) {
        val fwdX = sin(yaw)
        val fwdZ = cos(yaw)
        val under = world.getBlock(floor(cart.x).toInt(), floor(cart.y).toInt(), floor(cart.z).toInt())
        val baseCartSpeed = if (under == BlockType.POWERED_RAIL) 12.5f else if (under == BlockType.RAIL) 7.5f else 3.2f
        val movePower = if (moveInputY != 0f) moveInputY else 0.7f
        cart.vx = fwdX * baseCartSpeed * movePower
        cart.vz = fwdZ * baseCartSpeed * movePower
        val nx = cart.x + cart.vx * dt
        val nz = cart.z + cart.vz * dt
        val fy = floor(cart.y).toInt()
        if (!world.getBlock(floor(nx).toInt(), fy + 1, floor(nz).toInt()).isSolid) {
          cart.x = nx
          cart.z = nz
        }
        px = cart.x
        py = cart.y + 0.6f
        pz = cart.z
        syncRendererCamera()
        return
      } else {
        ridingMinecartId = null
        _hud.update { it.copy(ridingMinecart = false) }
      }
    }

    val fwdX = sin(yaw)
    val fwdZ = cos(yaw)
    val rightX = -cos(yaw)
    val rightZ = sin(yaw)
    val moveSpeed = (if (state.flying) 9.5f else 5.2f) * speedMult
    val wishX = (fwdX * moveInputY + rightX * moveInputX) * moveSpeed
    val wishZ = (fwdZ * moveInputY + rightZ * moveInputX) * moveSpeed

    if (state.gameMode == GameMode.SPECTATOR) {
      px += wishX * dt
      py = (py + vy * dt).coerceIn(2f, Chunk.HEIGHT - 2f)
      pz += wishZ * dt
      vy *= 0.85f
      syncRendererCamera()
      return
    }

    val inWater = world.getBlock(floor(px).toInt(), floor(py + 0.3f).toInt(), floor(pz).toInt()) == BlockType.WATER
    val inLava = world.getBlock(floor(px).toInt(), floor(py + 0.2f).toInt(), floor(pz).toInt()) == BlockType.LAVA
    if (inLava && (state.gameMode == GameMode.SURVIVAL || state.gameMode == GameMode.HARDCORE)) {
      applyPlayerDamage(3, "Lava")
    }

    if (!state.flying) {
      vy -= if (inWater) 6.5f * dt else 24f * dt
      if (inWater) vy = vy.coerceAtLeast(-2.5f)
    } else {
      vy *= 0.85f
    }

    // Horizontal collision with step-up tolerance
    val nx = px + wishX * dt
    if (!collides(nx, py, pz)) {
      px = nx
    } else if (onGround && !collides(nx, py + 1.05f, pz)) {
      px = nx
      py += 1.02f
    }

    val nz = pz + wishZ * dt
    if (!collides(px, py, nz)) {
      pz = nz
    } else if (onGround && !collides(px, py + 1.05f, nz)) {
      pz = nz
      py += 1.02f
    }

    // Vertical collision & fall damage
    val ny = py + vy * dt
    if (vy < 0f && collides(px, ny, pz)) {
      val fallen = fallStartY - py
      if (fallen > 4.5f && !inWater && !state.flying && (state.gameMode == GameMode.SURVIVAL || state.gameMode == GameMode.HARDCORE)) {
        val dmg = ((fallen - 3.5f) * 1.2f).toInt().coerceAtLeast(1)
        applyPlayerDamage(dmg, "Caída")
      }
      py = floor(py)
      vy = 0f
      onGround = true
      fallStartY = py
    } else if (vy > 0f && collides(px, ny + 1.7f, pz)) {
      vy = 0f
    } else {
      py = ny.coerceIn(1f, Chunk.HEIGHT - 2f)
      onGround = false
      if (vy > 0f) fallStartY = py
    }

    // Pressure plate & Portal auto-triggers
    val footBlock = world.getBlock(floor(px).toInt(), floor(py).toInt(), floor(pz).toInt())
    if (footBlock == BlockType.PRESSURE_PLATE) {
      val pos = BlockPos(floor(px).toInt(), floor(py).toInt(), floor(pz).toInt())
      if (world.getMeta(pos.x, pos.y, pos.z) == 0) {
        world.setMeta(pos.x, pos.y, pos.z, 1)
        triggerCircuits(pos)
      }
    }

    // Survival hunger & regen
    if (state.gameMode == GameMode.SURVIVAL || state.gameMode == GameMode.HARDCORE) {
      if (kotlin.math.abs(moveInputX) > 0.1f || kotlin.math.abs(moveInputY) > 0.1f) {
        hungerTickAccum += dt
        if (hungerTickAccum >= 22f) {
          hungerTickAccum = 0f
          _hud.update { it.copy(hunger = (it.hunger - 1).coerceAtLeast(0)) }
        }
      }
      if (state.hunger >= 16 && state.health < 20) {
        regenTickAccum += dt
        if (regenTickAccum >= 4.5f) {
          regenTickAccum = 0f
          _hud.update { it.copy(health = (it.health + 1).coerceAtMost(20)) }
        }
      } else if (state.hunger == 0) {
        regenTickAccum += dt
        if (regenTickAccum >= 4.0f) {
          regenTickAccum = 0f
          applyPlayerDamage(1, "Hambre")
        }
      }
    }

    syncRendererCamera()
  }

  private fun collides(x: Float, y: Float, z: Float): Boolean {
    val r = 0.28f
    val xs = floatArrayOf(x - r, x + r)
    val zs = floatArrayOf(z - r, z + r)
    val ys = floatArrayOf(y + 0.05f, y + 0.9f, y + 1.6f)
    for (cx in xs) for (cz in zs) for (cy in ys) {
      if (world.getBlock(floor(cx).toInt(), floor(cy).toInt(), floor(cz).toInt()).isSolid) {
        return true
      }
    }
    return false
  }

  private fun stepTimeAndWeather(dt: Float, tickCounter: Long) {
    val nextTicks = (_hud.value.dayTimeTicks + 4L) % 24000L
    renderer.dayTimeTicks = nextTicks
    if (tickCounter % 15L == 0L) {
      val biome = world.biomeAt(floor(px).toInt(), floor(pz).toInt()).label
      val coords = "${floor(px).toInt()}, ${floor(py).toInt()}, ${floor(pz).toInt()}"
      val newWeather = if (tickCounter % 3600L == 0L && world.dimension == DimensionType.OVERWORLD) {
        WeatherType.entries.random()
      } else _hud.value.weather
      renderer.weather = newWeather
      _hud.update {
        it.copy(
          dayTimeTicks = nextTicks,
          biomeLabel = biome,
          playerCoords = coords,
          weather = newWeather,
        )
      }
    } else {
      _hud.update { it.copy(dayTimeTicks = nextTicks) }
    }
  }

  private fun stepEntities(dt: Float, state: GameHudState) {
    val isNight = state.dayTimeTicks in 13000L..22500L
    synchronized(entitySystem) {
      entitySystem.update(
        dt = dt,
        world = world,
        playerX = px,
        playerY = py,
        playerZ = pz,
        gameMode = state.gameMode,
        difficulty = state.difficulty,
        isNight = isNight,
        ridingMinecartId = ridingMinecartId,
        onPlayerDamage = { rawDmg, source -> applyPlayerDamage(rawDmg, source) },
        onMobDefeated = { mob -> handleMobDefeated(mob) },
        onExplosion = { pos ->
          world.explodeAt(pos, 2)
          showBanner("¡Explosión en ${pos.x}, ${pos.z}!")
        },
      )
    }

    // Update boss bar if near a boss
    val boss = synchronized(entitySystem) {
      entitySystem.entities.firstOrNull {
        it.kind.isBoss && distToPlayer(it) < 42f
      }
    }
    _hud.update {
      it.copy(
        bossLabel = boss?.kind?.label,
        bossHpFraction = boss?.let { b -> (b.hp / b.kind.maxHp).coerceIn(0f, 1f) } ?: 0f,
      )
    }
  }

  private fun distToPlayer(e: WorldEntity): Float {
    val dx = e.x - px
    val dy = e.y - py
    val dz = e.z - pz
    return sqrt(dx * dx + dy * dy + dz * dz)
  }

  private fun updateTargeting() {
    val dirX = cos(pitch) * sin(yaw)
    val dirY = sin(pitch)
    val dirZ = cos(pitch) * cos(yaw)

    val hit = world.raycast(px, py + 1.55f, pz, dirX, dirY, dirZ, 6.0f)
    renderer.targetBlock = hit?.pos

    val aimedMob = synchronized(entitySystem) {
      entitySystem.entities.firstOrNull { m ->
        val dx = m.x - px
        val dy = m.y + 0.8f - (py + 1.5f)
        val dz = m.z - pz
        val d = sqrt(dx * dx + dy * dy + dz * dz)
        if (d > 5.0f) return@firstOrNull false
        val dot = (dx * dirX + dy * dirY + dz * dirZ) / d.coerceAtLeast(0.01f)
        dot > 0.88f
      }
    }

    val held = selectedSlot()?.item
    val circuitInHand = held?.isCircuit == true
    renderer.showCircuitOverlay = _hud.value.circuitInspectorOn || circuitInHand

    val targetBlock = hit?.block
    val pwr = if (hit != null && targetBlock?.isCircuit == true) {
      val m = world.getMeta(hit.pos.x, hit.pos.y, hit.pos.z)
      if (targetBlock == BlockType.ENERGY_TORCH) 15 else m
    } else 0

    val helperTip = when {
      circuitInHand && held == BlockType.PISTON -> "Consejo: Conecta una Palanca o Cable de Energía al Pistón para empujar bloques."
      circuitInHand && held == BlockType.DISPENSER -> "Consejo: Activa el Dispensador con Cable o Palanca para lanzar flechas automáticas."
      circuitInHand && held == BlockType.POWERED_RAIL -> "Consejo: Energiza el Raíl Propulsor para acelerar tu Vagoneta."
      targetBlock == BlockType.PORTAL_INFERNAL -> "Toca Usar para viajar a la Dimensión Infernal."
      targetBlock == BlockType.PORTAL_VOID -> "Toca Usar para viajar a la Dimensión Final (Jefe Dragón)."
      else -> null
    }

    _hud.update {
      it.copy(
        targetBlockName = targetBlock?.displayName,
        targetBlockIsCircuit = targetBlock?.isCircuit == true,
        targetCircuitPower = pwr,
        targetMobLabel = aimedMob?.kind?.label,
        circuitHelperTip = helperTip,
      )
    }
  }

  private fun syncRendererCamera() {
    renderer.camX = px
    renderer.camY = py + 1.55f
    renderer.camZ = pz
    renderer.camYaw = yaw
    renderer.camPitch = pitch
  }

  fun onLookDrag(dx: Float, dy: Float) {
    yaw -= dx * 0.0055f
    pitch = (pitch - dy * 0.0055f).coerceIn(-1.45f, 1.45f)
    syncRendererCamera()
  }

  fun jumpOrAscend() {
    val state = _hud.value
    if (state.ridingMinecart) {
      ridingMinecartId = null
      _hud.update { it.copy(ridingMinecart = false) }
      return
    }
    if (state.flying || state.gameMode == GameMode.SPECTATOR) {
      vy = 6.8f
    } else if (onGround || world.getBlock(floor(px).toInt(), floor(py + 0.2f).toInt(), floor(pz).toInt()) == BlockType.WATER) {
      vy = 8.4f
      onGround = false
    }
  }

  fun descendFly() {
    if (_hud.value.flying || _hud.value.gameMode == GameMode.SPECTATOR) {
      vy = -6.8f
    }
  }

  fun toggleFly() {
    val mode = _hud.value.gameMode
    if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
      _hud.update { it.copy(flying = !it.flying) }
    } else {
      showBanner("El vuelo solo está disponible en Creativo o Espectador.")
    }
  }

  fun toggleShield(active: Boolean) {
    _hud.update { it.copy(blockingShield = active) }
  }

  fun selectHotbar(idx: Int) {
    if (idx in 0..8) _hud.update { it.copy(selectedHotbar = idx) }
  }

  fun selectedSlot(): InventorySlot? = inventory[_hud.value.selectedHotbar]

  fun attackOrMine() {
    val state = _hud.value
    if (state.gameMode == GameMode.SPECTATOR || state.isDead) return

    val dirX = cos(pitch) * sin(yaw)
    val dirY = sin(pitch)
    val dirZ = cos(pitch) * cos(yaw)

    // Bow ranged shot
    val held = selectedSlot()
    if (held?.item == BlockType.BOW) {
      val hasArrow = state.gameMode == GameMode.CREATIVE || consumeItem(BlockType.ARROW, 1)
      if (hasArrow) {
        synchronized(entitySystem) {
          entitySystem.shootArrow(
            px, py + 1.5f, pz, dirX, dirY, dirZ,
            fromPlayer = true,
            damage = held.item.attackDamage + held.enchantBonusDamage,
          )
        }
        return
      } else {
        showBanner("Necesitas flechas para disparar el arco.")
      }
    }

    // Melee hit on targeted mob
    val aimedMob = synchronized(entitySystem) {
      entitySystem.entities.firstOrNull { m ->
        m.kind != MobKind.MINECART &&
          distToPlayer(m) < 4.5f &&
          ((m.x - px) * dirX + (m.y + 0.8f - (py + 1.5f)) * dirY + (m.z - pz) * dirZ) / distToPlayer(m).coerceAtLeast(0.01f) > 0.82f
      }
    }
    if (aimedMob != null) {
      val dmg = (held?.item?.attackDamage ?: 2) + (held?.enchantBonusDamage ?: 0)
      aimedMob.hp -= dmg
      aimedMob.hurtFlash = 0.25f
      aimedMob.vx = dirX * 4f
      aimedMob.vz = dirZ * 4f
      showBanner("Golpe a ${aimedMob.kind.label} (-$dmg HP)")
      return
    }

    // Break targeted block
    if (state.gameMode == GameMode.ADVENTURE) {
      showBanner("Modo Aventura: no puedes romper bloques aquí.")
      return
    }

    val hit = world.raycast(px, py + 1.55f, pz, dirX, dirY, dirZ, 6.0f) ?: return
    if (hit.block == BlockType.BEDROCK && state.gameMode != GameMode.CREATIVE) {
      showBanner("La Roca Base es indestructible.")
      return
    }

    val broken = hit.block
    setAndBroadcastBlock(hit.pos.x, hit.pos.y, hit.pos.z, BlockType.AIR)
    if (state.gameMode != GameMode.CREATIVE) {
      val dropId = if (broken.dropId >= 0) broken.dropId else broken.id
      addItemToInventory(BlockType.fromId(dropId), 1)
    }
    if (broken.isCircuit || hasAdjacentCircuit(hit.pos)) {
      triggerCircuits(hit.pos)
    }
  }

  fun placeOrInteract() {
    val state = _hud.value
    if (state.gameMode == GameMode.SPECTATOR || state.isDead) return

    // Consume held food/potion if applicable
    val held = selectedSlot()
    if (held != null && (held.item.hungerRestore > 0 || held.item.healthRestore > 0)) {
      consumeSelectedFoodOrPotion(held)
      return
    }

    val dirX = cos(pitch) * sin(yaw)
    val dirY = sin(pitch)
    val dirZ = cos(pitch) * cos(yaw)

    // Check Mob Interaction (Villager Trade, Animal Tame/Breed, Minecart Ride)
    val nearMob = synchronized(entitySystem) {
      entitySystem.entities.firstOrNull { m -> distToPlayer(m) < 4.5f }
    }
    if (nearMob != null && ((nearMob.x - px) * dirX + (nearMob.z - pz) * dirZ) > 0.3f) {
      when {
        nearMob.kind == MobKind.MINECART -> {
          ridingMinecartId = if (ridingMinecartId == nearMob.id) null else nearMob.id
          _hud.update { it.copy(ridingMinecart = ridingMinecartId != null) }
          showBanner(if (ridingMinecartId != null) "Viajando en vagoneta (toca Saltar para bajar)" else "Bajaste de la vagoneta")
          return
        }
        nearMob.kind == MobKind.VILLAGER -> {
          openPanel(ActivePanel.TRADING)
          return
        }
        !nearMob.kind.isHostile && held?.item == BlockType.WHEAT -> {
          if (state.gameMode != GameMode.CREATIVE) consumeItem(BlockType.WHEAT, 1)
          nearMob.tamed = true
          synchronized(entitySystem) {
            entitySystem.spawn(nearMob.kind, nearMob.x + 1f, nearMob.y, nearMob.z + 1f)
          }
          showBanner("¡${nearMob.kind.label} domesticada y criada!")
          return
        }
      }
    }

    val hit = world.raycast(px, py + 1.55f, pz, dirX, dirY, dirZ, 6.0f) ?: return

    // Interactive blocks
    when (hit.block) {
      BlockType.CRAFTING_TABLE, BlockType.FURNACE -> {
        openPanel(ActivePanel.CRAFTING)
        return
      }
      BlockType.CHEST, BlockType.HOPPER, BlockType.DISPENSER -> {
        if (hit.block == BlockType.CHEST && state.gameMode != GameMode.CREATIVE) {
          addItemToInventory(BlockType.IRON_INGOT, 2)
          addItemToInventory(BlockType.EMERALD, 1)
          showBanner("Botín del cofre recolectado: +2 Hierro, +1 Esmeralda")
        } else {
          openPanel(ActivePanel.INVENTORY)
        }
        return
      }
      BlockType.ENCHANT_TABLE -> {
        openPanel(ActivePanel.ENCHANTING)
        return
      }
      BlockType.BREWING_STAND -> {
        openPanel(ActivePanel.BREWING)
        return
      }
      BlockType.LEVER -> {
        val nextMeta = if ((world.getMeta(hit.pos.x, hit.pos.y, hit.pos.z) and 1) == 0) 1 else 0
        world.setMeta(hit.pos.x, hit.pos.y, hit.pos.z, nextMeta)
        if (lanRole != LanRole.NONE) {
          lanManager.sendBlockChange(hit.pos.x, hit.pos.y, hit.pos.z, BlockType.LEVER.id, nextMeta)
        }
        triggerCircuits(hit.pos)
        showBanner(if (nextMeta == 1) "Palanca activada (Energía ON)" else "Palanca desactivada")
        return
      }
      BlockType.TNT -> {
        world.explodeAt(hit.pos, 2)
        if (lanRole != LanRole.NONE) {
          lanManager.sendBlockChange(hit.pos.x, hit.pos.y, hit.pos.z, BlockType.AIR.id, 0)
        }
        showBanner("¡TNT detonado!")
        return
      }
      BlockType.PORTAL_INFERNAL -> {
        val nextDim = if (world.dimension == DimensionType.INFERNAL) DimensionType.OVERWORLD else DimensionType.INFERNAL
        travelToDimension(nextDim)
        return
      }
      BlockType.PORTAL_VOID -> {
        val nextDim = if (world.dimension == DimensionType.VOID_END) DimensionType.OVERWORLD else DimensionType.VOID_END
        travelToDimension(nextDim)
        return
      }
      else -> Unit
    }

    if (state.gameMode == GameMode.ADVENTURE) {
      showBanner("Modo Aventura: no puedes colocar bloques aquí.")
      return
    }

    // Place held block or spawn Minecart on rail
    if (held == null) return
    if (held.item == BlockType.MINECART_ITEM) {
      synchronized(entitySystem) {
        entitySystem.spawn(MobKind.MINECART, hit.adjacent.x + 0.5f, hit.adjacent.y.toFloat(), hit.adjacent.z + 0.5f)
      }
      if (state.gameMode != GameMode.CREATIVE) consumeItem(BlockType.MINECART_ITEM, 1)
      showBanner("Vagoneta colocada. Tócala para subir.")
      return
    }

    if (!held.item.isBlock) return
    // Prevent placing block inside player body
    if (hit.adjacent.x == floor(px).toInt() && hit.adjacent.z == floor(pz).toInt() &&
      (hit.adjacent.y == floor(py).toInt() || hit.adjacent.y == floor(py + 1f).toInt())
    ) {
      return
    }

    setAndBroadcastBlock(hit.adjacent.x, hit.adjacent.y, hit.adjacent.z, held.item)
    blocksPlacedSession++
    if (state.gameMode != GameMode.CREATIVE) {
      consumeItem(held.item, 1)
    }
    if (held.item.isCircuit || hasAdjacentCircuit(hit.adjacent)) {
      triggerCircuits(hit.adjacent)
    }
  }

  private fun setAndBroadcastBlock(wx: Int, wy: Int, wz: Int, type: BlockType, metaVal: Int = 0) {
    world.setBlock(wx, wy, wz, type, metaVal)
    if (lanRole != LanRole.NONE) {
      lanManager.sendBlockChange(wx, wy, wz, type.id, metaVal)
    }
  }

  private fun hasAdjacentCircuit(p: BlockPos): Boolean {
    return world.getBlock(p.x + 1, p.y, p.z).isCircuit ||
      world.getBlock(p.x - 1, p.y, p.z).isCircuit ||
      world.getBlock(p.x, p.y + 1, p.z).isCircuit ||
      world.getBlock(p.x, p.y - 1, p.z).isCircuit ||
      world.getBlock(p.x, p.y, p.z + 1).isCircuit ||
      world.getBlock(p.x, p.y, p.z - 1).isCircuit
  }

  private fun triggerCircuits(center: BlockPos) {
    world.updateCircuitsAround(
      center = center,
      onDispenserFire = { dispPos ->
        synchronized(entitySystem) {
          entitySystem.shootArrow(dispPos.x + 0.5f, dispPos.y + 0.5f, dispPos.z + 1.1f, 0f, 0.05f, 1f, fromPlayer = true, damage = 6)
        }
        showBanner("Dispensador activado")
      },
      onExplode = { tntPos ->
        world.explodeAt(tntPos, 2)
        showBanner("¡TNT activado por circuito!")
      },
    )
  }

  fun travelToDimension(target: DimensionType) {
    travelToDimensionInternal(target, broadcast = true)
  }

  private fun travelToDimensionInternal(target: DimensionType, broadcast: Boolean) {
    if (world.dimension == target) return
    world.switchDimension(target)
    renderer.clearAllMeshes()
    for (cx in -2..2) for (cz in -2..2) world.getOrGenerateChunk(cx, cz)
    px = 2.5f
    pz = 2.5f
    py = world.surfaceYAt(2, 2).toFloat() + 0.5f
    vy = 0f
    fallStartY = py
    entitySystem.clearAndSeedDimension(world, target)
    syncRendererCamera()
    _hud.update { it.copy(dimension = target, activePanel = ActivePanel.NONE) }
    if (broadcast && lanRole == LanRole.HOST) {
      lanManager.sendDimensionChange(target)
    }
    showBanner("Viajaste a: ${target.label}")
  }

  private fun consumeSelectedFoodOrPotion(slot: InventorySlot) {
    val idx = _hud.value.selectedHotbar
    val state = _hud.value
    if (slot.item == BlockType.POTION_SPEED) {
      _hud.update { it.copy(speedBoostTimer = 20f) }
    }
    _hud.update {
      it.copy(
        health = (it.health + slot.item.healthRestore).coerceAtMost(20),
        hunger = (it.hunger + slot.item.hungerRestore).coerceAtMost(20),
      )
    }
    if (state.gameMode != GameMode.CREATIVE) {
      val rem = slot.count - 1
      inventory[idx] = if (rem > 0) slot.copy(count = rem) else null
      publishInventory()
    }
    showBanner("Usaste ${slot.item.displayName}")
  }

  private fun applyPlayerDamage(rawDmg: Int, source: String) {
    val state = _hud.value
    if (state.gameMode == GameMode.CREATIVE || state.gameMode == GameMode.SPECTATOR || state.isDead) return
    val shieldBlocked = state.blockingShield && selectedSlot()?.item == BlockType.SHIELD
    val reducedByArmor = (rawDmg - (state.armor / 4)).coerceAtLeast(1)
    val finalDmg = if (shieldBlocked) (reducedByArmor / 3) else reducedByArmor
    if (finalDmg <= 0) {
      showBanner("¡Bloqueado con Escudo!")
      return
    }
    val nextHp = (state.health - finalDmg).coerceAtLeast(0)
    if (nextHp == 0) {
      val isHardcore = state.gameMode == GameMode.HARDCORE
      _hud.update {
        it.copy(
          health = 0,
          isDead = true,
          hardcoreLocked = isHardcore || it.hardcoreLocked,
        )
      }
      if (isHardcore) {
        saveProgressInternal(forceHardcoreLock = true)
      }
    } else {
      _hud.update { it.copy(health = nextHp) }
      showBanner("-$finalDmg HP ($source)")
    }
  }

  private fun handleMobDefeated(mob: WorldEntity) {
    mobsDefeatedSession++
    val xpGain = if (mob.kind.isBoss) 8 else if (mob.kind.isHostile) 1 else 0
    if (xpGain > 0) _hud.update { it.copy(xpLevel = it.xpLevel + xpGain) }
    when (mob.kind) {
      MobKind.SHEEP, MobKind.COW, MobKind.PIG, MobKind.CHICKEN -> addItemToInventory(BlockType.COOKED_MEAT, 2)
      MobKind.ZOMBIE, MobKind.SKELETON -> addItemToInventory(BlockType.IRON_INGOT, 1)
      MobKind.CREEPER -> addItemToInventory(BlockType.COAL, 3)
      MobKind.INFERNAL_BLAZE -> addItemToInventory(BlockType.GLOWSTONE, 2)
      MobKind.VOID_STALKER -> addItemToInventory(BlockType.VOID_CRYSTAL_BLOCK, 2)
      MobKind.WARDEN_MINIBOSS -> {
        addItemToInventory(BlockType.DIAMOND, 3)
        addItemToInventory(BlockType.EMERALD, 3)
        showBanner("¡Mini-Jefe derrotado! +3 Diamantes, +3 Esmeraldas")
      }
      MobKind.VOID_DRAGON -> {
        addItemToInventory(BlockType.DIAMOND, 10)
        addItemToInventory(BlockType.VOID_CRYSTAL_BLOCK, 8)
        showBanner("¡Has derrotado al Dragón del Vacío! Explora las Ciudadelas Purpur.")
      }
      else -> Unit
    }
  }

  fun respawnAfterDeath() {
    if (_hud.value.hardcoreLocked) {
      // Hardcore world can only be observed in Spectator mode
      _hud.update {
        it.copy(
          isDead = false,
          gameMode = GameMode.SPECTATOR,
          flying = true,
          activePanel = ActivePanel.NONE,
        )
      }
      return
    }
    px = 8.5f
    pz = 8.5f
    py = world.surfaceYAt(8, 8).toFloat() + 1f
    vy = 0f
    fallStartY = py
    syncRendererCamera()
    _hud.update { it.copy(health = 20, hunger = 20, isDead = false) }
  }

  // Inventory & Crafting Management
  fun addItemToInventory(item: BlockType, amount: Int) {
    if (item == BlockType.AIR || amount <= 0) return
    var remaining = amount
    for (i in inventory.indices) {
      val s = inventory[i]
      if (s != null && s.item == item && s.count < 64) {
        val add = minOf(remaining, 64 - s.count)
        inventory[i] = s.copy(count = s.count + add)
        remaining -= add
        if (remaining == 0) break
      }
    }
    if (remaining > 0) {
      for (i in inventory.indices) {
        if (inventory[i] == null) {
          val put = minOf(remaining, 64)
          inventory[i] = InventorySlot(item, put)
          remaining -= put
          if (remaining == 0) break
        }
      }
    }
    publishInventory()
  }

  private fun consumeItem(item: BlockType, amount: Int): Boolean {
    val total = inventory.filterNotNull().filter { it.item == item }.sumOf { it.count }
    if (total < amount) return false
    var rem = amount
    for (i in inventory.indices) {
      val s = inventory[i] ?: continue
      if (s.item == item) {
        val take = minOf(rem, s.count)
        val left = s.count - take
        inventory[i] = if (left > 0) s.copy(count = left) else null
        rem -= take
        if (rem == 0) break
      }
    }
    publishInventory()
    return true
  }

  fun countOf(item: BlockType): Int = inventory.filterNotNull().filter { it.item == item }.sumOf { it.count }

  fun craftRecipe(recipe: CraftingRecipe) {
    val isCreative = _hud.value.gameMode == GameMode.CREATIVE
    if (!isCreative) {
      for (ing in recipe.ingredients) {
        if (countOf(ing.item) < ing.count) {
          showBanner("Falta ${ing.item.displayName}")
          return
        }
      }
      for (ing in recipe.ingredients) {
        consumeItem(ing.item, ing.count)
      }
    }
    addItemToInventory(recipe.output, recipe.outputCount)
    showBanner("Fabricado: ${recipe.outputCount}x ${recipe.output.displayName}")
  }

  fun tradeWithVillager(offer: TradeOffer) {
    if (_hud.value.gameMode != GameMode.CREATIVE && !consumeItem(offer.costItem, offer.costCount)) {
      showBanner("Necesitas ${offer.costCount}x ${offer.costItem.displayName}")
      return
    }
    addItemToInventory(offer.rewardItem, offer.rewardCount)
    showBanner("Comercio exitoso: +${offer.rewardCount} ${offer.rewardItem.displayName}")
  }

  fun applyEnchantment(option: EnchantmentOption) {
    val idx = _hud.value.selectedHotbar
    val slot = inventory[idx] ?: run {
      showBanner("Selecciona una herramienta o arma en tu barra rápida.")
      return
    }
    if (_hud.value.xpLevel < option.xpCost && _hud.value.gameMode != GameMode.CREATIVE) {
      showBanner("Necesitas ${option.xpCost} niveles de XP.")
      return
    }
    if (_hud.value.gameMode != GameMode.CREATIVE) {
      _hud.update { it.copy(xpLevel = it.xpLevel - option.xpCost) }
    }
    inventory[idx] = slot.copy(
      enchantBonusDamage = slot.enchantBonusDamage + option.bonusDamage,
      enchantBonusMining = slot.enchantBonusMining + option.bonusMiningSpeed,
    )
    publishInventory()
    showBanner("¡${slot.item.displayName} encantado con ${option.name}!")
  }

  fun autoSortInventory() {
    // Merge stacks & sort by category + name while preserving hotbar or full tidy
    val merged = linkedMapOf<BlockType, InventorySlot>()
    for (s in inventory) {
      if (s == null) continue
      val existing = merged[s.item]
      if (existing != null && s.enchantBonusDamage == 0 && existing.enchantBonusDamage == 0) {
        merged[s.item] = existing.copy(count = existing.count + s.count)
      } else if (existing == null) {
        merged[s.item] = s
      }
    }
    val expanded = mutableListOf<InventorySlot>()
    merged.values.sortedWith(compareBy({ it.item.category.ordinal }, { it.item.displayName })).forEach { slot ->
      var rem = slot.count
      while (rem > 0) {
        val stack = minOf(rem, 64)
        expanded.add(slot.copy(count = stack))
        rem -= stack
      }
    }
    for (i in inventory.indices) {
      inventory[i] = expanded.getOrNull(i)
    }
    publishInventory()
    showBanner("Inventario autoorganizado por categorías.")
  }

  fun moveSlotToHotbar(fromIndex: Int) {
    if (fromIndex !in 0 until 36) return
    val target = _hud.value.selectedHotbar
    val tmp = inventory[target]
    inventory[target] = inventory[fromIndex]
    inventory[fromIndex] = tmp
    publishInventory()
  }

  fun setInventoryFilter(category: ItemCategory) {
    _hud.update { it.copy(inventoryFilter = category) }
  }

  fun openPanel(panel: ActivePanel) {
    _hud.update { it.copy(activePanel = panel) }
  }

  fun toggleCircuitInspector() {
    _hud.update { it.copy(circuitInspectorOn = !it.circuitInspectorOn) }
  }

  fun switchGameMode(newMode: GameMode) {
    if (_hud.value.hardcoreLocked && newMode != GameMode.SPECTATOR) {
      showBanner("Mundo Extremo bloqueado: solo modo Espectador.")
      return
    }
    _hud.update {
      it.copy(
        gameMode = newMode,
        flying = newMode == GameMode.CREATIVE || newMode == GameMode.SPECTATOR,
      )
    }
    showBanner("Modo cambiado a ${newMode.label}")
  }

  fun switchDifficulty(newDiff: DifficultyLevel) {
    _hud.update { it.copy(difficulty = newDiff) }
  }

  fun switchTexturePack(pack: TexturePackType) {
    renderer.requestTexturePack(pack)
    _hud.update { it.copy(texturePack = pack) }
  }

  fun setRenderDistance(distance: Int) {
    val clamped = distance.coerceIn(2, 6)
    renderer.renderDistance = clamped
    _hud.update { it.copy(renderDistance = clamped) }
  }

  fun showBanner(msg: String) {
    _hud.update { it.copy(statusBanner = msg) }
  }

  fun clearBanner() {
    _hud.update { it.copy(statusBanner = null) }
  }

  fun saveAndExit(onDone: () -> Unit) {
    saveProgressInternal(forceHardcoreLock = _hud.value.hardcoreLocked, onDone = {
      lanManager.stopSession()
      onDone()
    })
  }

  override fun onCleared() {
    super.onCleared()
    if (lanRole != LanRole.NONE) {
      lanManager.stopSession()
    }
  }

  private fun saveProgressInternal(forceHardcoreLock: Boolean, onDone: (() -> Unit)? = null) {
    viewModelScope.launch {
      _hud.update { it.copy(isSaving = true) }
      val delta = world.encodeModifiedBlocks()
      if (lanRole != LanRole.CLIENT) {
        val state = _hud.value
        val updated = initialWorld.copy(
          gameMode = state.gameMode.name,
          difficulty = state.difficulty.name,
          dimension = state.dimension.name,
          hardcoreLocked = forceHardcoreLock || state.hardcoreLocked,
          dayTimeTicks = state.dayTimeTicks,
          weather = state.weather.name,
          playerX = px.toDouble(),
          playerY = py.toDouble(),
          playerZ = pz.toDouble(),
          health = state.health.toLong(),
          hunger = state.hunger.toLong(),
          xpLevel = state.xpLevel.toLong(),
          inventoryData = encodeInventory(),
          modifiedBlocksData = delta,
        )
        repository.saveWorldProgress(updated)
      }
      if (blocksPlacedSession > 0 || mobsDefeatedSession > 0) {
        repository.incrementStats(blocksPlacedSession, mobsDefeatedSession)
        blocksPlacedSession = 0
        mobsDefeatedSession = 0
      }
      _hud.update { it.copy(isSaving = false) }
      onDone?.invoke()
    }
  }
}
