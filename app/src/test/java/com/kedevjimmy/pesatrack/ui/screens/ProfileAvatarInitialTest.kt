package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileAvatarInitialTest {
    @Test fun defaultsToJWithoutProfileDetails() {
        assertEquals("J", profileAvatarLabel("", "🌿"))
    }

    @Test fun usesTheSavedNameForTheDefaultAvatar() {
        assertEquals("AO", profileAvatarLabel(" Amani Baraka Otieno ", "🌿"))
        assertEquals("A", profileAvatarLabel("amina", "🌿"))
    }

    @Test fun preservesExplicitlyChosenAvatars() {
        assertEquals("🦁", profileAvatarLabel("James Waweru", "🦁"))
        assertEquals("K", profileAvatarLabel("", "K"))
    }

    @Test fun theFirstNameStandsAloneAndTheRestFollows() {
        assertEquals("Amani" to "Baraka Otieno", profileNameLines("  Amani  Baraka Otieno "))
        assertEquals("Amani" to "", profileNameLines("Amani"))
    }
}
