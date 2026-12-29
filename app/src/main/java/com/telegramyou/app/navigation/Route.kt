package com.telegramyou.app.navigation

import androidx.navigation.NamedNavArgument
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.navArgument

/**
 * Every destination in the app, in one place.
 *
 * A destination has two forms and they are easy to confuse: the **pattern**
 * the graph registers (`chat/{chatId}`) and the **path** a navigation goes to
 * (`chat/42`). Each type below owns both, so a caller writes
 * `navigateTo(Route.Chat(id))` and cannot get either wrong — the argument is
 * checked by the compiler and formatted in exactly one place.
 *
 * The inventory in ARCHITECTURE.md runs past a hundred screens. String
 * routes scattered across that many call sites are typos waiting to happen,
 * and a typo in a route is a crash at runtime rather than a red build.
 */
sealed interface Route {

    /** Where this instance navigates to, arguments filled in. */
    val path: String

    data object Auth : Route {
        const val PATTERN = "auth"
        override val path = PATTERN
    }

    data object Home : Route {
        const val PATTERN = "home"
        override val path = PATTERN
    }

    /**
     * The archive: the same chat rows, filtered to what has been put away.
     *
     * A route rather than a fifth tab. The archive is somewhere you go back
     * out of, which is what a back arrow says and what a tab does not — and
     * it is usually empty, so a permanent seat in the bar would cost one of
     * four places to say "nothing here".
     */
    data object Archive : Route {
        const val PATTERN = "archive"
        override val path = PATTERN
    }

    /**
     * The proxies Telegram connects through. From the chat list's menu, since
     * it is reached for when Telegram will not connect — not somewhere to
     * browse settings to.
     */
    data object Proxy : Route {
        const val PATTERN = "proxy"
        override val path = PATTERN
    }

    data object Settings : Route {
        const val PATTERN = "settings"
        override val path = PATTERN
    }

    /** Settings → App update: the version, the button, and what's new. */
    data object Updates : Route {
        const val PATTERN = "settings/update"
        override val path = PATTERN
    }

    /** Settings → For geeks. */
    /** Settings → Ghost mode (2.8). */
    data object GhostMode : Route {
        const val PATTERN = "settings/ghost"
        override val path = PATTERN
    }

    data object Geeks : Route {
        const val PATTERN = "settings/geeks"
        override val path = PATTERN
    }

    /** Where this account is signed in; from Settings. */
    data object Devices : Route {
        const val PATTERN = "settings/devices"
        override val path = PATTERN
    }

    /** Who can see and reach this account; from Settings. */
    data object Privacy : Route {
        const val PATTERN = "settings/privacy"
        override val path = PATTERN
    }

    /** The cache on this phone, and clearing it; from Settings. */
    /** Settings → Notifications: the defaults for each kind of chat (2.0). */
    data object NotificationSettings : Route {
        const val PATTERN = "settings/notifications"
        override val path = PATTERN
    }

    data object Storage : Route {
        const val PATTERN = "settings/storage"
        override val path = PATTERN
    }

    /**
     * Making a group or a channel. Routes rather than sheets: each is a form
     * with a keyboard up and a list under it, and a sheet would be fighting
     * the keyboard for the same half of the screen.
     */
    data object NewGroup : Route {
        const val PATTERN = "new/group"
        override val path = PATTERN
    }

    data object NewChannel : Route {
        const val PATTERN = "new/channel"
        override val path = PATTERN
    }

    /** Settings → Appearance: colour, theme, avatars, text. */
    data object Appearance : Route {
        const val PATTERN = "settings/appearance"
        override val path = PATTERN
    }

    /** Settings → Chat folders: the folders in tab order. */
    data object Folders : Route {
        const val PATTERN = "settings/folders"
        override val path = PATTERN
    }

    /** One folder's editor; [NEW] for a folder not made yet. */
    data class FolderEdit(val folderId: Int) : Route {
        override val path = "settings/folders/$folderId"

        companion object {
            const val ARG_FOLDER_ID = "folderId"
            const val NEW = -1
            const val PATTERN = "settings/folders/{$ARG_FOLDER_ID}"
            val arguments: List<NamedNavArgument> =
                listOf(navArgument(ARG_FOLDER_ID) { type = NavType.IntType })
        }
    }

    /** The people this account knows, and adding one by number. */
    data object Contacts : Route {
        const val PATTERN = "contacts"
        override val path = PATTERN
    }

    /** Settings → Privacy → App lock. */
    /** Posting a story, from "My story" at the head of the rail. */
    /** The download manager; see DownloadsScreen. */
    data object Downloads : Route {
        const val PATTERN = "downloads"
        override val path = PATTERN
    }

    /** The music library, an experiment; see MusicLibraryScreen. */
    data object Library : Route {
        const val PATTERN = "library"
        override val path = PATTERN
    }

    data object News : Route {
        const val PATTERN = "telegram-news"
        override val path = PATTERN
    }

    /** Every chat's music in one place; see MyMusicScreen. */
    data object MyMusic : Route {
        const val PATTERN = "music"
        override val path = PATTERN
    }

    data object NewStory : Route {
        const val PATTERN = "stories/new"
        override val path = PATTERN
    }

    data object AppLock : Route {
        const val PATTERN = "privacy/lock"
        override val path = PATTERN
    }

    /** Everyone this account has blocked, from Settings → Privacy. */
    data object Blocked : Route {
        const val PATTERN = "privacy/blocked"
        override val path = PATTERN
    }

    /**
     * Somebody by user id — a group member, a blocked person — who may have
     * no chat with this account. A private chat's own info screen shows the
     * same things from the chat's side.
     */
    data class Person(val userId: Long) : Route {
        override val path = "person/$userId"

        companion object {
            const val ARG_USER_ID = "userId"
            const val PATTERN = "person/{$ARG_USER_ID}"
            val arguments: List<NamedNavArgument> =
                listOf(navArgument(ARG_USER_ID) { type = NavType.LongType })
        }
    }

    data class CommonGroups(val userId: Long) : Route {
        override val path = "person/$userId/groups"
        companion object {
            const val PATTERN = "person/{${Person.ARG_USER_ID}}/groups"
            val arguments = Person.arguments
        }
    }

    /** Getting into somebody else's chat through its invite link. */
    data object JoinLink : Route {
        const val PATTERN = "join"
        override val path = PATTERN
    }

    /**
     * Every photo in one conversation.
     *
     * Its own route rather than a sheet over the chat, because it is a place
     * to browse rather than a step in something — and because opening a photo
     * from it has to come back here rather than to the conversation.
     */
    data class ChatMedia(val chatId: Long) : Route {
        override val path = "chat/$chatId/media"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/media"
            val arguments = Chat.arguments
        }
    }

    /**
     * Who is in a conversation, its invite link, and the way out of it.
     *
     * A route rather than a sheet over the chat: leaving is at the bottom of
     * it, and a sheet would put the person back into a conversation they had
     * just left.
     */
    data class ChatInfo(val chatId: Long) : Route {
        override val path = "chat/$chatId/info"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/info"
            val arguments = Chat.arguments
        }
    }

    /** What members of a group may do. */
    data class GroupPermissions(val chatId: Long) : Route {
        override val path = "chat/$chatId/permissions"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/permissions"
            val arguments = Chat.arguments
        }
    }

    /** A group's invite links, beyond the primary one. */
    data class InviteLinks(val chatId: Long) : Route {
        override val path = "chat/$chatId/links"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/links"
            val arguments = Chat.arguments
        }
    }

    /** People asking to join a group through a link that asks first. */
    data class JoinRequests(val chatId: Long) : Route {
        override val path = "chat/$chatId/requests"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/requests"
            val arguments = Chat.arguments
        }
    }

    /**
     * A shared folder's link (2.7), by the part after addlist/ — a dialog
     * over whatever opened it, a message or Chat folders.
     */
    data class FolderInvite(val slug: String) : Route {
        override val path = "folder-invite/$slug"

        companion object {
            const val ARG_SLUG = "slug"
            const val PATTERN = "folder-invite/{$ARG_SLUG}"
            val arguments: List<NamedNavArgument> = listOf(navArgument(ARG_SLUG) { type = NavType.StringType })
        }
    }

    /** Saved Messages by chat (2.7): its topics, each opened as a conversation. */
    data class SavedTopics(val chatId: Long) : Route {
        override val path = "chat/$chatId/saved"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/saved"
            val arguments = Chat.arguments
        }
    }

    /** A forum's topics, which is where a forum opens. */
    data class Topics(val chatId: Long) : Route {
        override val path = "chat/$chatId/topics"

        companion object {
            const val PATTERN = "chat/{${Chat.ARG_CHAT_ID}}/topics"
            val arguments = Chat.arguments
        }
    }

    /**
     * A conversation — or, with [topicId], one topic of a forum, with
     * [threadId], the comments under a channel post in its discussion group
     * (2.0), or with [savedTopicId], one chat's messages in Saved Messages
     * (2.7). All three are optional query arguments, so every existing
     * `chat/{id}` still means the whole chat.
     */
    data class Chat(val chatId: Long, val topicId: Int = 0, val threadId: Long = 0, val savedTopicId: Long = 0) : Route {
        override val path = when {
            savedTopicId != 0L -> "chat/$chatId?$ARG_SAVED_TOPIC_ID=$savedTopicId"
            threadId != 0L -> "chat/$chatId?$ARG_THREAD_ID=$threadId"
            topicId != 0 -> "chat/$chatId?$ARG_TOPIC_ID=$topicId"
            else -> "chat/$chatId"
        }

        companion object {
            const val ARG_CHAT_ID = "chatId"
            const val ARG_TOPIC_ID = "topicId"
            const val ARG_THREAD_ID = "threadId"
            const val ARG_SAVED_TOPIC_ID = "savedTopicId"
            const val PATTERN = "chat/{$ARG_CHAT_ID}?$ARG_TOPIC_ID={$ARG_TOPIC_ID}&$ARG_THREAD_ID={$ARG_THREAD_ID}" +
                "&$ARG_SAVED_TOPIC_ID={$ARG_SAVED_TOPIC_ID}"
            val arguments: List<NamedNavArgument> =
                listOf(navArgument(ARG_CHAT_ID) { type = NavType.LongType })
            /** The conversation's own, with the topic and the thread that are optional there. */
            val chatArguments: List<NamedNavArgument> = arguments + navArgument(ARG_TOPIC_ID) {
                type = NavType.IntType
                defaultValue = 0
            } + navArgument(ARG_THREAD_ID) {
                type = NavType.LongType
                defaultValue = 0L
            } + navArgument(ARG_SAVED_TOPIC_ID) {
                type = NavType.LongType
                defaultValue = 0L
            }
        }
    }

    data class Story(val storyId: Long) : Route {
        override val path = "story/$storyId"

        companion object {
            const val ARG_STORY_ID = "storyId"
            const val PATTERN = "story/{$ARG_STORY_ID}"
            val arguments: List<NamedNavArgument> =
                listOf(navArgument(ARG_STORY_ID) { type = NavType.LongType })
        }
    }
}

/**
 * Navigate to a [Route] rather than to a string.
 *
 * The argument names in the companions above are the same keys the state
 * holders read out of `SavedStateHandle`, so a renamed argument breaks at
 * compile time in both places at once.
 *
 * **Named `navigateTo`, not `navigate`, and that is not a style choice.**
 * Navigation has carried its own `navigate(route: T)` for type-safe routes
 * since 2.8, and it is a member function — members win over extensions, so
 * `navController.navigate(Route.Home)` called Navigation's, which asks
 * kotlinx.serialization for a serializer this project deliberately does not
 * generate. It compiled, and it threw at the first navigation after login:
 *
 *     SerializationException: Serializer for class 'Home' is not found.
 *
 * A different name cannot be shadowed by a library adding an overload.
 */
fun NavController.navigateTo(route: Route, builder: NavOptionsBuilder.() -> Unit = {}) =
    navigate(route.path, builder)
