package com.example.documentvault.data.db

import kotlinx.coroutines.flow.first

suspend fun DocumentDao.snapshot(): List<DocumentEntity> = observeAll().first()
suspend fun ProfileDao.snapshot(): List<UserProfileEntity> = observeAll().first()
suspend fun FormTemplateDao.snapshot(): List<FormTemplateEntity> = observeAll().first()
