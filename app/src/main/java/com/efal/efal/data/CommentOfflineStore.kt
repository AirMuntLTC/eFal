package com.efal.efal.data

import android.content.Context
import com.efal.core.bridge.LocalOfflineCacheStore
import com.efal.efal.data.model.CommentReply
import com.efal.efal.data.model.PostComment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object CommentOfflineStore {
    private const val NAMESPACE = "efal_comments_v1"
    private const val KEY = "all_threads"

    private fun storeDir(context: Context): File =
        File(context.applicationContext.filesDir, "efal_offline_db")

    fun load(context: Context): Map<String, List<PostComment>>? {
        val raw = LocalOfflineCacheStore.readCacheFirst(storeDir(context), NAMESPACE, KEY) ?: return null
        return try {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, List<PostComment>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val postId = keys.next()
                val arr = root.optJSONArray(postId) ?: continue
                val list = ArrayList<PostComment>(arr.length())
                for (i in 0 until arr.length()) {
                    val cObj = arr.optJSONObject(i) ?: continue
                    val repliesArr = cObj.optJSONArray("replies") ?: JSONArray()
                    val replies = ArrayList<CommentReply>(repliesArr.length())
                    for (j in 0 until repliesArr.length()) {
                        val rObj = repliesArr.optJSONObject(j) ?: continue
                        replies.add(
                            CommentReply(
                                id = rObj.optString("id"),
                                authorName = rObj.optString("authorName"),
                                handle = rObj.optString("handle"),
                                avatarUrl = rObj.optString("avatarUrl").takeIf { it.isNotEmpty() },
                                verified = rObj.optBoolean("verified"),
                                timeAgo = rObj.optString("timeAgo"),
                                text = rObj.optString("text"),
                                gifLabel = rObj.optString("gifLabel").takeIf { it.isNotEmpty() },
                                gifUrl = rObj.optString("gifUrl").takeIf { it.isNotEmpty() },
                                likesCount = rObj.optInt("likesCount"),
                                isLiked = rObj.optBoolean("isLiked")
                            )
                        )
                    }
                    list.add(
                        PostComment(
                            id = cObj.optString("id"),
                            postId = postId,
                            authorName = cObj.optString("authorName"),
                            handle = cObj.optString("handle"),
                            avatarUrl = cObj.optString("avatarUrl").takeIf { it.isNotEmpty() },
                            verified = cObj.optBoolean("verified"),
                            timeAgo = cObj.optString("timeAgo"),
                            text = cObj.optString("text"),
                            gifLabel = cObj.optString("gifLabel").takeIf { it.isNotEmpty() },
                            gifUrl = cObj.optString("gifUrl").takeIf { it.isNotEmpty() },
                            likesCount = cObj.optInt("likesCount"),
                            isLiked = cObj.optBoolean("isLiked"),
                            replies = replies
                        )
                    )
                }
                result[postId] = list
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    fun saveAsync(context: Context, commentsByPost: Map<String, List<PostComment>>) {
        val root = JSONObject()
        for ((postId, list) in commentsByPost) {
            val arr = JSONArray()
            for (c in list) {
                val cObj = JSONObject().apply {
                    put("id", c.id)
                    put("authorName", c.authorName)
                    put("handle", c.handle)
                    put("avatarUrl", c.avatarUrl ?: "")
                    put("verified", c.verified)
                    put("timeAgo", c.timeAgo)
                    put("text", c.text)
                    put("gifLabel", c.gifLabel ?: "")
                    put("gifUrl", c.gifUrl ?: "")
                    put("likesCount", c.likesCount)
                    put("isLiked", c.isLiked)
                    val rArr = JSONArray()
                    for (r in c.replies) {
                        rArr.put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("authorName", r.authorName)
                                put("handle", r.handle)
                                put("avatarUrl", r.avatarUrl ?: "")
                                put("verified", r.verified)
                                put("timeAgo", r.timeAgo)
                                put("text", r.text)
                                put("gifLabel", r.gifLabel ?: "")
                                put("gifUrl", r.gifUrl ?: "")
                                put("likesCount", r.likesCount)
                                put("isLiked", r.isLiked)
                            }
                        )
                    }
                    put("replies", rArr)
                }
                arr.put(cObj)
            }
            root.put(postId, arr)
        }
        LocalOfflineCacheStore.writeCacheAsync(storeDir(context), NAMESPACE, KEY, root.toString())
    }
}
