package com.axiel7.anihyou

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.axiel7.anihyou.core.base.PagedResult
import com.axiel7.anihyou.core.domain.repository.DefaultPreferencesRepository
import com.axiel7.anihyou.core.domain.repository.MediaListRepository
import com.axiel7.anihyou.core.network.type.MediaListSort
import com.axiel7.anihyou.core.network.type.MediaListStatus
import com.axiel7.anihyou.core.network.type.MediaType
import com.axiel7.anihyou.core.network.type.ScoreFormat
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext

/**
 * Read-only anime data for other apps on this phone, through a small generic interface (see TRACKER_CONTRACT.md in the
 * Iris repository). It knows nothing about any particular client: any app that holds the read permission can ask for the
 * watching list and the airing schedule of the signed-in user. Nothing is written, nothing is sent anywhere.
 *
 *   content://<applicationId>.tracker/watching
 *   content://<applicationId>.tracker/airing?from=<epoch s>&to=<epoch s>&mine=1
 *
 * DRAFT, not compiled against this project: written from the repository and DI types as they are today.
 */
class TrackerProvider : ContentProvider() {

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val koin = GlobalContext.getOrNull() ?: return null
        val lists = koin.get<MediaListRepository>()
        val prefs = koin.get<DefaultPreferencesRepository>()
        return runBlocking {
            val userId = prefs.userId.first() ?: return@runBlocking null
            val entries = lists.getUserMediaList(
                userId = userId, mediaType = MediaType.ANIME, statusIn = listOf(MediaListStatus.CURRENT),
                sort = listOf(MediaListSort.UPDATED_TIME_DESC), scoreFormat = ScoreFormat.POINT_100,
                fetchFromNetwork = true, page = 1, perPage = 50,
            ).filterIsInstance<PagedResult.Success<com.axiel7.anihyou.core.network.fragment.CommonMediaListEntry>>().first().list

            val now = System.currentTimeMillis() / 1000
            when (uri.lastPathSegment) {
                "watching" -> MatrixCursor(WATCHING_COLUMNS).also { c ->
                    entries.forEach { e ->
                        val m = e.media ?: return@forEach
                        val next = m.nextAiringEpisode
                        c.addRow(arrayOf(
                            e.mediaId, m.title?.romaji, m.title?.english, m.coverImage?.large,
                            e.basicMediaListEntry.progress ?: 0,
                            m.episodes, next?.episode?.minus(1) ?: m.episodes, next?.episode,
                            next?.timeUntilAiring?.let { now + it }, "https://anilist.co/anime/${e.mediaId}",
                        ))
                    }
                }
                "airing" -> {
                    val from = uri.getQueryParameter("from")?.toLongOrNull() ?: now
                    val to = uri.getQueryParameter("to")?.toLongOrNull() ?: (now + 86_400)
                    MatrixCursor(AIRING_COLUMNS).also { c ->
                        entries.forEach { e ->
                            val m = e.media ?: return@forEach
                            val next = m.nextAiringEpisode ?: return@forEach
                            val at = now + (next.timeUntilAiring ?: return@forEach)
                            if (at in from..to) c.addRow(arrayOf(
                                e.mediaId, m.title?.romaji, m.title?.english, m.coverImage?.large,
                                next.episode, at, 1, e.basicMediaListEntry.status?.rawValue, "https://anilist.co/anime/${e.mediaId}",
                            ))
                        }
                    }
                }
                else -> null
            }
        }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0

    private companion object {
        val WATCHING_COLUMNS = arrayOf("media_id", "title_romaji", "title_english", "cover_url", "progress", "episodes_total", "latest_episode", "next_episode", "next_airing_at", "site_url")
        val AIRING_COLUMNS = arrayOf("media_id", "title_romaji", "title_english", "cover_url", "episode", "airing_at", "in_my_list", "list_status", "site_url")
    }
}
