package com.example.util

/**
 * Lightweight Pure Kotlin state machine for Finsay's 3-step Android Back navigation policy:
 *
 * 1. 1st Back press (when not on Home): returns to the exact previous visited destination
 *    (tab, in-app sub-page, or Analytics section) and records [HistoryTracker.consecutiveBackPresses] = 1.
 *    If that previous destination is already Home, lands on Home and clears the history.
 * 2. 2nd Back press (when still not on Home, i.e. consecutiveBackPresses >= 1 or empty history):
 *    jumps straight to Home, clears history, and resets consecutiveBackPresses = 0.
 * 3. 3rd Back press (already on Home): signals [BackResult.shouldExit] = true so MainScreen
 *    keeps BackHandler disabled on Home and lets native system / Predictive Back exit cleanly.
 *
 * Any explicit user navigation resets consecutiveBackPresses = 0.
 */
object BackNavigationPolicy {

    const val MAX_HISTORY_SIZE: Int = 20

    data class Destination(
        val tabIndex: Int,
        val subPageKey: String? = null,
        val analyticsSectionKey: String? = null
    ) {
        val isHome: Boolean
            get() = subPageKey == null && tabIndex == 0

        companion object {
            val HOME = Destination(tabIndex = 0, subPageKey = null, analyticsSectionKey = null)
        }
    }

    data class BackResult(
        val destination: Destination,
        val shouldExit: Boolean
    )

    class HistoryTracker(
        initialDestination: Destination = Destination.HOME,
        private val maxHistorySize: Int = MAX_HISTORY_SIZE
    ) {
        private val backStack = ArrayDeque<Destination>()

        var current: Destination = initialDestination
            private set

        var consecutiveBackPresses: Int = 0
            private set

        val isOnHome: Boolean
            get() = current.isHome

        val historySize: Int
            get() = backStack.size

        /**
         * Records an explicit navigation (tab switch, sub-page open, Analytics section switch, or deep-link).
         * Always resets [consecutiveBackPresses] to 0 and avoids consecutive duplicate stack entries.
         */
        fun navigateTo(target: Destination) {
            if (target == current) {
                consecutiveBackPresses = 0
                return
            }
            if (backStack.lastOrNull() != current) {
                backStack.addLast(current)
                while (backStack.size > maxHistorySize) {
                    backStack.removeFirst()
                }
            }
            current = target
            consecutiveBackPresses = 0
        }

        /**
         * Evaluates a Back button press when no modal, dialog, drawer, voice overlay, or search is open.
         */
        fun onBackPressed(): BackResult {
            // Step 3: Already on Home -> exit app cleanly
            if (current.isHome) {
                backStack.clear()
                consecutiveBackPresses = 0
                return BackResult(destination = Destination.HOME, shouldExit = true)
            }

            // Step 2: Second consecutive Back off-Home (or empty stack) -> jump directly to Home
            if (consecutiveBackPresses >= 1 || backStack.isEmpty()) {
                backStack.clear()
                current = Destination.HOME
                consecutiveBackPresses = 0
                return BackResult(destination = Destination.HOME, shouldExit = false)
            }

            // Step 1: First Back off-Home -> return to exact previous visited destination
            val previous = backStack.removeLast()
            if (previous.isHome) {
                backStack.clear()
                current = Destination.HOME
                consecutiveBackPresses = 0
            } else {
                current = previous
                consecutiveBackPresses = 1
            }
            return BackResult(destination = current, shouldExit = false)
        }

        /**
         * Resets history cleanly to Home (e.g., tapping the app brand logo).
         */
        fun resetToHome() {
            backStack.clear()
            current = Destination.HOME
            consecutiveBackPresses = 0
        }
    }
}
