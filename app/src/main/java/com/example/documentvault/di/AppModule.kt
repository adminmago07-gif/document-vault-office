package com.example.documentvault.di

import android.content.Context
import androidx.room.Room
import com.example.documentvault.data.db.AppDatabase
import com.example.documentvault.data.ocr.DocumentScanner
import com.example.documentvault.data.ocr.MlKitOcrEngine
import com.example.documentvault.data.security.CryptoManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "document_vault.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()

    @Provides
    @Singleton
    fun cryptoManager(): CryptoManager = CryptoManager()

    @Provides
    @Singleton
    fun documentScanner(engine: MlKitOcrEngine): DocumentScanner = engine
}
