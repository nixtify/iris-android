package com.anisync.android.presentation.navigation

import kotlinx.serialization.Serializable

/** Proton sign-in page of the Lumo provider: the hidden Lumo web view is brought to the front. */
@Serializable
object LumoSignIn

/** First-run setup. */
@Serializable
object Onboarding

/** Home: the voice assistant. */
@Serializable
object Home

/** Settings hub (list/detail on wide screens). */
@Serializable
object Settings

/** Speech recognition: language, models, listening behaviour. */
@Serializable
object SettingsSpeechRecognition

/** Voice output menu. */
@Serializable
object SettingsVoiceOutput

@Serializable
object SettingsVoiceStyle

@Serializable
object SettingsVoiceProfiles

@Serializable
object SettingsVoiceSounds

@Serializable
object SettingsVoiceEngines

/** AI assistant: optional online AI provider. */
@Serializable
object SettingsAiProvider

/** Services: calendar, weather, clock and the permissions they need. */
@Serializable
object SettingsServices

/** Memory: remembered facts and the optional conversation log. */
@Serializable
object SettingsMemory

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
