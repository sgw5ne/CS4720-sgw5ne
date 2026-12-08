package edu.virginia.cs4720.sgw5ne.finalproject.data

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** How long a screen waits for the server to confirm a write before carrying on. */
const val WRITE_CONFIRM_TIMEOUT_MS = 5_000L

/**
 * Waits for a Firestore write (set/update/delete/batch commit) to reach the server, but no
 * longer than [timeoutMillis].
 *
 * Firestore applies a write to the on-device cache straight away (so every live list shows it at
 * once) and keeps it queued until the server is reachable. A plain `await()` waits for the
 * server's confirmation, which never comes while the connection is down (or stale, after the
 * phone has slept). That left buttons spinning forever. Past the timeout, the write is treated
 * as queued: Firestore sends it when the connection comes back.
 *
 * Errors the server sends back in time (such as PERMISSION_DENIED) are still thrown. One that
 * arrives after the timeout can't be shown, but Firestore then undoes the local change, so
 * the live lists put things back the way they were.
 */
suspend fun Task<*>.awaitWrite(timeoutMillis: Long = WRITE_CONFIRM_TIMEOUT_MS) {
    withTimeoutOrNull(timeoutMillis) { await() }
}

/** Errors that say nothing about the request itself, so listening again can succeed. */
private val TRANSIENT_CODES = setOf(
    Code.UNAVAILABLE,
    Code.UNAUTHENTICATED, // an expired sign-in token: Firebase Auth refreshes it
    Code.DEADLINE_EXCEEDED,
    Code.RESOURCE_EXHAUSTED,
    Code.ABORTED,
    Code.INTERNAL,
    Code.UNKNOWN,
)

/**
 * A [callbackFlow] around a Firestore snapshot listener that starts listening again after a
 * transient error, instead of ending for good. The listener's block should `close(error)` on an error.
 *
 * A Firestore listener stops after its first error, so without this one hiccup (on a long-open
 * screen) left that screen frozen or showing an error until it was reopened. Retries back off
 * from 1s up to 30s.
 *
 * PERMISSION_DENIED gets a few tries too: right after you create or join a group, its screens
 * start listening from the on-device copy before the server has the write the rules check, so
 * the first answer can be a refusal. Past [PERMISSION_RETRIES] it reaches the caller's `catch`,
 * as do errors about the request itself, such as NOT_FOUND.
 */
fun <T> firestoreFlow(block: suspend ProducerScope<T>.() -> Unit): Flow<T> =
    callbackFlow(block).retryWhen { cause, attempt ->
        val code = (cause as? FirebaseFirestoreException)?.code
        val retry = code in TRANSIENT_CODES ||
            (code == Code.PERMISSION_DENIED && attempt < PERMISSION_RETRIES)
        if (retry) delay((1_000L shl attempt.coerceAtMost(5).toInt()).coerceAtMost(30_000L))
        retry
    }

/** How many times a refused listener tries again (after 1s, 2s and 4s) before showing the error. */
private const val PERMISSION_RETRIES = 3L
