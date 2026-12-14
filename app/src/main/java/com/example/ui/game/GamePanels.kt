package com.example.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DifficultyLevel
import com.example.data.model.DimensionType
import com.example.data.model.GameMode
import com.example.data.model.TexturePackType
import com.example.engine.CraftingSystem
import com.example.engine.ItemCategory
import kotlin.math.roundToInt

@Composable
fun GameModalPanels(
  hud: GameHudState,
  viewModel: GameViewModel,
  onSaveAndExit: () -> Unit,
) {
  if (hud.isDead) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = if (hud.hardcoreLocked) "FIN DE PARTIDA EXTREMA" else "¡Has caído!",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.error,
          )
          Text(
            text = if (hud.hardcoreLocked) {
              "Tu mundo Extremo ha quedado bloqueado permanentemente. Puedes observarlo en modo Espectador o volver al menú."
            } else {
              "Reaparece en el punto de inicio para continuar tu aventura."
            },
            style = MaterialTheme.typography.bodyMedium,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onSaveAndExit) { Text("Salir al Menú") }
            Button(onClick = { viewModel.respawnAfterDeath() }) {
              Text(if (hud.hardcoreLocked) "Modo Espectador" else "Reaparecer")
            }
          }
        }
      }
    }
    return
  }

  if (hud.activePanel == ActivePanel.NONE) return

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Card(
      modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
      shape = MaterialTheme.shapes.large,
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val title = when (hud.activePanel) {
            ActivePanel.INVENTORY -> "Inventario Inteligente"
            ActivePanel.CRAFTING -> "Crafteo y Horno"
            ActivePanel.ENCHANTING -> "Mesa de Encantamientos (XP: ${hud.xpLevel})"
            ActivePanel.BREWING -> "Alquimia y Pociones"
            ActivePanel.TRADING -> "Comercio con Aldeano"
            ActivePanel.PAUSE_SETTINGS -> "Pausa · Modos y Dimensiones"
            ActivePanel.CIRCUIT_GUIDE -> "Asistente de Automatización"
            ActivePanel.NONE -> ""
          }
          Text(title, style = MaterialTheme.typography.titleLarge)
          IconButton(onClick = { viewModel.openPanel(ActivePanel.NONE) }) {
            Icon(Icons.Default.Close, contentDescription = "Cerrar panel")
          }
        }

        Spacer(Modifier.height(8.dp))

        when (hud.activePanel) {
          ActivePanel.INVENTORY -> InventoryPanelBody(hud, viewModel)
          ActivePanel.CRAFTING -> CraftingPanelBody(hud, viewModel, filterStation = null)
          ActivePanel.BREWING -> CraftingPanelBody(hud, viewModel, filterStation = "Alquimia")
          ActivePanel.ENCHANTING -> EnchantingPanelBody(hud, viewModel)
          ActivePanel.TRADING -> TradingPanelBody(hud, viewModel)
          ActivePanel.CIRCUIT_GUIDE -> CircuitGuideBody()
          ActivePanel.PAUSE_SETTINGS -> PauseSettingsBody(hud, viewModel, onSaveAndExit)
          ActivePanel.NONE -> Unit
        }
      }
    }
  }
}

@Composable
private fun InventoryPanelBody(hud: GameHudState, viewModel: GameViewModel) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = { viewModel.autoSortInventory() },
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Autoorganizar")
      }
      OutlinedButton(onClick = { viewModel.openPanel(ActivePanel.CRAFTING) }) {
        Text("Ir a Crafteo")
      }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(ItemCategory.entries) { cat ->
        FilterChip(
          selected = hud.inventoryFilter == cat,
          onClick = { viewModel.setInventoryFilter(cat) },
          label = { Text(cat.label) },
        )
      }
    }
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = 86.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.heightIn(max = 320.dp),
    ) {
      itemsIndexed(hud.slots) { index, slot ->
        val visible = hud.inventoryFilter == ItemCategory.ALL || slot?.item?.category == hud.inventoryFilter
        if (visible) {
          Surface(
            color = if (index == hud.selectedHotbar) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
              .height(66.dp)
              .clickable { viewModel.moveSlotToHotbar(index) },
          ) {
            Column(
              modifier = Modifier.padding(6.dp),
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = slot?.item?.displayName ?: "Vacío",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (slot != null) {
                Text(
                  text = "x${slot.count}" + if (slot.enchantBonusDamage > 0) " ★" else "",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
    }
    Text(
      "Toca cualquier ranura para equiparla en tu barra rápida activa.",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun CraftingPanelBody(hud: GameHudState, viewModel: GameViewModel, filterStation: String?) {
  val list = if (filterStation == null) CraftingSystem.recipes else CraftingSystem.recipes.filter { it.station == filterStation }
  LazyColumn(
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.heightIn(max = 420.dp),
  ) {
    items(list, key = { it.id }) { recipe ->
      val canCraft = hud.gameMode == GameMode.CREATIVE || recipe.ingredients.all { viewModel.countOf(it.item) >= it.count }
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("${recipe.outputCount}x ${recipe.output.displayName} (${recipe.station})", style = MaterialTheme.typography.titleMedium)
            Text(
              recipe.ingredients.joinToString(" + ") { "${it.count} ${it.item.displayName}" },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = { viewModel.craftRecipe(recipe) },
            enabled = canCraft,
          ) {
            Text("Crear")
          }
        }
      }
    }
  }
}

@Composable
private fun EnchantingPanelBody(hud: GameHudState, viewModel: GameViewModel) {
  val held = hud.slots.getOrNull(hud.selectedHotbar)
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "Objeto seleccionado: ${held?.item?.displayName ?: "Ninguno (selecciona un arma o pico)"}",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.primary,
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(CraftingSystem.enchantments, key = { it.id }) { enc ->
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(enc.name, style = MaterialTheme.typography.titleMedium)
              Text(enc.description, style = MaterialTheme.typography.bodyMedium)
              Text("Costo: ${enc.xpCost} XP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            Button(
              onClick = { viewModel.applyEnchantment(enc) },
              enabled = held != null && (hud.xpLevel >= enc.xpCost || hud.gameMode == GameMode.CREATIVE),
            ) {
              Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Encantar")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TradingPanelBody(hud: GameHudState, viewModel: GameViewModel) {
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    items(CraftingSystem.villagerTrades, key = { it.id }) { offer ->
      val canAfford = hud.gameMode == GameMode.CREATIVE || viewModel.countOf(offer.costItem) >= offer.costCount
      Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(offer.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
          Button(onClick = { viewModel.tradeWithVillager(offer) }, enabled = canAfford) {
            Text("Comerciar")
          }
        }
      }
    }
  }
}

@Composable
private fun CircuitGuideBody() {
  Column(
    modifier = Modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small) {
      Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
          "Capa de Accesibilidad: Al sostener un componente lógico o activar el Inspector, verás marcadores de energía en tiempo real.",
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
    Text("1. Fuentes de Energía: Palanca (toca Usar para alternar), Placa de Presión (písala), Antorcha de Energía (siempre encendida) y Observador.", style = MaterialTheme.typography.bodyMedium)
    Text("2. Transmisión: El Cable de Energía transmite señal hasta 15 bloques de distancia.", style = MaterialTheme.typography.bodyMedium)
    Text("3. Actuadores: Pistón (empuja bloques), Dispensador (dispara flechas), Lámpara (ilumina), Raíl Propulsor (acelera vagonetas) y TNT (detona).", style = MaterialTheme.typography.bodyMedium)
    Text("4. Almacenamiento: Tolvas y Cofres para granjas automáticas.", style = MaterialTheme.typography.bodyMedium)
  }
}

@Composable
private fun PauseSettingsBody(
  hud: GameHudState,
  viewModel: GameViewModel,
  onSaveAndExit: () -> Unit,
) {
  Column(
    modifier = Modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text("Modo de Juego", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(GameMode.entries) { m ->
        FilterChip(
          selected = hud.gameMode == m,
          onClick = { viewModel.switchGameMode(m) },
          label = { Text(m.label) },
        )
      }
    }
    Text("Dificultad", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(DifficultyLevel.entries) { d ->
        FilterChip(
          selected = hud.difficulty == d,
          onClick = { viewModel.switchDifficulty(d) },
          label = { Text(d.label) },
        )
      }
    }
    Text("Viaje Rápido entre Dimensiones", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(DimensionType.entries) { dim ->
        FilterChip(
          selected = hud.dimension == dim,
          onClick = { viewModel.travelToDimension(dim) },
          label = { Text(dim.label) },
        )
      }
    }
    Text("Texturas en Vivo", style = MaterialTheme.typography.labelLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      items(TexturePackType.entries) { pk ->
        FilterChip(
          selected = hud.texturePack == pk,
          onClick = { viewModel.switchTexturePack(pk) },
          label = { Text(pk.label) },
        )
      }
    }
    Text("Distancia LOD: ${hud.renderDistance} chunks", style = MaterialTheme.typography.labelLarge)
    Slider(
      value = hud.renderDistance.toFloat(),
      onValueChange = { viewModel.setRenderDistance(it.roundToInt()) },
      valueRange = 2f..6f,
      steps = 3,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(onClick = { viewModel.openPanel(ActivePanel.CIRCUIT_GUIDE) }, modifier = Modifier.weight(1f)) {
        Text("Guía Circuitos")
      }
      Button(
        onClick = onSaveAndExit,
        enabled = !hud.isSaving,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = Modifier.weight(1f).testTag("save_and_exit_button"),
      ) {
        Text(if (hud.isSaving) "Guardando..." else "Guardar y Salir")
      }
    }
  }
}
