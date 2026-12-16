package com.fegc.gullycricket.di

import android.content.Context
import androidx.room.Room
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.MIGRATION_1_2
import com.fegc.gullycricket.data.local.MIGRATION_2_3
import com.fegc.gullycricket.data.local.MIGRATION_3_4
import com.fegc.gullycricket.data.local.MIGRATION_4_5
import com.fegc.gullycricket.data.local.MIGRATION_5_6
import com.fegc.gullycricket.data.repository.FirebaseAccountRepository
import com.fegc.gullycricket.data.repository.FirebaseMatchCloudSyncRepository
import com.fegc.gullycricket.data.repository.FirebaseOrganizationRepository
import com.fegc.gullycricket.data.repository.FirebaseUserProfileRepository
import com.fegc.gullycricket.data.repository.RoomMatchRepository
import com.fegc.gullycricket.data.repository.RoomTeamRepository
import com.fegc.gullycricket.data.repository.RoomTournamentRepository
import com.fegc.gullycricket.data.sync.MatchSyncScheduler
import com.fegc.gullycricket.data.sync.WorkManagerMatchSyncScheduler
import com.fegc.gullycricket.domain.repository.AccountRepository
import com.fegc.gullycricket.domain.repository.MatchCloudSyncRepository
import com.fegc.gullycricket.domain.repository.MatchRepository
import com.fegc.gullycricket.domain.repository.OrganizationRepository
import com.fegc.gullycricket.domain.repository.PublicContentRepository
import com.fegc.gullycricket.domain.repository.TeamRepository
import com.fegc.gullycricket.domain.repository.UserProfileRepository
import com.fegc.gullycricket.domain.repository.TournamentRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindAccountRepository(
        repository: FirebaseAccountRepository
    ): AccountRepository

    @Binds
    @Singleton
    abstract fun bindOrganizationRepository(
        repository: FirebaseOrganizationRepository
    ): OrganizationRepository

    @Binds
    @Singleton
    abstract fun bindUserProfileRepository(
        repository: FirebaseUserProfileRepository
    ): UserProfileRepository

    @Binds
    @Singleton
    abstract fun bindMatchCloudSyncRepository(
        repository: FirebaseMatchCloudSyncRepository
    ): MatchCloudSyncRepository

    @Binds
    @Singleton
    abstract fun bindPublicContentRepository(
        repository: FirebaseMatchCloudSyncRepository
    ): PublicContentRepository

    @Binds
    @Singleton
    abstract fun bindMatchSyncScheduler(
        scheduler: WorkManagerMatchSyncScheduler
    ): MatchSyncScheduler

    @Binds
    @Singleton
    abstract fun bindMatchRepository(repository: RoomMatchRepository): MatchRepository

    @Binds
    @Singleton
    abstract fun bindTeamRepository(repository: RoomTeamRepository): TeamRepository

    @Binds
    @Singleton
    abstract fun bindTournamentRepository(
        repository: RoomTournamentRepository
    ): TournamentRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides
    @Singleton
    fun provideCricketDatabase(
        @ApplicationContext context: Context
    ): CricketDatabase = Room.databaseBuilder(
        context,
        CricketDatabase::class.java,
        "gully-cricket.db"
    ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build()
}
