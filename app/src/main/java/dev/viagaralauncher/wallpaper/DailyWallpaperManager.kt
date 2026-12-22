// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import dev.viagaralauncher.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

enum class DailyWallpaperTarget(val id: String) {
    BOTH("both"),
    HOME("home"),
    LOCK("lock");

    companion object {
        fun fromId(id: String): DailyWallpaperTarget = entries.firstOrNull { it.id == id } ?: BOTH
    }
}

object DailyWallpaperManager {

    private val _isChangingWallpaper = MutableStateFlow(false)
    val isChangingWallpaper: StateFlow<Boolean> = _isChangingWallpaper.asStateFlow()

    private val _currentWallpaperId = MutableStateFlow("")
    val currentWallpaperId: StateFlow<String> = _currentWallpaperId.asStateFlow()

    private val advanceMutex = Mutex()

    private val isInternalOperation = AtomicBoolean(false)
    @Volatile
    private var lastInternalOperationTimestamp: Long = 0L
    @Volatile
    var isLiveWallpaperPickerActive: Boolean = false

    fun markInternalChangeStart() {
        isInternalOperation.set(true)
        lastInternalOperationTimestamp = System.currentTimeMillis()
    }

    fun markInternalChangeEnd() {
        lastInternalOperationTimestamp = System.currentTimeMillis()
        isInternalOperation.set(false)
    }

    fun markLiveWallpaperPickerLaunched() {
        isLiveWallpaperPickerActive = true
        lastInternalOperationTimestamp = System.currentTimeMillis()
    }

    fun onLiveWallpaperReturned(context: Context) {
        isLiveWallpaperPickerActive = false
        lastInternalOperationTimestamp = System.currentTimeMillis()
        CoroutineScope(Dispatchers.IO).launch {
            recordCurrentWallpaperIds(context)
        }
    }

    fun isInternalChangeInProgress(): Boolean {
        if (isInternalOperation.get()) return true
        if (isLiveWallpaperPickerActive) return true
        return (System.currentTimeMillis() - lastInternalOperationTimestamp) < 5000L
    }

    fun getEffectiveSystemId(context: Context): Int {
        return runCatching {
            WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        }.getOrDefault(-1)
    }

    fun getEffectiveLockId(context: Context): Int {
        return runCatching {
            val wm = WallpaperManager.getInstance(context)
            val lockId = wm.getWallpaperId(WallpaperManager.FLAG_LOCK)
            if (lockId > 0) lockId else wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        }.getOrDefault(-1)
    }

    suspend fun recordCurrentWallpaperIds(context: Context) = withContext(Dispatchers.IO) {
        val prefs = Prefs(context)
        val sysId = getEffectiveSystemId(context)
        val lockId = getEffectiveLockId(context)
        if (sysId > 0) prefs.setDailyWallpaperLastSystemId(sysId)
        if (lockId > 0) prefs.setDailyWallpaperLastLockId(lockId)
    }

    suspend fun checkExternalWallpaperChanges(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (isInternalChangeInProgress()) {
            recordCurrentWallpaperIds(context)
            return@withContext false
        }

        val prefs = Prefs(context)
        val isEnabled = prefs.autoDailyWallpaperEnabled.first()
        if (!isEnabled) return@withContext false

        val stopOnExternal = prefs.dailyWallpaperStopOnExternalChange.first()
        if (!stopOnExternal) return@withContext false

        val lastSysId = prefs.dailyWallpaperLastSystemId.first()
        val lastLockId = prefs.dailyWallpaperLastLockId.first()

        val curSys = getEffectiveSystemId(context)
        val curLock = getEffectiveLockId(context)

        // If no baseline IDs are saved yet, record the current ones as reference
        if (lastSysId <= 0 && lastLockId <= 0) {
            if (curSys > 0) prefs.setDailyWallpaperLastSystemId(curSys)
            if (curLock > 0) prefs.setDailyWallpaperLastLockId(curLock)
            return@withContext false
        }

        val target = DailyWallpaperTarget.fromId(prefs.dailyWallpaperTarget.first())

        val sysChanged = (lastSysId > 0 && curSys > 0 && curSys != lastSysId)
        val lockChanged = (lastLockId > 0 && curLock > 0 && curLock != lastLockId)

        if (!sysChanged && !lockChanged) {
            return@withContext false
        }

        when (target) {
            DailyWallpaperTarget.BOTH -> {
                if (sysChanged && lockChanged) {
                    // Both screens changed externally -> disable daily rotation automatically
                    prefs.setAutoDailyWallpaperEnabled(false)
                    if (curSys > 0) prefs.setDailyWallpaperLastSystemId(curSys)
                    if (curLock > 0) prefs.setDailyWallpaperLastLockId(curLock)
                    return@withContext true
                } else if (sysChanged) {
                    // Only home screen changed -> keep daily rotation on lock screen only
                    prefs.setDailyWallpaperTarget(DailyWallpaperTarget.LOCK.id)
                    if (curSys > 0) prefs.setDailyWallpaperLastSystemId(curSys)
                    return@withContext true
                } else if (lockChanged) {
                    // Only lock screen changed -> keep daily rotation on home screen only
                    prefs.setDailyWallpaperTarget(DailyWallpaperTarget.HOME.id)
                    if (curLock > 0) prefs.setDailyWallpaperLastLockId(curLock)
                    return@withContext true
                }
            }
            DailyWallpaperTarget.HOME -> {
                if (sysChanged) {
                    // Home screen changed externally -> disable daily rotation automatically
                    prefs.setAutoDailyWallpaperEnabled(false)
                    if (curSys > 0) prefs.setDailyWallpaperLastSystemId(curSys)
                    return@withContext true
                }
            }
            DailyWallpaperTarget.LOCK -> {
                if (lockChanged) {
                    // Lock screen changed externally -> disable daily rotation automatically
                    prefs.setAutoDailyWallpaperEnabled(false)
                    if (curLock > 0) prefs.setDailyWallpaperLastLockId(curLock)
                    return@withContext true
                }
            }
        }
        false
    }

    fun isDifferentDay(lastMs: Long, nowMs: Long): Boolean {
        if (lastMs <= 0L) return true
        if (nowMs < lastMs) return false
        val calLast = Calendar.getInstance().apply { timeInMillis = lastMs }
        val calNow = Calendar.getInstance().apply { timeInMillis = nowMs }
        return calLast.get(Calendar.ERA) != calNow.get(Calendar.ERA) ||
               calLast.get(Calendar.YEAR) != calNow.get(Calendar.YEAR) ||
               calLast.get(Calendar.DAY_OF_YEAR) != calNow.get(Calendar.DAY_OF_YEAR)
    }

    suspend fun syncCurrentWallpaper(context: Context) = withContext(Dispatchers.IO) {
        val prefs = Prefs(context)
        val id = prefs.dailyWallpaperCurrentId.first().trim()
        if (id.isNotBlank()) {
            _currentWallpaperId.value = id
        }
    }

    fun checkAndAdvanceIfNewDay(context: Context, coroutineScope: CoroutineScope) {
        coroutineScope.launch(Dispatchers.IO) {
            checkExternalWallpaperChanges(context)

            val prefs = Prefs(context)
            val currentId = prefs.dailyWallpaperCurrentId.first().trim()
            if (currentId.isNotBlank()) {
                _currentWallpaperId.value = currentId
            }

            val isEnabled = prefs.autoDailyWallpaperEnabled.first()
            if (!isEnabled) return@launch

            val lastTimestamp = prefs.dailyWallpaperLastTimestamp.first()
            val now = System.currentTimeMillis()

            if (lastTimestamp > 0L && isDifferentDay(lastTimestamp, now)) {
                advanceToNextWallpaper(context, isUserDislike = false)
            } else if (lastTimestamp <= 0L) {
                prefs.setDailyWallpaperLastTimestamp(now)
                prefetchNextWallpaper(context)
            } else {
                prefetchNextWallpaper(context)
            }
        }
    }

    suspend fun setEnabled(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        val prefs = Prefs(context)
        prefs.setAutoDailyWallpaperEnabled(enabled)
        if (enabled) {
            recordCurrentWallpaperIds(context)
            val now = System.currentTimeMillis()
            prefs.setDailyWallpaperLastTimestamp(now)
            val currentId = prefs.dailyWallpaperCurrentId.first().trim()
            if (currentId.isNotBlank()) {
                _currentWallpaperId.value = currentId
            }
            WallpaperCheckAlarmReceiver.scheduleDailyChange(context)
            WallpaperSyncWorker.schedule(context)
            prefetchNextWallpaper(context)
        } else {
            WallpaperCheckAlarmReceiver.cancelDailyChange(context)
            if (!prefs.wallpaperNotificationsEnabled.first()) {
                WallpaperSyncWorker.cancel(context)
            }
        }
    }

    suspend fun onWallpaperApplied(context: Context, wallpaperId: String) = withContext(Dispatchers.IO) {
        val trimmed = wallpaperId.trim()
        if (trimmed.isNotBlank()) {
            _currentWallpaperId.value = trimmed
            val prefs = Prefs(context)
            prefs.setDailyWallpaperCurrentId(trimmed)
            prefs.setDailyWallpaperLastTimestamp(System.currentTimeMillis())
            WallpaperTasteStore.recordShown(context, trimmed)
            recordCurrentWallpaperIds(context)
        }
    }

    /**
     * Builds a deterministically ordered list of next wallpaper candidates.
     *
     * When [isUserDislike] is true on a known current item, enforces immediate thematic contrast
     * (different category and zero thematic tag overlap) before ranking remaining candidates by
     * [tasteProfile]. When [tasteProfile] is empty and all items share identical metadata,
     * falls back cleanly to cyclical catalog order.
     */
    fun selectRankedCandidates(
        allStatic: List<WallpaperItem>,
        dislikedIds: Set<String>,
        currentId: String,
        savedIndex: Int = -1,
        isUserDislike: Boolean = false,
        tasteProfile: WallpaperTasteProfile = WallpaperTasteProfile.Empty,
    ): List<WallpaperItem> {
        if (allStatic.isEmpty()) return emptyList()

        val eligibleSet = allStatic.filter { it.id !in dislikedIds }
            .ifEmpty { allStatic }
            .map { it.id }
            .toSet()

        val currentIdxInAll = allStatic.indexOfFirst { it.id == currentId }
        val cyclicalOrder = buildList {
            when {
                currentIdxInAll >= 0 -> {
                    for (step in 1..allStatic.size) {
                        val candidate = allStatic[(currentIdxInAll + step) % allStatic.size]
                        if (candidate.id in eligibleSet) add(candidate)
                    }
                }
                savedIndex in allStatic.indices -> {
                    val startOffset = if (isUserDislike) 1 else 0
                    for (step in 0 until allStatic.size) {
                        val candidate = allStatic[(savedIndex + startOffset + step) % allStatic.size]
                        if (candidate.id in eligibleSet) add(candidate)
                    }
                }
                else -> {
                    val eligibleList = allStatic.filter { it.id in eligibleSet }
                    if (isUserDislike && eligibleList.size > 1) {
                        addAll(eligibleList.drop(1))
                        add(eligibleList.first())
                    } else {
                        addAll(eligibleList)
                    }
                }
            }
        }

        if (cyclicalOrder.size <= 1) return cyclicalOrder

        val currentItem = if (currentIdxInAll >= 0) allStatic[currentIdxInAll] else null
        val nonCurrentPool = cyclicalOrder.filter { it.id != currentId }.ifEmpty { cyclicalOrder }

        val candidatePool = if (isUserDislike && currentItem != null) {
            val dislikedCat = WallpaperTasteProfile.normalizeTerm(currentItem.category)
            val dislikedTags = WallpaperTasteProfile.extractThematicTags(currentItem)
            val hasMeaningfulCat = WallpaperTasteProfile.isMeaningfulCategory(dislikedCat)

            // Tier 1: different category AND zero shared thematic tags
            val strictContrast = nonCurrentPool.filter { cand ->
                val candCat = WallpaperTasteProfile.normalizeTerm(cand.category)
                val catDiffers = !hasMeaningfulCat || candCat != dislikedCat
                val noTagOverlap = dislikedTags.isEmpty() ||
                    WallpaperTasteProfile.extractThematicTags(cand).none { it in dislikedTags }
                catDiffers && noTagOverlap
            }
            // Tier 2: different category only
            val categoryContrast = if (strictContrast.isEmpty() && hasMeaningfulCat) {
                nonCurrentPool.filter { WallpaperTasteProfile.normalizeTerm(it.category) != dislikedCat }
            } else {
                emptyList()
            }

            when {
                strictContrast.isNotEmpty() -> strictContrast
                categoryContrast.isNotEmpty() -> categoryContrast
                else -> nonCurrentPool
            }
        } else {
            nonCurrentPool
        }

        // Preserve exact cyclical order when no taste penalties/bonuses or variety signals apply
        val rankedPrimary = candidatePool
            .withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<WallpaperItem>> {
                    tasteProfile.scoreCandidate(it.value, currentItem)
                }.thenBy { it.index },
            )
            .map { it.value }

        val primaryIds = rankedPrimary.map { it.id }.toSet()
        val remainder = cyclicalOrder.filter { it.id !in primaryIds }
        return rankedPrimary + remainder
    }

    fun selectNextWallpaper(
        allStatic: List<WallpaperItem>,
        dislikedIds: Set<String>,
        currentId: String,
        savedIndex: Int = -1,
        isUserDislike: Boolean = false,
        tasteProfile: WallpaperTasteProfile = WallpaperTasteProfile.Empty,
    ): WallpaperItem? = selectRankedCandidates(
        allStatic = allStatic,
        dislikedIds = dislikedIds,
        currentId = currentId,
        savedIndex = savedIndex,
        isUserDislike = isUserDislike,
        tasteProfile = tasteProfile,
    ).firstOrNull()

    @SuppressLint("MissingPermission")
    suspend fun advanceToNextWallpaper(
        context: Context,
        isUserDislike: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!advanceMutex.tryLock()) {
            return@withContext false
        }
        _isChangingWallpaper.value = true

        try {
            checkExternalWallpaperChanges(context)

            val prefs = Prefs(context)
            val isEnabled = prefs.autoDailyWallpaperEnabled.first()
            if (!isEnabled) {
                return@withContext false
            }

            var currentId = _currentWallpaperId.value.ifBlank { prefs.dailyWallpaperCurrentId.first() }.trim()

            val catalog = WallpaperRepository.loadCatalog(context)
            val staticWallpapers = catalog.wallpapers.filter { !it.isLive && it.type != "video" }
                .ifEmpty { catalog.wallpapers }

            if (staticWallpapers.isEmpty()) {
                return@withContext false
            }

            if (isUserDislike && currentId.isNotBlank()) {
                WallpaperRepository.addDisliked(context, currentId)
                val dislikedItem = staticWallpapers.firstOrNull { it.id == currentId }
                    ?: catalog.wallpapers.firstOrNull { it.id == currentId }
                if (dislikedItem != null) {
                    WallpaperTasteStore.recordDislike(context, dislikedItem)
                }
            }

            val dislikedIds = WallpaperRepository.getDislikedIds(context)
            val tasteProfile = WallpaperTasteStore.getProfile(context)
            val savedIndex = prefs.dailyWallpaperIndex.first()
            val rankedCandidates = selectRankedCandidates(
                allStatic = staticWallpapers,
                dislikedIds = dislikedIds,
                currentId = currentId,
                savedIndex = savedIndex,
                isUserDislike = isUserDislike,
                tasteProfile = tasteProfile,
            )
            if (rankedCandidates.isEmpty()) return@withContext false

            val target = DailyWallpaperTarget.fromId(prefs.dailyWallpaperTarget.first())
            val flags = when (target) {
                DailyWallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                DailyWallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                DailyWallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
            }

            var applySuccess = false
            val maxAttempts = minOf(3, rankedCandidates.size)
            for (attemptIdx in 0 until maxAttempts) {
                val candidate = rankedCandidates[attemptIdx]
                val applyResult = WallpaperRepository.applyWallpaper(context, candidate, flags)
                if (applyResult.isSuccess) {
                    _currentWallpaperId.value = candidate.id
                    prefs.setDailyWallpaperCurrentId(candidate.id)
                    val staticIndex = staticWallpapers.indexOfFirst { it.id == candidate.id }
                    prefs.setDailyWallpaperIndex(if (staticIndex >= 0) staticIndex else 0)
                    prefs.setDailyWallpaperLastTimestamp(System.currentTimeMillis())
                    WallpaperTasteStore.recordShown(context, candidate.id)
                    recordCurrentWallpaperIds(context)
                    applySuccess = true
                    prefetchNextWallpaper(context)
                    break
                }
            }
            applySuccess
        } finally {
            _isChangingWallpaper.value = false
            advanceMutex.unlock()
        }
    }

    /**
     * Pre-downloads the candidate wallpaper for the next scheduled rotation into local disk cache.
     * This avoids network usage and high latency during midnight execution, saving battery.
     */
    suspend fun prefetchNextWallpaper(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = Prefs(context)
            val isEnabled = prefs.autoDailyWallpaperEnabled.first()
            if (!isEnabled) return@withContext false

            val catalog = WallpaperRepository.loadCatalog(context)
            val staticWallpapers = catalog.wallpapers.filter { !it.isLive && it.type != "video" }
                .ifEmpty { catalog.wallpapers }
            if (staticWallpapers.isEmpty()) return@withContext false

            val dislikedIds = WallpaperRepository.getDislikedIds(context)
            val tasteProfile = WallpaperTasteStore.getProfile(context)
            val currentId = _currentWallpaperId.value.ifBlank { prefs.dailyWallpaperCurrentId.first() }.trim()
            val savedIndex = prefs.dailyWallpaperIndex.first()

            val candidateItem = selectNextWallpaper(
                allStatic = staticWallpapers,
                dislikedIds = dislikedIds,
                currentId = currentId,
                savedIndex = savedIndex,
                isUserDislike = false,
                tasteProfile = tasteProfile,
            ) ?: staticWallpapers.firstOrNull { it.id !in dislikedIds } ?: return@withContext false

            val file = WallpaperRepository.getCachedOrDownloadFile(context, candidateItem.fullUrl)
            file != null && file.exists() && file.length() > 0
        }.getOrDefault(false)
    }

    suspend fun handleLike(context: Context): Boolean = withContext(Dispatchers.IO) {
        val prefs = Prefs(context)
        var currentId = _currentWallpaperId.value.ifBlank { prefs.dailyWallpaperCurrentId.first() }.trim()
        if (currentId.isBlank()) {
            val catalog = WallpaperRepository.loadCatalog(context)
            val eligible = catalog.wallpapers.filter { !it.isLive && it.type != "video" }
                .ifEmpty { catalog.wallpapers }
            val savedIndex = prefs.dailyWallpaperIndex.first()
            currentId = if (savedIndex in eligible.indices) {
                eligible[savedIndex].id
            } else {
                eligible.firstOrNull()?.id ?: ""
            }.trim()
            if (currentId.isNotBlank()) {
                _currentWallpaperId.value = currentId
                prefs.setDailyWallpaperCurrentId(currentId)
                prefs.setDailyWallpaperLastTimestamp(System.currentTimeMillis())
            }
        }
        if (currentId.isNotBlank()) {
            _currentWallpaperId.value = currentId
            WallpaperRepository.addFavorite(context, currentId)
            val catalog = WallpaperRepository.loadCatalog(context)
            catalog.wallpapers.firstOrNull { it.id == currentId }?.let { likedItem ->
                WallpaperTasteStore.recordLike(context, likedItem)
            }
            true
        } else {
            false
        }
    }
}
