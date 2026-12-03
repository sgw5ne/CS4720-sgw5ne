package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

/**
 * Profile pictures (`profilePhotos/{uid}`, a small JPEG each), shared across the app so each
 * person's is fetched once. Lists ask with [photo]: requests made close together are fetched
 * together, up to 30 per query. Profile pages use [observe] to stay live, which also refreshes the
 * copy here; changing your own picture updates it too.
 */
object ProfilePhotos {
    const val COLLECTION = "profilePhotos"

    /** uid → picture (null = none). Missing = not loaded yet. */
    private val known = MutableStateFlow<Map<String, ByteArray?>>(emptyMap())
    private val requested: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        scope.launch {
            while (true) {
                val batch = mutableSetOf(queue.receive())
                // Let a list finish asking for everyone on screen, then fetch them in one go.
                delay(BATCH_WINDOW_MS)
                while (true) batch += queue.tryReceive().getOrNull() ?: break
                load(batch)
            }
        }
    }

    /** What's known now for [uid], without fetching. */
    fun cached(uid: String): ByteArray? = known.value[uid]

    /** [uid]'s picture (null = none, or not loaded yet), fetching it if needed. */
    fun photo(uid: String): Flow<ByteArray?> {
        if (requested.add(uid)) queue.trySend(uid)
        return known.map { it[uid] }.distinctUntilChanged()
    }

    /** [uid]'s picture, live (for profile pages). */
    fun observe(uid: String): Flow<ByteArray?> = callbackFlow {
        val registration = FirebaseFirestore.getInstance().collection(COLLECTION).document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener // keep showing what we had
                val bytes = snapshot?.getBlob(PhotoStore.BYTES)?.toBytes()
                set(uid, bytes)
                trySend(bytes)
            }
        awaitClose { registration.remove() }
    }

    /** Records a picture seen elsewhere (a live profile, or one you just changed). */
    fun set(uid: String, bytes: ByteArray?) {
        requested.add(uid)
        known.update { it + (uid to bytes) }
    }

    private suspend fun load(uids: Set<String>) {
        val photos = FirebaseFirestore.getInstance().collection(COLLECTION)
        uids.chunked(30).forEach { chunk ->
            try {
                val docs = photos.whereIn(FieldPath.documentId(), chunk).get().await().documents.associateBy { it.id }
                known.update { map -> map + chunk.associateWith { docs[it]?.getBlob(PhotoStore.BYTES)?.toBytes() } }
            } catch (e: Exception) {
                // Try again next time someone asks (e.g. it failed while offline or signed out).
                requested.removeAll(chunk.toSet())
            }
        }
    }

    private const val BATCH_WINDOW_MS = 50L
}
