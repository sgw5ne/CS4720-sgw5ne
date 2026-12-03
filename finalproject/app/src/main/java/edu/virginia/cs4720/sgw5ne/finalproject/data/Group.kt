package edu.virginia.cs4720.sgw5ne.finalproject.data

/**
 * What the UI needs to show a group. Built from Firestore `groups` by [GroupRepository].
 * Every group is invite-only: only its members can see it, and people join by accepting an [Invite].
 */
data class Group(
    val id: String,
    val name: String,
    val memberCount: Int,
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
)
