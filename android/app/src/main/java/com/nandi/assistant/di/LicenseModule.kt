package com.nandi.assistant.di

import com.nandi.assistant.license.FirebaseLicenseRemote
import com.nandi.assistant.license.LicenseCache
import com.nandi.assistant.license.LicenseGate
import com.nandi.assistant.license.LicenseManager
import com.nandi.assistant.license.LicenseRemote
import com.nandi.assistant.license.SharedPrefsLicenseCache
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class LicenseModule {
    @Binds abstract fun remote(impl: FirebaseLicenseRemote): LicenseRemote

    @Binds abstract fun cache(impl: SharedPrefsLicenseCache): LicenseCache

    @Binds abstract fun gate(impl: LicenseManager): LicenseGate
}
