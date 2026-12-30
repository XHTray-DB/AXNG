package com.v2ray.ang.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.core.LauncherManager
import com.v2ray.ang.firevpn.FireVpnVpnService
import com.v2ray.ang.firevpn.fireVpnConnectionAllowed
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.helper.MessageHelper
import com.v2ray.ang.ui.mobile.main.component.MainConnectionEngine
import com.v2ray.ang.ui.mobile.main.component.mainConnectionEngineFromPreference
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import java.lang.ref.SoftReference

class QSTileService : TileService() {
    private var xrayRunning = false
    private var fireVpnState = FireVpnVpnService.STATE_STOPPED

    override fun attachBaseContext(newBase: Context?) {
        super.attachBaseContext(newBase?.let(AppLocaleManager::localizedContext))
    }

    /**
     * Sets the state of the tile.
     * @param state The state to set.
     */
    fun setState(state: Int) {
        xrayRunning = state == Tile.STATE_ACTIVE
        updateTileState()
        requestTileRefresh()
    }

    private fun requestTileRefresh() {
        TileService.requestListeningState(
            applicationContext,
            ComponentName(applicationContext, QSTileService::class.java),
        )
    }

    private fun updateTileState() {
        val isActive = fireVpnQuickTileIsActive(fireVpnState, xrayRunning)
        qsTile?.icon = Icon.createWithResource(applicationContext, R.drawable.ic_stat_name)
        qsTile?.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        qsTile?.label = getString(R.string.app_name)
        qsTile?.updateTile()
    }

    /**
     * Refer to the official documentation for [registerReceiver](https://developer.android.com/reference/androidx/core/content/ContextCompat#registerReceiver(android.content.Context,android.content.BroadcastReceiver,android.content.IntentFilter,int):
     * `registerReceiver(Context, BroadcastReceiver, IntentFilter, int)`.
     */
    override fun onStartListening() {
        super.onStartListening()

        xrayRunning = CoreServiceManager.isRunning()
        fireVpnState = FireVpnVpnService.readPersistedState(applicationContext)
        updateTileState()
        mMsgReceive = ReceiveMessageHandler(this)
        val mFilter = IntentFilter(AppConfig.BROADCAST_ACTION_ACTIVITY)
        mFilter.addAction(FireVpnVpnService.ACTION_STATE)
        ContextCompat.registerReceiver(applicationContext, mMsgReceive, mFilter, Utils.receiverFlags())
        MessageHelper.sendMsg2Service(this, AppConfig.MSG_REGISTER_CLIENT, "")
    }

    /**
     * Called when the tile stops listening.
     */
    override fun onStopListening() {
        super.onStopListening()

        try {
            applicationContext.unregisterReceiver(mMsgReceive)
            mMsgReceive = null
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to unregister receiver", e)
        }

    }

    /**
     * Called when the tile is clicked.
     */
    override fun onClick() {
        super.onClick()
        val fireVpnSelected = mainConnectionEngineFromPreference(
            MmkvManager.decodeSettingsString(AppConfig.PREF_CONNECTION_ENGINE),
        ) == MainConnectionEngine.FIREVPN
        when (fireVpnQuickTileAction(fireVpnState, xrayRunning, fireVpnSelected)) {
            FireVpnQuickTileAction.STOP_FIREVPN -> sendFireVpnAction(FireVpnVpnService.ACTION_STOP)
            FireVpnQuickTileAction.CONNECT_FIREVPN -> sendFireVpnAction(FireVpnVpnService.ACTION_CONNECT)
            FireVpnQuickTileAction.STOP_XRAY -> LauncherManager.stopService(this)
            FireVpnQuickTileAction.START_XRAY -> LauncherManager.startServiceFromToggle(this)
            FireVpnQuickTileAction.NONE -> Unit
        }
    }

    private fun sendFireVpnAction(action: String) {
        if (action == FireVpnVpnService.ACTION_CONNECT &&
            !fireVpnConnectionAllowed(SettingsManager.isVpnMode())
        ) {
            Toast.makeText(this, R.string.firevpn_requires_vpn_mode, Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                this,
                Intent(this, FireVpnVpnService::class.java).setAction(action),
            )
        }.onFailure { LogUtil.e(AppConfig.TAG, "Quick Settings could not send FireVPN action", it) }
    }

    private var mMsgReceive: BroadcastReceiver? = null

    private class ReceiveMessageHandler(context: QSTileService) : BroadcastReceiver() {
        var mReference: SoftReference<QSTileService> = SoftReference(context)
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val context = mReference.get()
            if (intent?.action == FireVpnVpnService.ACTION_STATE) {
                context?.fireVpnState = intent.getStringExtra(FireVpnVpnService.EXTRA_STATE)
                    ?: FireVpnVpnService.STATE_STOPPED
                context?.updateTileState()
                context?.requestTileRefresh()
                return
            }
            when (intent?.getIntExtra("key", 0)) {
                AppConfig.MSG_STATE_RUNNING -> {
                    context?.setState(Tile.STATE_ACTIVE)
                }

                AppConfig.MSG_STATE_NOT_RUNNING -> {
                    context?.setState(Tile.STATE_INACTIVE)
                }

                AppConfig.MSG_STATE_START_SUCCESS -> {
                    context?.setState(Tile.STATE_ACTIVE)
                }

                AppConfig.MSG_STATE_START_FAILURE -> {
                    context?.setState(Tile.STATE_INACTIVE)
                }

                AppConfig.MSG_STATE_STOP_SUCCESS -> {
                    context?.setState(Tile.STATE_INACTIVE)
                }
            }
        }
    }
}
