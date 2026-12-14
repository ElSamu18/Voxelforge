package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.VoxelRepository
import com.example.data.model.EditionType
import com.example.data.model.MultiplayerRoom
import com.example.data.model.SavedWorld
import com.example.data.model.TexturePackType
import com.example.data.model.UserProfile
import com.example.ui.auth.AuthScreen
import com.example.ui.game.GameScreen
import com.example.ui.game.GameViewModel
import com.example.ui.menu.MainMenuScreen
import com.example.ui.menu.MenuViewModel
import com.example.ui.theme.VoxelForgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private sealed interface AppRoute {
  data object Menu : AppRoute
  data class ActiveGame(
    val sessionKey: String,
    val world: SavedWorld,
    val room: MultiplayerRoom?,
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
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    val uid = user.uid
    val displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Constructor"
    key(uid) {
      AuthenticatedAppShell(
        currentUserId = uid,
        playerDisplayName = displayName,
      )
    }
  }
}

@Composable
private fun AuthenticatedAppShell(
  currentUserId: String,
  playerDisplayName: String,
) {
  var route by remember(currentUserId) { mutableStateOf<AppRoute>(AppRoute.Menu) }

  val menuViewModel: MenuViewModel = viewModel(
    key = "menu_$currentUserId",
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY])
        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
        MenuViewModel(VoxelRepository(db), currentUserId, playerDisplayName)
      }
    },
  )

  when (val active = route) {
    AppRoute.Menu -> {
      MainMenuScreen(
        viewModel = menuViewModel,
        playerDisplayName = playerDisplayName,
        onLaunchWorld = { world, profile ->
          route = AppRoute.ActiveGame(
            sessionKey = "w_${world.id}_${System.currentTimeMillis()}",
            world = world,
            room = null,
            profile = profile,
          )
        },
        onLaunchMultiplayer = { room, profile ->
          val wrapperWorld = SavedWorld(
            id = room.id,
            userId = currentUserId,
            name = room.roomName,
            seed = room.seed,
            gameMode = room.gameMode,
            dimension = room.dimension,
            modifiedBlocksData = room.worldDeltaData,
          )
          route = AppRoute.ActiveGame(
            sessionKey = "r_${room.id}_${System.currentTimeMillis()}",
            world = wrapperWorld,
            room = room,
            profile = profile,
          )
        },
      )
    }

    is AppRoute.ActiveGame -> {
      val gameViewModel: GameViewModel = viewModel(
        key = "${currentUserId}_${active.sessionKey}",
        factory = viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
            GameViewModel(
              repository = VoxelRepository(db),
              currentUserId = currentUserId,
              initialWorld = active.world,
              multiplayerRoom = active.room,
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
