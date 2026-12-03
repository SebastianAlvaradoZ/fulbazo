package com.vapsa.fulbazo.di

import com.vapsa.fulbazo.data.local.DataStoreChatReadRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Lo que el chat guarda en el teléfono (hasta dónde se leyó cada partido). */
@Module
@InstallIn(SingletonComponent::class)
abstract class ChatModule {

    @Binds
    @Singleton
    abstract fun bindChatReadRepository(repository: DataStoreChatReadRepository): ChatReadRepository
}
