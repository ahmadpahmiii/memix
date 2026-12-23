package app.memix.platform.services

import app.memix.core.domain.sound.NetworkStatus
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_cancel
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_queue_create

/**
 * Online means the phone has a network path the system calls satisfied: Wi-Fi or cellular that Memix may use (it is not satisfied when cellular data
 * is off for Memix, which is what the user means by offline). One `NWPathMonitor` per collector, cancelled when the collector goes; the monitor reports
 * the current path first, so the first value arrives at once. A download that fails anyway shows its own Failed look.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosNetworkStatus : NetworkStatus {
    override fun observeOnline(): Flow<Boolean> = callbackFlow {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(monitor) { path -> trySend(nw_path_get_status(path) == nw_path_status_satisfied) }
        nw_path_monitor_set_queue(monitor, dispatch_queue_create("app.memix.network-status", null))
        nw_path_monitor_start(monitor)
        awaitClose { nw_path_monitor_cancel(monitor) }
    }.distinctUntilChanged()
}
