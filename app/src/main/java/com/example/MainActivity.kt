package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.data.CountdownRepository
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.data.local.CountdownDatabase
import com.example.ui.CountdownMainShell
import com.example.ui.CountdownViewModel
import com.example.ui.theme.CountdownTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingEventIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        pendingEventIdState.value = intent?.getStringExtra(EXTRA_EVENT_ID)

        setContent {
            CountdownRoot(
                pendingEventId = pendingEventIdState.value,
                onConsumePendingEventId = { pendingEventIdState.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val eventId = intent.getStringExtra(EXTRA_EVENT_ID)
        if (!eventId.isNullOrBlank()) {
            pendingEventIdState.value = eventId
        }
    }

    companion object {
        const val EXTRA_EVENT_ID = "com.example.EXTRA_EVENT_ID"
    }
}

@Composable
private fun CountdownRoot(
    pendingEventId: String?,
    onConsumePendingEventId: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember(context) {
        PreferencesRepository(context.applicationContext)
    }
    val userPrefsState by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = null
    )

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val prefs = userPrefsState ?: UserPreferences()

    CountdownTheme(darkTheme = prefs.darkMode) {
        if (userPrefsState == null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onBackground,
                        strokeWidth = 2.dp
                    )
                }
            }
            return@CountdownTheme
        }

        val user = currentUser
        val useLocalMode = prefs.useLocalMode

        if (user == null && !useLocalMode) {
            AuthScreen(
                onAuthSuccess = {
                    scope.launch { preferencesRepository.setUseLocalMode(false) }
                    currentUser = Firebase.auth.currentUser
                },
                onContinueLocal = {
                    scope.launch { preferencesRepository.setUseLocalMode(true) }
                }
            )
        } else {
            val activeUid = user?.uid
            val sessionKey = activeUid ?: "local_only_session"
            key(sessionKey) {
                val viewModel: CountdownViewModel = viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            val localDao = CountdownDatabase
                                .getInstance(app.applicationContext)
                                .localCountdownDao()
                            val repository = CountdownRepository(
                                db = db,
                                localDao = localDao,
                                appContext = app.applicationContext
                            )
                            val prefsRepo = PreferencesRepository(app.applicationContext)
                            CountdownViewModel(
                                repository = repository,
                                preferencesRepository = prefsRepo,
                                currentUserId = activeUid
                            )
                        }
                    }
                )

                CountdownMainShell(
                    viewModel = viewModel,
                    isCloudSynced = user != null,
                    userDisplayName = user?.displayName,
                    userEmail = user?.email,
                    pendingEventId = pendingEventId,
                    onConsumePendingEventId = onConsumePendingEventId,
                    onCloudSignInSuccess = {
                        scope.launch { preferencesRepository.setUseLocalMode(false) }
                        currentUser = Firebase.auth.currentUser
                    },
                    onFullSignOut = {
                        scope.launch { preferencesRepository.setUseLocalMode(false) }
                    }
                )
            }
        }
    }
}
