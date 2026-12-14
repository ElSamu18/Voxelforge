package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AppDatabase
import com.example.data.local.LocalVoxelRepository
import com.example.data.model.EditionType
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UserProfile
import com.example.engine.LanMultiplayerManager
import com.example.engine.LanRole
import com.example.engine.LanWorldSnapshot
import com.example.ui.game.GameScreen
import com.example.ui.game.GameViewModel
import com.example.ui.menu.MainMenuScreen
import com.example.ui.menu.MenuViewModel
import com.example.ui.theme.VoxelForgeTheme

private sealed interface AppRoute {
  data object Menu : AppRoute
  data class ActiveGame(
    val sessionKey: String,
    val world: SavedWorld,
    val lanRole: LanRole,
    val lanSnapshot: LanWorldSnapshot?,
    val profile: UserProfile?,
  ) : AppRoute
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      VoxelForgeTheme {
        AppContent()
      }
    }
  }
}

@Composable
fun AppContent() {
  val lanManager = remember { LanMultiplayerManager() }
  var route by remember { mutableStateOf<AppRoute>(AppRoute.Menu) }

  val menuViewModel: MenuViewModel = viewModel(
    key = "native_menu",
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY])
        val db = AppDatabase.getInstance(app)
        MenuViewModel(
          repository = LocalVoxelRepository(db.voxelDao()),
          lanManager = lanManager,
        )
      }
    },
  )

  when (val active = route) {
    AppRoute.Menu -> {
      MainMenuScreen(
        viewModel = menuViewModel,
        onLaunchWorld = { world, asLanHost, profile ->
          route = AppRoute.ActiveGame(
            sessionKey = "w_${world.id}_${System.currentTimeMillis()}",
            world = world,
            lanRole = if (asLanHost) LanRole.HOST else LanRole.NONE,
            lanSnapshot = null,
            profile = profile,
          )
        },
        onJoinLanWorld = { snapshot, profile ->
          val wrapperWorld = SavedWorld(
            id = "lan_client_${snapshot.hostIp}_${snapshot.tcpPort}",
            name = snapshot.roomName,
            seed = snapshot.seed,
            gameMode = snapshot.gameMode.name,
            dimension = snapshot.dimension.name,
            modifiedBlocksData = snapshot.deltaData,
          )
          route = AppRoute.ActiveGame(
            sessionKey = "lan_${snapshot.hostIp}_${System.currentTimeMillis()}",
            world = wrapperWorld,
            lanRole = LanRole.CLIENT,
            lanSnapshot = snapshot,
            profile = profile,
          )
        },
      )
    }

    is AppRoute.ActiveGame -> {
      val gameViewModel: GameViewModel = viewModel(
        key = active.sessionKey,
        factory = viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = AppDatabase.getInstance(app)
            GameViewModel(
              repository = LocalVoxelRepository(db.voxelDao()),
              lanManager = lanManager,
              initialWorld = active.world,
              lanRole = active.lanRole,
              lanSnapshot = active.lanSnapshot,
              playerName = active.profile?.displayName ?: "Constructor",
              initialEdition = active.profile?.editionEnum() ?: EditionType.MOBILE_BEDROCK,
              initialRenderDistance = (active.profile?.renderDistance ?: 4L).toInt(),
              initialTexturePack = active.profile?.texturePackEnum() ?: TexturePackType.CLASSIC,
            )
          }
        },
      )
      GameScreen(
        viewModel = gameViewModel,
        onExitToMenu = { route = AppRoute.Menu },
      )
    }
  }
}
