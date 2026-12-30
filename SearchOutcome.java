package eventhub.service;

import eventhub.ds.DynamicArray;
import eventhub.model.Event;

/**
 * Result of an event query.
 *
 * @param events the matching events in the requested order
 * @param method plain-language description of the technique(s) used (shown in the GUI)
 * @param nanos  time taken by the query in nanoseconds
 */
public record SearchOutcome(DynamicArray<Event> events, String method, long nanos) { }
