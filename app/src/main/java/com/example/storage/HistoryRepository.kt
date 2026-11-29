package com.example.storage

import kotlinx.coroutines.flow.Flow

class HistoryRepository(
    private val historyDao: HistoryDao,
    private val favoriteToolDao: FavoriteToolDao
) {
    val allHistory: Flow<List<HistoryEntity>> = historyDao.observeAll()
    val recentHistory: Flow<List<HistoryEntity>> = historyDao.observeRecent(limit = 6)
    val favoriteToolIds: Flow<List<String>> = favoriteToolDao.observeFavoriteToolIds()

    suspend fun recordHistory(entry: HistoryEntity): Long = historyDao.insert(entry)

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)

    suspend fun clearAllHistory() = historyDao.clearAll()

    suspend fun toggleFavorite(toolId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favoriteToolDao.remove(toolId)
        } else {
            favoriteToolDao.add(FavoriteToolEntity(toolId = toolId))
        }
    }
}
