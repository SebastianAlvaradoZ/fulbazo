package com.vapsa.fulbazo.di

import com.vapsa.fulbazo.data.local.DataStoreChatReadRepository
import com.vapsa.fulbazo.data.local.DataStoreRatingDraftRepository
import com.vapsa.fulbazo.domain.repository.ChatReadRepository
import com.vapsa.fulbazo.domain.repository.RatingDraftRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Lo que se guarda en el teléfono: hasta dónde se leyó cada chat y los borradores de evaluación. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ChatModule {

    @Binds
    @Singleton
    abstract fun bindChatReadRepository(repository: DataStoreChatReadRepository): ChatReadRepository

    /** Evaluaciones a medio hacer (se guardan en el teléfono). */
    @Binds
    @Singleton
    abstract fun bindRatingDraftRepository(repository: DataStoreRatingDraftRepository): RatingDraftRepository
}
