package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.LibraryRepository
import com.example.data.PinUpdate
import com.example.data.ProfileRepository
import com.example.data.local.BookEntity
import com.example.data.local.ButtonAction
import com.example.data.local.InkwellDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReaderFontChoice
import com.example.data.local.TapZonePreset
import com.example.ui.theme.EInkThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiUserProfileIsolationTest {

    private lateinit var context: Context
    private lateinit var database: InkwellDatabase
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStoreFile: File
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var libraryRepo: LibraryRepository
    private lateinit var profileRepo: ProfileRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, InkwellDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.cacheDir, "test_multiuser_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { dataStoreFile }
        )
        prefsRepo = PreferencesRepository(dataStore)
        libraryRepo = LibraryRepository(context, database.libraryDao())
        profileRepo = ProfileRepository(
            profileDao = database.profileDao(),
            libraryRepository = libraryRepo,
            preferencesRepository = prefsRepo
        )
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        dataStoreFile.delete()
    }

    @Test
    fun `shares only EAPI credentials while isolating all preferences and libraries per profile`() = runTest {
        val reader1 = profileRepo.ensureDefaultProfileExists()
        val reader2 = profileRepo.createProfile(
            name = "Maya",
            avatarIconIndex = 2,
            avatarColorIndex = 1,
            pin = "4242"
        ).getOrThrow()

        // Verify PIN lock on Reader 2
        assertTrue(reader2.isPinLocked)
        assertTrue(profileRepo.verifyPin(reader2, "4242"))
        assertFalse(profileRepo.verifyPin(reader2, "0000"))

        // Configure Reader 1: EAPI credentials + private display/button/discover settings + private book
        profileRepo.selectProfile(reader1.id)
        prefsRepo.updateZLibrary {
            it.copy(
                domainUrl = "https://z-lib.gd",
                remixUserId = "998877",
                remixUserKey = "secret_session_key",
                accountName = "Household Account",
                accountEmail = "family@example.com",
                downloadsToday = 3,
                downloadsLimit = 10,
                openLibraryEnrichmentEnabled = false
            )
        }
        prefsRepo.recordRecentSearch("Marcus Aurelius")
        prefsRepo.updateDisplay {
            it.copy(
                themeMode = EInkThemeMode.NIGHT_INK,
                fontChoice = ReaderFontChoice.EB_GARAMOND,
                fontSizeSp = 24f
            )
        }
        prefsRepo.updateButtons {
            it.copy(
                invertVolumeButtons = true,
                smartButtonShortAction = ButtonAction.TOGGLE_BOOKMARK,
                tapZonePreset = TapZonePreset.LEFT_HANDED
            )
        }
        prefsRepo.setLibraryGridView(true)

        val r1BookId = database.libraryDao().insertBook(
            BookEntity(
                profileId = reader1.id,
                title = "Meditations",
                author = "Marcus Aurelius",
                format = "epub",
                filePath = "/tmp/r1_meditations.epub",
                md5 = "shared_md5_123",
                progressPercent = 0.65f
            )
        )
        libraryRepo.addBookmark(r1BookId, 2, 10, "Ch 3", "Reader 1 bookmark")

        // Switch to Reader 2 (Maya)
        profileRepo.selectProfile(reader2.id)
        val r2Prefs = prefsRepo.preferencesFlow.first()

        // 1. EAPI credentials ARE shared
        assertEquals("https://z-lib.gd", r2Prefs.zlibrary.domainUrl)
        assertEquals("998877", r2Prefs.zlibrary.remixUserId)
        assertEquals("secret_session_key", r2Prefs.zlibrary.remixUserKey)
        assertEquals("Household Account", r2Prefs.zlibrary.accountName)
        assertEquals(3, r2Prefs.zlibrary.downloadsToday)
        assertTrue(r2Prefs.zlibrary.isSignedIn)

        // 2. Everything else is isolated per-user (Reader 2 has fresh defaults!)
        assertEquals(EInkThemeMode.PURE_EINK, r2Prefs.display.themeMode)
        assertEquals(ReaderFontChoice.LITERATA, r2Prefs.display.fontChoice)
        assertEquals(19f, r2Prefs.display.fontSizeSp, 0.01f)
        assertFalse(r2Prefs.buttons.invertVolumeButtons)
        assertEquals(ButtonAction.EINK_REFRESH, r2Prefs.buttons.smartButtonShortAction)
        assertEquals(TapZonePreset.KINDLE, r2Prefs.buttons.tapZonePreset)
        assertFalse(r2Prefs.libraryGridView)
        assertTrue(r2Prefs.zlibrary.openLibraryEnrichmentEnabled)
        assertTrue(r2Prefs.zlibrary.recentSearches.isEmpty())

        // 3. Reader 2 has an independent empty library
        assertTrue(libraryRepo.observeBooksForProfile(reader2.id).first().isEmpty())
        assertTrue(libraryRepo.observeDownloadedMd5s(reader2.id).first().isEmpty())

        // Give Reader 2 her own preferences and book
        prefsRepo.updateDisplay { it.copy(themeMode = EInkThemeMode.WARM_PAPER, fontSizeSp = 16f) }
        prefsRepo.recordRecentSearch("Dune")
        database.libraryDao().insertBook(
            BookEntity(
                profileId = reader2.id,
                title = "Dune",
                author = "Frank Herbert",
                format = "epub",
                filePath = "/tmp/r2_dune.epub",
                md5 = "dune_md5_456"
            )
        )
        assertEquals(1, libraryRepo.observeBooksForProfile(reader2.id).first().size)

        // Update PIN removal on Reader 2
        val updatedR2 = profileRepo.updateProfile(
            profile = reader2,
            newName = "Maya K.",
            newAvatarIconIndex = 3,
            newAvatarColorIndex = 2,
            pinUpdate = PinUpdate.Remove
        ).getOrThrow()
        assertFalse(updatedR2.isPinLocked)

        // Deleting Reader 2 removes only Reader 2's books & prefs, preserving Reader 1 and shared EAPI credentials
        profileRepo.deleteProfile(reader2.id).getOrThrow()

        val r1PrefsAfter = prefsRepo.preferencesFlow.first()
        assertEquals(reader1.id, r1PrefsAfter.activeProfileId)
        assertEquals("998877", r1PrefsAfter.zlibrary.remixUserId)
        assertEquals(EInkThemeMode.NIGHT_INK, r1PrefsAfter.display.themeMode)
        assertEquals(listOf("Marcus Aurelius"), r1PrefsAfter.zlibrary.recentSearches)
        assertEquals(1, libraryRepo.observeBooksForProfile(reader1.id).first().size)
        assertTrue(libraryRepo.observeBooksForProfile(reader2.id).first().isEmpty())
    }
}
