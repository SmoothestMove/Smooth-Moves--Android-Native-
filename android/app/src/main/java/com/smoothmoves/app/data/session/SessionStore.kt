package com.smoothmoves.app.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smooth_moves_session",
)

interface SessionStore {
    fun observeActiveMoveId(uid: String): Flow<String?>

    suspend fun setActiveMoveId(uid: String, moveId: String?)

    fun observeHasServerSnapshot(uid: String, moveId: String): Flow<Boolean>

    suspend fun markServerSnapshotReceived(uid: String, moveId: String)

    suspend fun clearMoveState(uid: String, moveId: String)

    suspend fun clearForUser(uid: String)

    suspend fun clearAll()
}

class PreferencesSessionStore(
    private val appContext: Context,
) : SessionStore {

    override fun observeActiveMoveId(uid: String): Flow<String?> {
        val key = activeMoveKey(uid)
        return appContext.sessionDataStore.data
            .map { prefs -> prefs[key]?.takeIf { it.isNotBlank() } }
            .distinctUntilChanged()
    }

    override suspend fun setActiveMoveId(uid: String, moveId: String?) {
        val key = activeMoveKey(uid)
        appContext.sessionDataStore.edit { prefs ->
            if (moveId.isNullOrBlank()) {
                prefs.remove(key)
            } else {
                prefs[key] = moveId
            }
        }
    }

    override fun observeHasServerSnapshot(uid: String, moveId: String): Flow<Boolean> {
        val key = serverSnapshotKey(uid, moveId)
        return appContext.sessionDataStore.data
            .map { prefs -> prefs[key] == true }
            .distinctUntilChanged()
    }

    override suspend fun markServerSnapshotReceived(uid: String, moveId: String) {
        val key = serverSnapshotKey(uid, moveId)
        appContext.sessionDataStore.edit { prefs ->
            prefs[key] = true
        }
    }

    override suspend fun clearMoveState(uid: String, moveId: String) {
        val activeKey = activeMoveKey(uid)
        val snapKey = serverSnapshotKey(uid, moveId)
        appContext.sessionDataStore.edit { prefs ->
            if (prefs[activeKey] == moveId) {
                prefs.remove(activeKey)
            }
            prefs.remove(snapKey)
        }
    }

    override suspend fun clearForUser(uid: String) {
        val userPrefix = "u_${uid}_"
        appContext.sessionDataStore.edit { prefs ->
            val keysToRemove = prefs.asMap().keys.filter { it.name.startsWith(userPrefix) }
            keysToRemove.forEach { prefs.remove(it) }
        }
    }

    override suspend fun clearAll() {
        appContext.sessionDataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun activeMoveKey(uid: String): Preferences.Key<String> =
        stringPreferencesKey("u_${uid}_active_move")

    private fun serverSnapshotKey(uid: String, moveId: String): Preferences.Key<Boolean> =
        booleanPreferencesKey("u_${uid}_snap_$moveId")
}
