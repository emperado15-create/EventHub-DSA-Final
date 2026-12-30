package eventhub.service;

/** How the event list is searched. Each mode uses a different search technique of the system. */
public enum SearchMode {
    /** No search: every event. */
    ALL,
    /** Linear search through the event array: ID equals the text, or title contains it. */
    CONTAINS,
    /** Hash table lookup by exact event ID. */
    EVENT_ID,
    /** Binary search on the title-sorted index: exact title, ignoring case. */
    EXACT_TITLE,
    /** Prefix tree: any title word that starts with the text. */
    TITLE_WORD_PREFIX
}
