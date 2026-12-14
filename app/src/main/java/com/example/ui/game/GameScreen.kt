package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GameMode
import com.example.engine.BlockType
import com.example.engine.LanRole
import com.example.engine.VoxelGLSurfaceView
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay

@Composable
fun GameScreen(
  viewModel: GameViewModel,
  onExitToMenu: () -> Unit,
) {
  val hud by viewModel.hud.collectAsStateWithLifecycle()

  BackHandler {
    if (hud.activePanel != ActivePanel.NONE) {
      viewModel.openPanel(ActivePanel.NONE)
    } else {
      viewModel.openPanel(ActivePanel.PAUSE_SETTINGS)
    }
  }

  LaunchedEffect(hud.statusBanner) {
    if (hud.statusBanner != null) {
      delay(2600L)
      viewModel.clearBanner()
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    // 3D OpenGL ES Voxel World Viewport
    VoxelGLSurfaceView(
      renderer = viewModel.renderer,
      onLookDrag = { dx, dy -> viewModel.onLookDrag(dx, dy) },
      onTapWorld = { viewModel.placeOrInteract() },
      modifier = Modifier.fillMaxSize(),
    )

    // Center Crosshair
    Canvas(modifier = Modifier.align(Alignment.Center).size(18.dp)) {
      val cx = size.width / 2f
      val cy = size.height / 2f
      drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - 8f, cy), Offset(cx + 8f, cy), strokeWidth = 2.5f)
      drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy - 8f), Offset(cx, cy + 8f), strokeWidth = 2.5f)
    }

    // Safe-area HUD Overlay
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(10.dp),
    ) {
      // TOP HUD: Status, Biome, Coords, Boss Bar, Top Actions
      Column(
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Left Stats Pill
          Surface(
            color = Color(0xAA0D141C),
            shape = MaterialTheme.shapes.medium,
          ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
              Text(
                text = "${hud.dimension.label} · ${hud.biomeLabel} (${hud.playerCoords})",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE2E8F0),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("♥ ${hud.health}/20", style = MaterialTheme.typography.labelLarge, color = Color(0xFFF87171))
                Text("🍖 ${hud.hunger}/20", style = MaterialTheme.typography.labelLarge, color = Color(0xFFFBBF24))
                Text("🛡 ${hud.armor}", style = MaterialTheme.typography.labelLarge, color = Color(0xFF38BDF8))
                Text("★ XP ${hud.xpLevel}", style = MaterialTheme.typography.labelLarge, color = Color(0xFF34D399))
              }
              if (hud.lanRole != LanRole.NONE) {
                val lanText = if (hud.lanRole == LanRole.HOST) {
                  "LAN Anfitrión ${hud.lanAddressLabel ?: ""} · ${hud.lanPlayersCount} jug."
                } else {
                  "LAN Conectado · ${hud.lanPlayersCount} jug."
                }
                Text(
                  text = lanText,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color(0xFF38BDF8),
                )
              }
            }
          }

          // Top-Right Quick Buttons
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(
              onClick = { viewModel.toggleCircuitInspector() },
              containerColor = if (hud.circuitInspectorOn) MaterialTheme.colorScheme.secondary else Color(0xBB141E29),
              contentColor = Color.White,
              modifier = Modifier.size(48.dp).testTag("circuit_inspector_button"),
            ) {
              Icon(Icons.Default.ElectricBolt, contentDescription = "Inspector de Circuitos")
            }
            SmallFloatingActionButton(
              onClick = { viewModel.openPanel(ActivePanel.CRAFTING) },
              containerColor = Color(0xBB141E29),
              contentColor = Color.White,
              modifier = Modifier.size(48.dp).testTag("craft_button"),
            ) {
              Icon(Icons.Default.Handyman, contentDescription = "Mesa de Crafteo")
            }
            SmallFloatingActionButton(
              onClick = { viewModel.openPanel(ActivePanel.PAUSE_SETTINGS) },
              containerColor = Color(0xBB141E29),
              contentColor = Color.White,
              modifier = Modifier.size(48.dp).testTag("pause_button"),
            ) {
              Icon(Icons.Default.Pause, contentDescription = "Pausa y Dimensiones")
            }
          }
        }

        // Boss Bar (Void Dragon / Coloso Mini-Boss)
        if (hud.bossLabel != null) {
          Surface(
            color = Color(0xBB1C0E24),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(0.7f).align(Alignment.CenterHorizontally),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
              Text(
                text = hud.bossLabel!!,
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFE9D5FF),
                modifier = Modifier.align(Alignment.CenterHorizontally),
              )
              Spacer(Modifier.height(4.dp))
              LinearProgressIndicator(
                progress = { hud.bossHpFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = Color(0xFFA855F7),
              )
            }
          }
        }

        // Target Block / Mob / Circuit Helper Banner
        val infoLine = buildString {
          hud.targetMobLabel?.let { append("Objetivo: $it") }
          hud.targetBlockName?.let {
            if (isNotEmpty()) append(" · ")
            append(it)
            if (hud.targetBlockIsCircuit) append(" [Energía: ${hud.targetCircuitPower}]")
          }
        }
        if (infoLine.isNotEmpty()) {
          Surface(
            color = Color(0x990D141C),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.CenterHorizontally),
          ) {
            Text(
              text = infoLine,
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFF7DD3FC),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
          }
        }

        hud.circuitHelperTip?.let { tip ->
          Surface(
            color = Color(0xCC0E3A54),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.align(Alignment.CenterHorizontally),
          ) {
            Text(
              text = tip,
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFBAE6FD),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        hud.statusBanner?.let { banner ->
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.CenterHorizontally),
          ) {
            Text(
              text = banner,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }
      }

      // BOTTOM-LEFT: Analog Movement Thumbstick
      VirtualThumbstick(
        onMove = { mx, my ->
          viewModel.moveInputX = mx
          viewModel.moveInputY = my
        },
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(bottom = 72.dp, start = 4.dp),
      )

      // BOTTOM-RIGHT: Action Buttons (Attack/Mine, Place/Use, Jump, Fly, Shield)
      Column(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(bottom = 72.dp, end = 4.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (hud.gameMode == GameMode.CREATIVE || hud.gameMode == GameMode.SPECTATOR) {
            FilledIconButton(
              onClick = { viewModel.toggleFly() },
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (hud.flying) MaterialTheme.colorScheme.secondary else Color(0xBB1E293B),
              ),
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Default.Flight, contentDescription = "Alternar vuelo")
            }
          }
          if (hud.flying || hud.gameMode == GameMode.SPECTATOR) {
            FilledIconButton(
              onClick = { viewModel.descendFly() },
              colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xBB1E293B)),
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Default.ArrowDownward, contentDescription = "Descender")
            }
          }
          if (hud.slots.getOrNull(hud.selectedHotbar)?.item == BlockType.SHIELD) {
            FilledIconButton(
              onClick = { viewModel.toggleShield(!hud.blockingShield) },
              colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (hud.blockingShield) MaterialTheme.colorScheme.tertiary else Color(0xBB1E293B),
              ),
              modifier = Modifier.size(48.dp),
            ) {
              Icon(Icons.Default.Shield, contentDescription = "Escudo")
            }
          }
          FilledIconButton(
            onClick = { viewModel.jumpOrAscend() },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xCC1E293B)),
            modifier = Modifier.size(52.dp).testTag("jump_button"),
          ) {
            Icon(Icons.Default.ArrowUpward, contentDescription = "Saltar o Subir")
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          FilledIconButton(
            onClick = { viewModel.attackOrMine() },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xDDEE4444)),
            modifier = Modifier.size(56.dp).testTag("attack_mine_button"),
          ) {
            Icon(Icons.Default.Gavel, contentDescription = "Picar o Atacar")
          }
          FilledIconButton(
            onClick = { viewModel.placeOrInteract() },
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(56.dp).testTag("place_interact_button"),
          ) {
            Icon(Icons.Default.Build, contentDescription = "Colocar o Usar")
          }
        }
      }

      // BOTTOM-CENTER: 9-Slot Hotbar + Bag button
      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = Color(0xCC0D141C),
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            for (i in 0..7) {
              val slot = hud.slots.getOrNull(i)
              val selected = i == hud.selectedHotbar
              Box(
                modifier = Modifier
                  .size(width = 38.dp, height = 48.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(if (selected) Color(0xFF0C4A36) else Color(0xFF1E293B))
                  .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF334155),
                    shape = RoundedCornerShape(6.dp),
                  )
                  .clickable { viewModel.selectHotbar(i) }
                  .padding(2.dp),
                contentAlignment = Alignment.Center,
              ) {
                if (slot != null) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = slot.item.displayName.take(5),
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      maxLines = 1,
                      overflow = TextOverflow.Clip,
                    )
                    Text(
                      text = "${slot.count}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
            }
            FilledIconButton(
              onClick = { viewModel.openPanel(ActivePanel.INVENTORY) },
              colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
              modifier = Modifier.size(48.dp).testTag("inventory_button"),
            ) {
              Icon(Icons.Default.Backpack, contentDescription = "Inventario")
            }
          }
        }
      }

      // Modal Overlay Panels (Inventory, Crafting, Enchanting, Trading, Pause, Death)
      Box(modifier = Modifier.align(Alignment.Center)) {
        GameModalPanels(
          hud = hud,
          viewModel = viewModel,
          onSaveAndExit = { viewModel.saveAndExit(onExitToMenu) },
        )
      }
    }
  }
}

@Composable
private fun VirtualThumbstick(
  onMove: (x: Float, y: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var knobOffset by remember { mutableStateOf(Offset.Zero) }
  val maxRadius = 46f

  Box(
    modifier = modifier
      .size(116.dp)
      .clip(CircleShape)
      .background(Color(0x660D141C))
      .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
      .pointerInput(Unit) {
        detectDragGestures(
          onDragEnd = {
            knobOffset = Offset.Zero
            onMove(0f, 0f)
          },
          onDragCancel = {
            knobOffset = Offset.Zero
            onMove(0f, 0f)
          },
          onDrag = { change, dragAmount ->
            change.consume()
            val nx = knobOffset.x + dragAmount.x
            val ny = knobOffset.y + dragAmount.y
            val dist = sqrt(nx * nx + ny * ny)
            knobOffset = if (dist > maxRadius) {
              Offset(nx / dist * maxRadius, ny / dist * maxRadius)
            } else {
              Offset(nx, ny)
            }
            onMove(knobOffset.x / maxRadius, -knobOffset.y / maxRadius)
          },
        )
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
        .size(48.dp)
        .clip(CircleShape)
        .background(Color.White.copy(alpha = 0.45f)),
    )
  }
}
