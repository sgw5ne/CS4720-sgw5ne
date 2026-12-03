package edu.virginia.cs4720.sgw5ne.finalproject.data

/** What the UI needs to show a group. Built from Firestore `groups` by [GroupRepository]. */
data class Group(
    val id: String,
    val name: String,
    val memberCount: Int,
    val isPublic: Boolean,
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
)
