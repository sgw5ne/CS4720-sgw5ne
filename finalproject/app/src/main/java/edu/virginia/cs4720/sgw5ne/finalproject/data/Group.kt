package edu.virginia.cs4720.sgw5ne.finalproject.data

/**
 * What the UI needs to show a group. Built from Firestore `groups` by [GroupRepository].
 * Every group is invite-only: only its members can see it, and people join by accepting
 * an invite (see [GroupInviteRepository]).
 */
data class Group(
    val id: String,
    val name: String,
    val memberCount: Int,
    /** Admin setting: invites from members who aren't admins wait for an admin to approve them. */
    val requireAdminApproval: Boolean = false,
    val ownerId: String = "",
    val adminIds: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
)
