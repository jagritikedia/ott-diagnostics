package com.ott.diagnostics.testing

import com.ott.diagnostics.api.model.NetworkInfo
import com.ott.diagnostics.network.NetworkRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class RecordingNetworkRepository(
    private val snapshot: NetworkInfo,
) : NetworkRepository {
    var getCalls: Int = 0
        private set

    private val flow = MutableStateFlow(snapshot)

    override suspend fun getNetworkInfo(): NetworkInfo {
        getCalls++
        return snapshot
    }

    override fun observeNetworkState(): StateFlow<NetworkInfo> = flow
}