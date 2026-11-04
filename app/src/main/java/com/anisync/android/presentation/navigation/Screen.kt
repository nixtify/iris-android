package com.anisync.android.presentation.navigation

import kotlinx.serialization.Serializable

/** Home: the voice assistant. */
@Serializable
object Home

/** Settings hub (list/detail on wide screens). */
@Serializable
object Settings

/** Assistant: providers, voice, speech recognition and skills. */
@Serializable
object SettingsAssistant

@Serializable
object SettingsGeneral

@Serializable
object SettingsLookAndFeel

@Serializable
object SettingsLanguage

@Serializable
object SettingsStorage

@Serializable
object SettingsAbout

@Serializable
object SettingsOpenSourceLicenses

@Serializable
object SettingsAcknowledgments

@Serializable
object SettingsLinks
