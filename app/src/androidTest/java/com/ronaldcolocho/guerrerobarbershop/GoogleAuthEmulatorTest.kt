package com.ronaldcolocho.guerrerobarbershop

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.ronaldcolocho.guerrerobarbershop.data.remote.FirebaseAuthDataSourceImpl
import com.ronaldcolocho.guerrerobarbershop.presentation.profile.googleProfilePhotoUrl
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class GoogleAuthEmulatorTest {
    @Test
    fun googleCreatesANewProfileAndLinksAnExistingProfileWithoutReplacingIt() = runBlocking {
        val host = InstrumentationRegistry.getArguments().getString("authEmulatorHost")
        assumeTrue("Requires the local Firebase emulators", host == "10.0.2.2" || host == "127.0.0.1")
        val suffix = UUID.randomUUID().toString()
        val options = FirebaseOptions.Builder()
            .setProjectId("demo-guerrero-web")
            .setApplicationId("1:123:android:guerrero")
            .setApiKey("demo-guerrero-web")
            .build()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = FirebaseApp.initializeApp(context, options, "google-auth-qa-$suffix")
        val auth = FirebaseAuth.getInstance(app).apply { useEmulator(requireNotNull(host), 9259) }
        val firestore = FirebaseFirestore.getInstance(app).apply { useEmulator(requireNotNull(host), 8280) }
        val source = FirebaseAuthDataSourceImpl(auth, firestore)
        try {
            val newEmail = "android-new-$suffix@example.test"
            val newPhoto = "https://lh3.googleusercontent.com/qa-new-$suffix"
            val newToken = googleToken("new-$suffix", newEmail, "Cliente nuevo Google", newPhoto)
            val created = source.signInWithGoogle(newToken)
            assertEquals("client", created.role)
            assertEquals(newPhoto, auth.currentUser?.googleProfilePhotoUrl())
            val createdProfile = firestore.collection("users").document(created.uid).get(Source.SERVER).await()
            assertEquals(newEmail, createdProfile.getString("email"))
            assertEquals("Cliente nuevo Google", createdProfile.getString("name"))
            source.signOut()
            assertEquals(created.uid, source.signInWithGoogle(newToken).uid)
            source.signOut()

            val existingEmail = "android-existing-$suffix@example.test"
            val password = "Firebase-Emulator-Only-26!"
            val existing = source.signUp("Nombre que ya existía", existingEmail, password)
            assertNotEquals(created.uid, existing.uid)
            assertNull(auth.currentUser?.googleProfilePhotoUrl())
            val profile = firestore.collection("users").document(existing.uid)
            profile.update("favoritePhotoIds", listOf("qa-photo")).await()
            val profileBefore = profile.get(Source.SERVER).await().data
            val existingPhoto = "https://lh3.googleusercontent.com/qa-existing-$suffix"
            val existingToken = googleToken("existing-$suffix", existingEmail, "Otro nombre de Google", existingPhoto)
            source.linkGoogle(existing.uid, existingToken)
            assertEquals(existing.uid, auth.currentUser?.uid)
            assertTrue(auth.currentUser!!.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID })
            assertEquals(existingPhoto, auth.currentUser?.googleProfilePhotoUrl())
            source.signOut()
            assertEquals(existing.uid, source.signInWithGoogle(existingToken).uid)
            assertEquals(profileBefore, profile.get(Source.SERVER).await().data)
            source.signOut()
            assertEquals(existing.uid, source.signIn(existingEmail, password).uid)
            assertEquals(existingPhoto, auth.currentUser?.googleProfilePhotoUrl())
        } finally {
            firestore.terminate().await()
            auth.signOut()
            app.delete()
        }
    }

    private fun googleToken(subject: String, email: String, name: String, photoUrl: String) = JSONObject()
        .put("sub", subject)
        .put("email", email)
        .put("email_verified", true)
        .put("name", name)
        .put("picture", photoUrl)
        .toString()
}
