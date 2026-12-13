package com.example.ui

/** Typing into chat temporarily hides the stage without changing the user's collapse setting. */
internal fun showDockedStage(active: Boolean, hasDraft: Boolean) = active && !hasDraft
