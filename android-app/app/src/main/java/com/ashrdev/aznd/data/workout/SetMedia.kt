package com.ashrdev.aznd.data.workout

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A photo or video taken on one set of a session (camera button of the open set). All of a
 * session's set media together form the pool the workout's own photo/video can be picked from.
 *
 * [setId] is the session_set row it was taken on. It has no foreign key on purpose: deleting the
 * set (or Undo bringing it back under a new id) keeps the media in the session's pool. Deleting
 * the session deletes its media rows (the files stay, like session photos).
 */
@Entity(
    tableName = "set_media",
    foreignKeys = [
        ForeignKey(
            entity = LoggedSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("setId")]
)
data class SetMedia(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val setId: Long,
    /** content:// URI (our FileProvider) of the copied file. */
    val uri: String,
    val isVideo: Boolean,
    val createdAt: Long
)
