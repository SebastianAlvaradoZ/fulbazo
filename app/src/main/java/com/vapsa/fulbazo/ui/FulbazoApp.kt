package com.vapsa.fulbazo.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vapsa.fulbazo.R
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.NavigationBarItemDefaults
import com.vapsa.fulbazo.ui.components.CircleIconButton
import com.vapsa.fulbazo.ui.components.cardBorder
import com.vapsa.fulbazo.ui.theme.isDarkSurface
import com.vapsa.fulbazo.ui.invitations.InvitationBadgeViewModel
import com.vapsa.fulbazo.ui.messages.MessagesBadgeViewModel
import com.vapsa.fulbazo.ui.navigation.AppNavHost
import com.vapsa.fulbazo.ui.navigation.AppRoutes
import com.vapsa.fulbazo.ui.navigation.TopLevelDestination
import com.vapsa.fulbazo.ui.theme.OnBrand
import com.vapsa.fulbazo.ui.theme.brandGradient

/**
 * Raíz de la app. Si hay una sesión guardada abre directo en el Mapa; si no, en el
 * Login. Mientras la busca se ve el logo.
 *
 * @param requestedRoute pantalla que pidió una notificación o el widget.
 */
@Composable
fun FulbazoApp(
    requestedRoute: String? = null,
    onRouteOpened: () -> Unit = {},
    sessionViewModel: SessionViewModel = hiltViewModel(),
) {
    val sessionStart by sessionViewModel.start.collectAsStateWithLifecycle()
    if (sessionStart == SessionStart.CHECKING) {
        StartScreen()
    } else {
        FulbazoContent(
            startDestination = if (sessionStart == SessionStart.SIGNED_IN) AppRoutes.MAP else AppRoutes.LOGIN,
            requestedRoute = requestedRoute,
            onRouteOpened = onRouteOpened,
        )
    }
}

/** El logo sobre el verde de la marca mientras se recupera la sesión. */
@Composable
private fun StartScreen() {
    StatusBarIcons(lightIcons = true)
    Box(
        Modifier
            .fillMaxSize()
            .background(brandGradient()),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_fulbazo_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(112.dp),
        )
    }
}

/** Contenedor principal: TopAppBar, NavigationBar y el grafo de navegación. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FulbazoContent(
    startDestination: String,
    requestedRoute: String?,
    onRouteOpened: () -> Unit,
    badgeViewModel: InvitationBadgeViewModel = hiltViewModel(),
    connectivityViewModel: ConnectivityViewModel = hiltViewModel(),
    messagesBadgeViewModel: MessagesBadgeViewModel = hiltViewModel(),
) {
    val isOnline by connectivityViewModel.isOnline.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentTopLevel = TopLevelDestination.entries.firstOrNull { destination ->
        currentDestination?.hierarchy?.any { it.route == destination.route } == true
    }
    val isLoggedIn = currentTopLevel != null

    // Pantallas internas cuya barra superior también lleva el degradado verde.
    val brandHeaderRoute = currentDestination?.route in setOf(AppRoutes.MATCH_DETAIL, AppRoutes.PLAYER)

    // Íconos claros en la barra de estado mientras se ve una barra verde.
    StatusBarIcons(lightIcons = isLoggedIn || brandHeaderRoute || isSystemInDarkTheme())
    val pendingInvitations by badgeViewModel.pendingCount.collectAsStateWithLifecycle()
    val unreadMessages by messagesBadgeViewModel.unreadCount.collectAsStateWithLifecycle()

    NotificationPermissionRequest(enabled = isLoggedIn)

    // Al tocar la notificación o el widget se abre su pantalla; si no había sesión,
    // espera a que se inicie. Login y Registro son las únicas pantallas sin sesión.
    val hasSession = currentDestination != null &&
        currentDestination.route !in setOf(AppRoutes.LOGIN, AppRoutes.REGISTER)
    LaunchedEffect(requestedRoute, hasSession) {
        if (requestedRoute != null && hasSession) {
            navController.navigate(requestedRoute) {
                // Queda sobre la pantalla principal: Atrás vuelve al Mapa.
                popUpTo(AppRoutes.MAP)
                launchSingleTop = true
            }
            onRouteOpened()
        }
    }

    Scaffold(
        // Las pantallas internas tienen su propia barra y se encargan de la barra de
        // estado; así su color (por ejemplo, el degradado verde) llega hasta arriba.
        contentWindowInsets = if (currentTopLevel != null) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
        topBar = {
            if (currentTopLevel != null) {
                // Barra con el degradado verde de la marca y el logo.
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_fulbazo_logo),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            // El título cambia con un fundido y un leve desplazamiento vertical.
                            AnimatedContent(
                                targetState = currentTopLevel,
                                transitionSpec = {
                                    (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(280)) { it / 3 })
                                        .togetherWith(fadeOut(tween(120)) + slideOutVertically(tween(200)) { -it / 3 })
                                },
                                label = "titulo",
                            ) { destination ->
                                Text(stringResource(destination.labelRes))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = OnBrand,
                        actionIconContentColor = OnBrand,
                    ),
                    // Degradado de la marca con la parte de abajo redondeada (en Perfil
                    // sigue la portada verde, que ya se redondea más abajo).
                    modifier = Modifier
                        .clip(if (currentTopLevel == TopLevelDestination.PROFILE) RectangleShape else TopBarShape)
                        .background(brandGradient()),
                    actions = {
                        CircleIconButton(
                            painter = painterResource(R.drawable.ic_chat),
                            contentDescription = null,
                            onClick = { navController.navigate(AppRoutes.MESSAGES) },
                            onBrand = true,
                        ) {
                            BadgedBox(
                                badge = {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = unreadMessages > 0,
                                        enter = scaleIn() + fadeIn(),
                                        exit = scaleOut() + fadeOut(),
                                    ) {
                                        Badge { Text(unreadMessages.toString()) }
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chat),
                                    contentDescription = stringResource(R.string.messages_open),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        CircleIconButton(
                            painter = painterResource(R.drawable.ic_notifications),
                            contentDescription = null,
                            onClick = { navController.navigate(AppRoutes.INVITATIONS) },
                            onBrand = true,
                        ) {
                            BadgedBox(
                                badge = {
                                    // El contador aparece con una pequeña animación de escala.
                                    // Versión general: el espacio del contador es una fila (RowScope).
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = pendingInvitations > 0,
                                        enter = scaleIn() + fadeIn(),
                                        exit = scaleOut() + fadeOut(),
                                    ) {
                                        Badge { Text(pendingInvitations.toString()) }
                                    }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_notifications),
                                    contentDescription = stringResource(R.string.invitations_open),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                    },
                )
            }
        },
        bottomBar = {
            // Login y Registro se muestran sin las barras principales.
            if (currentTopLevel != null) {
                FloatingNavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        NavigationBarItem(
                            colors = floatingNavItemColors(),
                            selected = destination == currentTopLevel,
                            onClick = {
                                navController.navigate(destination.route) {
                                    // Mapa es la raíz del historial después de iniciar sesión.
                                    popUpTo(AppRoutes.MAP) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                // El ícono activo crece un poco (la píldora ya se anima sola).
                                val iconScale by animateFloatAsState(
                                    targetValue = if (destination == currentTopLevel) 1.12f else 1f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                                    label = "escalaIcono",
                                )
                                Icon(
                                    painter = painterResource(destination.iconRes),
                                    contentDescription = null,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            OfflineBanner(visible = !isOnline)
            AppNavHost(
                navController = navController,
                modifier = Modifier.weight(1f),
                startDestination = startDestination,
            )
        }
    }
}

private val TopBarShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)

/**
 * Barra de navegación flotante: una píldora con esquinas de 32 dp separada de los
 * bordes, con sombra en claro y un filo verde en oscuro.
 */
@Composable
private fun FloatingNavigationBar(content: @Composable RowScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkSurface()
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = if (dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest,
            shadowElevation = if (dark) 0.dp else 10.dp,
            border = cardBorder(),
        ) {
            NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier.height(72.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun floatingNavItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Cambia el color de los íconos de la barra de estado (hora, batería…). */
@Composable
private fun StatusBarIcons(lightIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !lightIcons
    }
}

/** Aviso discreto arriba de todas las pantallas cuando no hay internet. */
@Composable
private fun OfflineBanner(visible: Boolean) {
    AnimatedVisibility(visible = visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(OFFLINE_BANNER_TAG),
        ) {
            Text(
                stringResource(R.string.offline_banner),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

const val OFFLINE_BANNER_TAG = "offline_banner"

/**
 * En Android 13+ las notificaciones requieren permiso. Se pide una vez,
 * después de iniciar sesión.
 */
@Composable
private fun NotificationPermissionRequest(enabled: Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var alreadyAsked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        alreadyAsked = true
    }
    LaunchedEffect(enabled) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (enabled && !granted && !alreadyAsked) {
            alreadyAsked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
