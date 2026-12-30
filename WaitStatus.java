package eventhub.model;

/** WAITING entries can be promoted; CANCELLED entries (student left) are skipped. */
public enum WaitStatus { WAITING, CANCELLED }
