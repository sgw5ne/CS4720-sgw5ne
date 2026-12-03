package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityBlock
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityCalculator
import edu.virginia.cs4720.sgw5ne.finalproject.data.AvailabilityRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.BusyInterval
import edu.virginia.cs4720.sgw5ne.finalproject.data.Event
import edu.virginia.cs4720.sgw5ne.finalproject.data.EventRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.GroupRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Keeps your busy/free schedule up to date in every group you're in, while the app is open.
 * Lives as long as the activity and follows sign-in, like the notification badge.
 *
 * Inputs: your calendar (every event you're going to), your own availability blocks, and your
 * groups. Each group gets only busy/flexible/available times, plus titles of events that group
 * can already see. Unchanged schedules aren't rewritten.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class AvailabilitySyncViewModel(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

    init {
        viewModelScope.launch {
            signedInUid().collectLatest { uid ->
                if (uid != null) syncFor()
            }
        }
    }

    /** Runs until sign-out (collectLatest cancels it). */
    private suspend fun syncFor() {
        val repository = AvailabilityRepository()
        val zone = ZoneId.systemDefault()
        /** What each group last got from this session, to skip identical writes. */
        val lastPublished = mutableMapOf<String, List<BusyInterval>>()

        combine(
            EventRepository().observeMyCalendar(),
            repository.observeBlocks(),
            GroupRepository().observeMyGroups(),
            today(),
        ) { events, blocks, groups, today -> Inputs(events, blocks, groups.map { it.id }, today) }
            // Several changes often land together (e.g. a category re-sync): publish once.
            .debounce(1_500)
            // If anything can't load, publish nothing rather than a wrong "free".
            .catch { }
            .collect { inputs ->
                val from = inputs.today.atStartOfDay(zone).toInstant().toEpochMilli()
                val to = inputs.today.plusDays(AvailabilityCalculator.WINDOW_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
                for (groupId in inputs.groupIds) {
                    val intervals = AvailabilityCalculator.publishedIntervals(
                        inputs.events, inputs.blocks, groupId, from, to, zone
                    )
                    if (lastPublished[groupId] == intervals) continue
                    runCatching { repository.publish(groupId, intervals, from, to) }
                        .onSuccess { lastPublished[groupId] = intervals }
                }
                // Groups you left during this session.
                (lastPublished.keys - inputs.groupIds.toSet()).forEach { groupId ->
                    runCatching { repository.unpublish(groupId) }
                    lastPublished.remove(groupId)
                }
            }
    }

    private data class Inputs(
        val events: List<Event>,
        val blocks: List<AvailabilityBlock>,
        val groupIds: List<String>,
        val today: LocalDate,
    )

    /** Today's date, re-emitted when it changes, so the published window moves forward. */
    private fun today(): Flow<LocalDate> = flow {
        while (true) {
            emit(LocalDate.now())
            delay(15 * 60 * 1000L)
        }
    }.distinctUntilChanged()

    private fun signedInUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()
}
