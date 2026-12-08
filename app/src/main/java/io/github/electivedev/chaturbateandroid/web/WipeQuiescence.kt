package io.github.electivedev.chaturbateandroid.web

/**
 * Navigation rule while destructive browsing-data deletion runs.
 *
 * A wipe that starts while the page is still free to navigate can be undone by
 * the page itself: a reload or a script-driven navigation re-creates the cookies
 * and storage the wipe is deleting. The controller therefore pauses the page,
 * stops loading and asks this rule before every navigation request. Pure logic,
 * so the rule is unit tested.
 */
object WipeQuiescence {

    /**
     * True when a navigation request must be refused because a wipe is running.
     * Applies to every frame: a sub-frame can write cookies for the site origin
     * just as a main-frame navigation can.
     */
    fun blocksNavigation(wipeInProgress: Boolean): Boolean = wipeInProgress
}
