package edu.virginia.cs4720.sgw5ne.finalproject

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** "Just now" for the last minute, then "5 minutes ago", "Yesterday", "Dec 3"… */
@Composable
fun relativeTime(millis: Long, now: Long = System.currentTimeMillis()): String =
    if (now - millis < DateUtils.MINUTE_IN_MILLIS) stringResource(R.string.time_just_now)
    else DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS).toString()
