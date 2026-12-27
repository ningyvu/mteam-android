package com.ningyvu.mteam

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.ningyvu.mteam.data.local.SecureConfigStorage
import com.ningyvu.mteam.data.model.TorrentItem
import com.ningyvu.mteam.data.remote.AppUpdateService
import com.ningyvu.mteam.data.remote.MTeamNetworkClient
import com.ningyvu.mteam.data.repository.MTeamCardRepository
import com.ningyvu.mteam.data.repository.MTeamRepository
import com.ningyvu.mteam.data.repository.MTeamSocialRepository
import java.util.concurrent.ConcurrentHashMap

class AppContainer(application: Application) {
    val configStorage: SecureConfigStorage = SecureConfigStorage(application)
    val networkClient: MTeamNetworkClient = MTeamNetworkClient(configStorage)
    val repository: MTeamRepository = MTeamRepository(
        apiService = networkClient.apiService,
        networkClient = networkClient,
    )
    val cardRepository: MTeamCardRepository = MTeamCardRepository(
        apiService = networkClient.apiService,
    )
    val socialRepository: MTeamSocialRepository = MTeamSocialRepository(
        apiService = networkClient.apiService,
    )
    val updateService: AppUpdateService = AppUpdateService()
    val imageLoader: ImageLoader = networkClient.createImageLoader(application)
    val torrentPreviewCache: ConcurrentHashMap<String, TorrentItem> = ConcurrentHashMap()
}

class MTeamApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
