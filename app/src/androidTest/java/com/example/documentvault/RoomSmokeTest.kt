package com.example.documentvault

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.documentvault.data.db.AppDatabase
import com.example.documentvault.data.db.UserProfileEntity
import com.example.documentvault.data.db.DocumentEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomSmokeTest {
    private lateinit var db: AppDatabase

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun tearDown() { db.close() }

    @Test fun profileRoundTripWorks() = runBlocking {
        db.profiles().upsert(UserProfileEntity("p1", "Synthetic", "{}", 1L, 1L))
        assertNotNull(db.profiles().first())
    }

    @Test fun documentRecordCanBeInsertedAndRead() = runBlocking {
        val record = DocumentEntity("doc-1", "profile-1", "RC", "Vehicle", "encrypted-payload", null, 2L, 3L)
        db.documents().upsert(record)
        assertNotNull(db.documents().get("doc-1"))
    }
}
