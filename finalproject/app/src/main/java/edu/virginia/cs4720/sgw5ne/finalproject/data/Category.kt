package edu.virginia.cs4720.sgw5ne.finalproject.data

/**
 * A user's own calendar category ("Work", "Gym", ...), stored at users/{uid}/categories/{id}.
 * Personal events can be put in one. The category decides who else sees those events:
 * nobody, your friends, and/or members of the groups in [sharedGroupIds].
 */
data class Category(
    val id: String,
    val name: String,
    /** Index into the app's category color palette (see CategoryColors). */
    val colorIndex: Int,
    val shareWithFriends: Boolean = false,
    val sharedGroupIds: List<String> = emptyList(),
) {
    val isPrivate: Boolean get() = !shareWithFriends && sharedGroupIds.isEmpty()
}
