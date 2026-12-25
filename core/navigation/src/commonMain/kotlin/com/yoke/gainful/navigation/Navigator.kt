package com.yoke.gainful.navigation

import androidx.navigation3.runtime.NavKey

class Navigator(val state: NavigationState) {
    fun navigate(key: NavKey) {
        when (key) {
            state.currentTopLevelKey -> clearSubStack()
            in state.topLevelKeys -> goToTopLevel(key)
            else -> goToKey(key)
        }
    }

    /** Replaces the current sub-stack after the top-level root with [key]. */
    fun resetSubStackTo(key: NavKey) {
        when (key) {
            state.currentTopLevelKey -> {
                clearSubStack()
            }

            in state.topLevelKeys -> {
                goToTopLevel(key)
            }

            else -> {
                state.currentSubStack.run {
                    if (size > 1) subList(1, size).clear()
                    add(key)
                }
            }
        }
    }

    fun goBack() {
        when (state.currentKey) {
            state.startKey -> { /* System handles exit */ }

            state.currentTopLevelKey -> {
                state.topLevelStack.removeLastOrNull()
            }

            else -> {
                state.currentSubStack.removeLastOrNull()
            }
        }
    }

    private fun goToKey(key: NavKey) {
        state.currentSubStack.apply {
            remove(key)
            add(key)
        }
    }

    private fun goToTopLevel(key: NavKey) {
        state.topLevelStack.apply {
            if (key == state.startKey) {
                clear()
            } else {
                remove(key)
            }
            add(key)
        }
    }

    private fun clearSubStack() {
        state.currentSubStack.run {
            if (size > 1) subList(1, size).clear()
        }
    }
}
