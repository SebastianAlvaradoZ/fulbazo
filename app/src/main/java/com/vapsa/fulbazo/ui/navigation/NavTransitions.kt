package com.vapsa.fulbazo.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.navigation.NavBackStackEntry

/**
 * Transiciones entre pantallas (si el sistema tiene las animaciones apagadas,
 * Compose las salta solo):
 * - Entre pestañas de la barra inferior: "fade through" de Material. La pantalla
 *   anterior se desvanece rápido y la nueva entra con un leve desplazamiento hacia
 *   el lado de la pestaña elegida (a la derecha si está más a la derecha). El Mapa
 *   solo se funde, para que Google Maps no se arrastre.
 * - Al abrir una pantalla interna: entra deslizándose desde la derecha.
 * - Al volver: sale deslizándose hacia la derecha.
 */
private const val DURATION_MS = 300
private const val FADE_OUT_MS = 90

/** Curva "emphasized decelerate" de Material 3: arranca rápido y frena suave. */
private val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

private val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet() +
    setOf(AppRoutes.LOGIN)

private fun AnimatedContentTransitionScope<NavBackStackEntry>.isBetweenTopLevel(): Boolean =
    initialState.destination.route in topLevelRoutes && targetState.destination.route in topLevelRoutes

private fun NavBackStackEntry.tabIndex(): Int =
    TopLevelDestination.entries.indexOfFirst { it.route == destination.route }

/** 1 si la pestaña destino está a la derecha, -1 a la izquierda, 0 si alguna es el Mapa o el Login. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabDirection(): Int {
    val from = initialState.tabIndex()
    val to = targetState.tabIndex()
    val involvesMap = initialState.destination.route == AppRoutes.MAP || targetState.destination.route == AppRoutes.MAP
    if (from < 0 || to < 0 || involvesMap) return 0
    return if (to > from) 1 else -1
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnter(): EnterTransition {
    val direction = tabDirection()
    val fade = fadeIn(tween(DURATION_MS - FADE_OUT_MS, delayMillis = FADE_OUT_MS, easing = Emphasized))
    if (direction == 0) return fade + scaleIn(tween(DURATION_MS, easing = Emphasized), initialScale = 0.98f)
    return fade + slideIntoContainer(
        if (direction > 0) AnimatedContentTransitionScope.SlideDirection.Start else AnimatedContentTransitionScope.SlideDirection.End,
        tween(DURATION_MS, easing = Emphasized),
        initialOffset = { it / 12 },
    )
}

private fun tabExit(): ExitTransition = fadeOut(tween(FADE_OUT_MS))

val enterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    if (isBetweenTopLevel()) {
        tabEnter()
    } else {
        slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(DURATION_MS, easing = Emphasized)) +
            fadeIn(tween(DURATION_MS))
    }
}

val exitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    if (isBetweenTopLevel()) {
        tabExit()
    } else {
        // La pantalla de atrás se desplaza un poco, como en Material.
        slideOutOfContainer(
            AnimatedContentTransitionScope.SlideDirection.Start,
            tween(DURATION_MS, easing = Emphasized),
            targetOffset = { it / 4 },
        ) + fadeOut(tween(DURATION_MS))
    }
}

val popEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    if (isBetweenTopLevel()) {
        tabEnter()
    } else {
        slideIntoContainer(
            AnimatedContentTransitionScope.SlideDirection.End,
            tween(DURATION_MS, easing = Emphasized),
            initialOffset = { it / 4 },
        ) + fadeIn(tween(DURATION_MS))
    }
}

val popExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    if (isBetweenTopLevel()) {
        tabExit()
    } else {
        slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(DURATION_MS, easing = Emphasized)) +
            fadeOut(tween(DURATION_MS))
    }
}
